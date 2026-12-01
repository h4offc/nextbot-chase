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
 * Garry's Mod style death camera: when you get caught, the camera stays on your flying body. Moving the mouse
 * looks around it. In a round it stays until the round ends; a test nextbot outside a round only gets a few seconds.
 */
public final class DeathCam {
	private static final long SHORT_MS = 3000;
	private static final double DISTANCE = 4.0;

	@Nullable
	private static RagdollEntity body;
	private static boolean untilRoundEnd;
	private static long startMs;
	@Nullable
	private static Vec3 camPos;
	private static long lastFrameNanos;
	/** How many times the death cam started (for tests). */
	public static int startedCount;

	private DeathCam() {
	}

	/**
	 * @param wholeRound keep following the body until it is cleared away (the round ends)
	 */
	public static void start(RagdollEntity ragdoll, Vec3 fling, boolean wholeRound) {
		body = ragdoll;
		untilRoundEnd = wholeRound;
		startMs = Util.getMillis();
		camPos = null;
		startedCount++;
		// Start out looking the way the body flies, from behind and a little above.
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && fling.x * fling.x + fling.z * fling.z > 1.0E-6) {
			mc.player.setYRot((float) (Mth.atan2(fling.z, fling.x) * Mth.RAD_TO_DEG) - 90.0f);
			mc.player.setXRot(25.0f);
		}
	}

	public static boolean isActive() {
		RagdollEntity b = body;
		if (b == null || b.isRemoved()) {
			return false;
		}
		return untilRoundEnd || Util.getMillis() - startMs < SHORT_MS;
	}

	public static void reset() {
		body = null;
		camPos = null;
	}

	/**
	 * Where the camera goes this frame and where it looks: around the body, in the direction the player looks.
	 *
	 * @param from where the camera would normally be (the first frame starts there and glides to the body)
	 * @return {x, y, z, yaw, pitch}
	 */
	public static double[] frame(Vec3 from, float partialTick) {
		RagdollEntity b = body;
		Minecraft mc = Minecraft.getInstance();
		float yaw = mc.player.getViewYRot(partialTick);
		float pitch = Mth.clamp(mc.player.getViewXRot(partialTick), -60.0f, 85.0f);
		Vec3 target = b.joint(RagdollEntity.PELVIS, partialTick).add(0, 0.3, 0);
		Vec3 look = Vec3.directionFromRotation(pitch, yaw);
		Vec3 wanted = target.subtract(look.scale(DISTANCE));
		// Don't put the camera inside a wall.
		var hit = b.level().clip(new ClipContext(target, wanted, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
		if (hit.getType() != HitResult.Type.MISS) {
			Vec3 toTarget = target.subtract(hit.getLocation());
			wanted = hit.getLocation().add(toTarget.normalize().scale(Math.min(0.3, toTarget.length())));
		}
		long now = Util.getNanos();
		double dt = camPos == null ? 0 : Math.min((now - lastFrameNanos) / 1.0E9, 0.1);
		lastFrameNanos = now;
		camPos = camPos == null ? from : camPos.lerp(wanted, 1 - Math.exp(-dt * 10));
		return new double[] {camPos.x, camPos.y, camPos.z, yaw, pitch};
	}
}
