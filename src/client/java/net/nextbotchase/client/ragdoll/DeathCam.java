package net.nextbotchase.client.ragdoll;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.nextbotchase.entity.RagdollEntity;

/**
 * Garry's Mod style death camera: when you get caught, the camera follows your flying body for a few seconds,
 * from behind and above, before you go on spectating.
 */
public final class DeathCam {
	private static final long DURATION_MS = 3000;
	private static final double DISTANCE = 4.5;
	private static final double HEIGHT = 1.8;

	@Nullable
	private static RagdollEntity body;
	private static Vec3 flingDir = new Vec3(0, 0, 1);
	private static long startMs;
	@Nullable
	private static Vec3 camPos;
	private static long lastFrameNanos;
	/** How many times the death cam started (for tests). */
	public static int startedCount;

	private DeathCam() {
	}

	public static void start(RagdollEntity ragdoll, Vec3 fling) {
		body = ragdoll;
		Vec3 flat = new Vec3(fling.x, 0, fling.z);
		flingDir = flat.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : flat.normalize();
		startMs = Util.getMillis();
		camPos = null;
		startedCount++;
	}

	public static boolean isActive() {
		RagdollEntity b = body;
		return b != null && !b.isRemoved() && Util.getMillis() - startMs < DURATION_MS;
	}

	public static void reset() {
		body = null;
		camPos = null;
	}

	/**
	 * Where the camera goes this frame and where it looks.
	 *
	 * @param from where the camera would normally be (the first frame starts there and glides to the body)
	 * @return {x, y, z, yaw, pitch}
	 */
	public static double[] frame(Vec3 from, float partialTick) {
		RagdollEntity b = body;
		Minecraft mc = Minecraft.getInstance();
		Vec3 target = b.joint(RagdollEntity.PELVIS, partialTick).add(0, 0.2, 0);
		Vec3 wanted = target.subtract(flingDir.scale(DISTANCE)).add(0, HEIGHT, 0);
		// Don't put the camera inside a wall.
		var hit = b.level().clip(new ClipContext(target, wanted, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
		if (hit.getType() != HitResult.Type.MISS) {
			Vec3 toTarget = target.subtract(hit.getLocation());
			wanted = hit.getLocation().add(toTarget.normalize().scale(Math.min(0.3, toTarget.length())));
		}
		long now = Util.getNanos();
		double dt = camPos == null ? 0 : Math.min((now - lastFrameNanos) / 1.0E9, 0.1);
		lastFrameNanos = now;
		camPos = camPos == null ? from : camPos.lerp(wanted, 1 - Math.exp(-dt * 6));

		Vec3 look = target.subtract(camPos);
		double flat = Math.sqrt(look.x * look.x + look.z * look.z);
		float yaw = (float) (Mth.atan2(look.z, look.x) * Mth.RAD_TO_DEG) - 90.0f;
		float pitch = (float) -(Mth.atan2(look.y, flat) * Mth.RAD_TO_DEG);
		return new double[] {camPos.x, camPos.y, camPos.z, yaw, pitch};
	}
}
