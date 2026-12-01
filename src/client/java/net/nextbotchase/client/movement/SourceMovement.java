package net.nextbotchase.client.movement;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.nextbotchase.client.ClientState;
import net.nextbotchase.game.MovementMode;

/**
 * Bunny hop movement for the local player in Nextbot worlds.
 * <ul>
 *   <li><b>Bhop</b> ({@link MovementMode#FULL}): Garry's Mod / Source movement with its real numbers
 *   (sv_accelerate 10, sv_airaccelerate 10, sv_friction 8, the 30-unit air speed cap). Each tick is worked out in
 *   3 steps, turning the camera smoothly in between, so air strafing reacts as finely as in Source.</li>
 *   <li><b>Easy bhop</b> ({@link MovementMode#LITE}): hold jump and steer with the keys; every hop adds a little
 *   speed up to a cap, no strafing needed.</li>
 * </ul>
 * Both: no friction on the tick you hop again, no air drag, no jump delay (you hop the instant you land), and
 * 1-block ledges are climbed even in mid-air. Speeds are in blocks per second (1 block = 40 Source units).
 */
public final class SourceMovement {
	private static final double DT = 0.05;
	private static final int SUBSTEPS = 3;
	/** Vanilla: walking speed attribute 0.1 = 4.317 blocks/s on the ground. */
	private static final double BLOCKS_PER_SEC_PER_SPEED = 43.17;
	private static final double GROUND_ACCEL = 10.0;   // sv_accelerate
	private static final double FRICTION = 8.0;        // sv_friction
	private static final double STOP_SPEED = 2.5;      // sv_stopspeed 100 units
	private static final double AIR_ACCEL = 10.0;      // sv_airaccelerate
	private static final double AIR_WISH_CAP = 0.75;   // the 30-unit air speed cap
	private static final double MAX_SPEED = 18.0;      // safety cap
	// Easy bhop
	private static final double LITE_HOP_GAIN = 0.45;  // speed added per hop
	private static final double LITE_CAP = 9.5;        // top speed
	private static final double LITE_STEER = 0.18;     // how fast the flight turns towards the keys (per tick)

	/** Y of the last ground the player stood on. */
	private static double lastGroundY = Double.NaN;

	private SourceMovement() {
	}

	public static MovementMode mode() {
		return ClientState.settings.movement();
	}

