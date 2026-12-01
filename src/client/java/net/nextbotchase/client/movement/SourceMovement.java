package net.nextbotchase.client.movement;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.nextbotchase.client.ClientState;

/**
 * Source-engine (Garry's Mod / CS) style movement for the local player in Nextbot worlds:
 * <ul>
 *   <li>snappy ground acceleration with Source friction,</li>
 *   <li>no friction on the tick you land while holding jump, so bunny hopping keeps your speed,</li>
 *   <li>air strafing: turning the mouse while holding A/D in the air builds up speed,</li>
 *   <li>no air drag (vanilla Minecraft slows you down in the air).</li>
 * </ul>
 * Speeds are in blocks per second internally, 1 tick = 0.05 s.
 */
public final class SourceMovement {
	private static final double DT = 0.05;
	/** Vanilla: walking speed attribute 0.1 = 4.317 blocks/s on the ground. */
	private static final double BLOCKS_PER_SEC_PER_SPEED = 43.17;
	private static final double GROUND_ACCEL = 10.0;   // sv_accelerate
	private static final double FRICTION = 5.0;        // sv_friction
	private static final double STOP_SPEED = 2.5;      // sv_stopspeed (blocks/s)
	private static final double AIR_ACCEL = 12.0;      // sv_airaccelerate
	private static final double AIR_WISH_CAP = 0.75;   // the "30 units" air speed cap (blocks/s)
	private static final double MAX_SPEED = 18.0;      // safety cap (blocks/s)

	/** Y of the last ground the player stood on. */
	private static double lastGroundY = Double.NaN;

	private SourceMovement() {
	}

	/** Whether our movement replaces vanilla's this tick. */
	public static boolean applies(LocalPlayer player) {
		return ClientState.modeEnabled
				&& !player.getAbilities().flying
				&& !player.isPassenger()
				&& !player.onClimbable()
				&& !player.isFallFlying()
				&& !player.isSpectator();
	}

	/**
	 * Replaces LivingEntity#travelInAir for the local player.
	 *
	 * @param input   (strafe, up, forward) as vanilla passes it, each between -1 and 1
	 * @param gravity the player's current gravity (slow falling included)
	 */
	public static void travel(LocalPlayer player, Vec3 input, double gravity) {
		Vec3 motion = player.getDeltaMovement();
		double vx = motion.x / DT;
		double vz = motion.z / DT;

		// Direction the player wants to go, from the movement keys and where they look.
		double strafe = input.x;
		double forward = input.z;
		double inputLen = Math.sqrt(strafe * strafe + forward * forward);
		double wishX = 0;
		double wishZ = 0;
		if (inputLen > 1.0E-4) {
			float yaw = player.getYRot() * Mth.DEG_TO_RAD;
			double sin = Mth.sin(yaw);
			double cos = Mth.cos(yaw);
			wishX = (strafe * cos - forward * sin) / inputLen;
			wishZ = (forward * cos + strafe * sin) / inputLen;
		}
		double maxSpeed = player.getSpeed() * BLOCKS_PER_SEC_PER_SPEED; // includes sprinting
		double wishSpeed = maxSpeed * Math.min(1.0, inputLen / 0.98);

		boolean jumpedThisTick = player.onGround() && motion.y > 0.0;
		if (player.onGround()) {
			// Ground friction - except on the tick you hop again, so bunny hopping keeps your speed.
			double speed = Math.sqrt(vx * vx + vz * vz);
			if (!jumpedThisTick && speed > 1.0E-4) {
				double drop = Math.max(speed, STOP_SPEED) * FRICTION * DT;
				double scale = Math.max(speed - drop, 0) / speed;
				vx *= scale;
				vz *= scale;
			}
			// Ground acceleration, also on the hop tick: hopping from a standstill still gets you up to
			// running speed, while speed above running speed (from air strafing) is kept.
			double[] v = accelerate(vx, vz, wishX, wishZ, wishSpeed, GROUND_ACCEL * wishSpeed * DT);
			vx = v[0];
			vz = v[1];
		} else {
			// Air: Source air acceleration, no friction.
			double cappedWish = Math.min(wishSpeed, AIR_WISH_CAP);
			double[] v = accelerate(vx, vz, wishX, wishZ, cappedWish, AIR_ACCEL * wishSpeed * DT);
			vx = v[0];
			vz = v[1];
		}

		double speed = Math.sqrt(vx * vx + vz * vz);
		if (speed > MAX_SPEED) {
			vx *= MAX_SPEED / speed;
			vz *= MAX_SPEED / speed;
		}

		if (player.onGround()) {
			lastGroundY = player.getY();
		}
		boolean wasOnGround = player.onGround();
		double startY = player.getY();
		double motionY = motion.y;

		// Hitting a 1-block ledge in mid-air (e.g. while bunny hopping up stairs) would stop you dead,
		// because Minecraft only steps up blocks while on the ground. Step up in the air too, keeping speed.
		double lifted = wasOnGround ? 0 : ledgeStep(player, vx * DT, vz * DT);
		if (lifted > 0) {
			motionY = Math.max(motionY, 0);
			StepSmoothing.add(lifted);
		}

		player.setDeltaMovement(vx * DT, motionY, vz * DT);
		player.move(MoverType.SELF, player.getDeltaMovement());

		// Smooth the camera when the normal on-ground step-up lifts you a block.
		double rise = player.getY() - startY;
		if (wasOnGround && player.onGround() && rise > 0.3) {
			StepSmoothing.add(rise);
		}

		// Vertical: vanilla gravity and air resistance. Horizontal speed is kept (no air drag).
		Vec3 after = player.getDeltaMovement();
		double vy = (after.y - gravity) * 0.98;
		player.setDeltaMovement(after.x, vy, after.z);
	}

