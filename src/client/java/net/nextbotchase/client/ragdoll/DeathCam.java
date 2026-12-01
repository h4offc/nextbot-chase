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
	 * @param from where the camera would normally be (unused: the camera starts right behind the body)
	 * @return {x, y, z, yaw, pitch}
	 */
	public static double[] frame(Vec3 from, float partialTick) {
		RagdollEntity b = body;
		Minecraft mc = Minecraft.getInstance();
		float yaw = mc.player.getViewYRot(partialTick);
		float pitch = Mth.clamp(mc.player.getViewXRot(partialTick), -60.0f, 85.0f);
		Vec3 target = b.joint(RagdollEntity.PELVIS, partialTick).add(0, 0.3, 0);
		Vec3 look = Vec3.directionFromRotation(pitch, yaw);
		Vec3 wanted = clip(b, target, target.subtract(look.scale(DISTANCE)));
		long now = Util.getNanos();
		double dt = camPos == null ? 0 : Math.min((now - lastFrameNanos) / 1.0E9, 0.1);
		lastFrameNanos = now;
		// The first frame starts right behind the body (starting from the eyes would put the camera inside it), then
		// the camera glides along; checked again so the glide never cuts through a wall.
		camPos = camPos == null ? wanted : clip(b, target, camPos.lerp(wanted, 1 - Math.exp(-dt * 10)));
		return new double[] {camPos.x, camPos.y, camPos.z, yaw, pitch};
	}

	/**
	 * Pulls the camera in front of any wall between it and the body, like Minecraft's own third-person camera: rays
	 * from the corners of a small box, so the edges of the view don't poke into a wall either.
	 */
	private static Vec3 clip(RagdollEntity b, Vec3 target, Vec3 camera) {
		Vec3 offset = camera.subtract(target);
		double length = offset.length();
		if (length < 1.0E-4) {
			return camera;
		}
		double allowed = length;
		for (int corner = 0; corner < 8; corner++) {
			Vec3 shift = new Vec3((corner & 1) == 0 ? -0.1 : 0.1, (corner & 2) == 0 ? -0.1 : 0.1, (corner & 4) == 0 ? -0.1 : 0.1);
			Vec3 from = target.add(shift);
			var hit = b.level().clip(new ClipContext(from, camera.add(shift), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE,
					Minecraft.getInstance().player));
			if (hit.getType() != HitResult.Type.MISS) {
				allowed = Math.min(allowed, hit.getLocation().distanceTo(from) - 0.1);
			}
		}
		return target.add(offset.scale(Math.max(0.0, allowed) / length));
	}
}