	/** Whether bunny hop movement replaces vanilla's this tick. */
	public static boolean applies(LocalPlayer player) {
		return ClientState.modeEnabled
				&& mode().isBhop()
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
		boolean lite = mode() == MovementMode.LITE;
		Vec3 motion = player.getDeltaMovement();
		double vx = motion.x / DT;
		double vz = motion.z / DT;
		double motionY = motion.y;
		boolean hopped = player.onGround() && motion.y > 0;
		double maxSpeed = player.getSpeed() * BLOCKS_PER_SEC_PER_SPEED; // includes sprinting
		double inputLen = Math.sqrt(input.x * input.x + input.z * input.z);
		double wishSpeed = maxSpeed * Math.min(1.0, inputLen / 0.98);
		double startY = player.getY();
		boolean startedOnGround = player.onGround();
		if (startedOnGround) {
			lastGroundY = player.getY();
		}

		if (lite && hopped && inputLen > 1.0E-4) {
			// Easy bhop: every hop adds a little speed, in the direction of the keys.
			double[] wish = wishDir(input, inputLen, player.getYRot());
			double speed = Math.min(Math.max(Math.hypot(vx, vz), maxSpeed) + LITE_HOP_GAIN, LITE_CAP);
			vx = wish[0] * speed;
			vz = wish[1] * speed;
		}

		double step = DT / SUBSTEPS;
		for (int s = 1; s <= SUBSTEPS; s++) {
			// Turn the camera smoothly through the tick: strafing reacts to the mouse as it moves.
			float yaw = Mth.rotLerp(s / (float) SUBSTEPS, player.yRotO, player.getYRot());
			double[] wish = inputLen > 1.0E-4 ? wishDir(input, inputLen, yaw) : new double[] {0, 0};
			// Friction only if you were already standing when the tick began: landing mid-tick and hopping
			// again on the next one keeps all your speed, like in Source.
			boolean grounded = startedOnGround && player.onGround() && !hopped;

			if (grounded) {
				double speed = Math.hypot(vx, vz);
				if (speed > 1.0E-4) {
					double drop = Math.max(speed, STOP_SPEED) * FRICTION * step;
					double scale = Math.max(speed - drop, 0) / speed;
					vx *= scale;
					vz *= scale;
				}
				double[] v = accelerate(vx, vz, wish[0], wish[1], wishSpeed, GROUND_ACCEL * wishSpeed * step);
				vx = v[0];
				vz = v[1];
			} else if (lite) {
				// Easy bhop in the air: the flight turns towards the keys without losing speed.
				double speed = Math.hypot(vx, vz);
				if (inputLen > 1.0E-4) {
					double turn = 1 - Math.pow(1 - LITE_STEER, 1.0 / SUBSTEPS);
					double nx = vx + (wish[0] * Math.max(speed, 0.5) - vx) * turn;
					double nz = vz + (wish[1] * Math.max(speed, 0.5) - vz) * turn;
					double len = Math.hypot(nx, nz);
					double keep = Math.max(speed, Math.min(wishSpeed, 2.0));
					vx = len > 1.0E-6 ? nx / len * keep : nx;
					vz = len > 1.0E-6 ? nz / len * keep : nz;
				}
			} else {
				// Source air acceleration, no friction.
				double[] v = accelerate(vx, vz, wish[0], wish[1], Math.min(wishSpeed, AIR_WISH_CAP), AIR_ACCEL * wishSpeed * step);
				vx = v[0];
				vz = v[1];
			}
			if (hopped && s == 1) {
				// Ground acceleration also on the hop tick: hopping from a standstill still gets you going.
				double[] v = accelerate(vx, vz, wish[0], wish[1], wishSpeed, GROUND_ACCEL * wishSpeed * DT);
				vx = v[0];
				vz = v[1];
			}

			double speed = Math.hypot(vx, vz);
			if (speed > MAX_SPEED) {
				vx *= MAX_SPEED / speed;
				vz *= MAX_SPEED / speed;
			}

			// Hitting a 1-block ledge in mid-air would stop you dead (Minecraft only steps up blocks while on the
			// ground). Step up in the air too, keeping speed, but never higher than 1 block above the last ground.
			boolean wasOnGround = player.onGround();
			double before = player.getY();
			if (!wasOnGround) {
				double lifted = ledgeStep(player, vx * step, vz * step);
				if (lifted > 0) {
					motionY = Math.max(motionY, 0);
					StepSmoothing.add(lifted);
				}
			}
			player.setDeltaMovement(vx * DT, motionY, vz * DT);
			player.move(MoverType.SELF, new Vec3(vx * step, motionY / SUBSTEPS, vz * step));
			if (player.verticalCollision) {
				// Bumped a ceiling: stop rising. Landed: keep pressing down a little, like vanilla does, so the
				// game still sees you standing (and you can jump) in the rest of this tick.
				motionY = motionY > 0 ? 0 : -gravity * 0.98;
			}
			double rise = player.getY() - before;
			if (wasOnGround && player.onGround() && rise > 0.3) {
				StepSmoothing.add(rise); // smooth the camera when the normal step-up lifts you
			}
			if (player.horizontalCollision) {
				// Slide along walls instead of keeping speed into them.
				Vec3 after = player.getDeltaMovement();
				vx = after.x / DT;
				vz = after.z / DT;
			}
		}

		// Vertical: vanilla gravity and air resistance. Horizontal speed is kept (no air drag).
		double vy = (motionY - gravity) * 0.98;
		if (player.onGround() && vy < 0) {
			vy = -gravity * 0.98;
		}
		player.setDeltaMovement(vx * DT, vy, vz * DT);
		if (startedOnGround && player.getY() < startY - 0.01 && !player.onGround()) {
			lastGroundY = startY;
		}
	}

	/** Unit direction of the movement keys for a camera yaw. */
	private static double[] wishDir(Vec3 input, double inputLen, float yawDeg) {
		float yaw = yawDeg * Mth.DEG_TO_RAD;
		double sin = Mth.sin(yaw);
		double cos = Mth.cos(yaw);
		return new double[] {(input.x * cos - input.z * sin) / inputLen, (input.z * cos + input.x * sin) / inputLen};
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

	/**
	 * Current horizontal speed in blocks per second, for the speedometer: how far the player really moved in the
	 * last tick. (Vanilla movement shrinks the stored velocity by ground friction at the end of each tick, so the
	 * velocity itself reads too low there.)
	 */
	public static double horizontalSpeed(LocalPlayer player) {
		return Math.hypot(player.getX() - player.xo, player.getZ() - player.zo) / DT;
	}
}