	/**
	 * Lifts the player onto a ledge in front of them, if that's all that blocks the move: at most the step height,
	 * and never higher than one step above where they last stood (so it can't be used to climb walls).
	 *
	 * @return how far the player was lifted, 0 if not
	 */
	private static double ledgeStep(LocalPlayer player, double dx, double dz) {
		if (Math.abs(dx) < 1.0E-4 && Math.abs(dz) < 1.0E-4) {
			return 0;
		}
		Level level = player.level();
		AABB box = player.getBoundingBox();
		if (level.noCollision(player, box.move(dx, 0, dz))) {
			return 0; // nothing in the way
		}
		double maxStep = player.maxUpStep();
		double limitY = (Double.isNaN(lastGroundY) ? player.getY() : lastGroundY) + maxStep + 0.01;
		for (double lift = 1.0 / 16; lift <= maxStep + 1.0E-6; lift += 1.0 / 16) {
			if (player.getY() + lift > limitY) {
				break;
			}
			AABB raised = box.move(0, lift, 0);
			if (!level.noCollision(player, raised)) {
				break; // a ceiling is in the way
			}
			if (level.noCollision(player, raised.move(dx, 0, dz))) {
				player.setPos(player.getX(), player.getY() + lift, player.getZ());
				return lift;
			}
		}
		return 0;
	}

	/** Quake/Source PM_Accelerate: only adds speed in the wish direction up to wishSpeed. */
	private static double[] accelerate(double vx, double vz, double wishX, double wishZ, double wishSpeed, double accel) {
		if (wishSpeed <= 0 || (wishX == 0 && wishZ == 0)) {
			return new double[] {vx, vz};
		}
		double current = vx * wishX + vz * wishZ;
		double add = wishSpeed - current;
		if (add <= 0) {
			return new double[] {vx, vz};
		}
		double step = Math.min(accel, add);
		return new double[] {vx + step * wishX, vz + step * wishZ};
	}

	/** Current horizontal speed in blocks per second, for the speedometer. */
	public static double horizontalSpeed(LocalPlayer player) {
		Vec3 m = player.getDeltaMovement();
		return Math.sqrt(m.x * m.x + m.z * m.z) / DT;
	}
}
