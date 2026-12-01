package net.nextbotchase.entity;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The body of a caught player, flung away Garry's Mod style. Only ever exists on clients (each client simulates
 * its own copy): 11 joints held together by sticks, with gravity, air drag, bouncing and block collisions.
 * <p>
 * Joints use the vanilla player model's layout (in model pixels, y pointing down, origin 24 px above the feet),
 * so the model's head, body, arms and legs can be drawn between them.
 */
public class RagdollEntity extends Entity {
	public static final int HEAD = 0, NECK = 1, PELVIS = 2, L_SHOULDER = 3, R_SHOULDER = 4, L_HAND = 5, R_HAND = 6,
			L_HIP = 7, R_HIP = 8, L_FOOT = 9, R_FOOT = 10;
	public static final int JOINTS = 11;

	/** Joint positions on a standing player model, in model pixels. */
	private static final float[][] MODEL = {
			{0, -8, 0}, {0, 0, 0}, {0, 12, 0}, {5, 2, 0}, {-5, 2, 0}, {5, 12, 0}, {-5, 12, 0},
			{1.9f, 12, 0}, {-1.9f, 12, 0}, {1.9f, 24, 0}, {-1.9f, 24, 0}};

	/** Pairs of joints that keep their distance. The torso and head are cross-braced so they stay rigid. */
	private static final int[][] STICKS = {
			{HEAD, NECK}, {HEAD, L_SHOULDER}, {HEAD, R_SHOULDER},
			{NECK, PELVIS}, {NECK, L_SHOULDER}, {NECK, R_SHOULDER}, {L_SHOULDER, R_SHOULDER},
			{L_SHOULDER, L_HIP}, {R_SHOULDER, R_HIP}, {L_SHOULDER, R_HIP}, {R_SHOULDER, L_HIP},
			{L_SHOULDER, PELVIS}, {R_SHOULDER, PELVIS}, {PELVIS, L_HIP}, {PELVIS, R_HIP}, {L_HIP, R_HIP},
			{L_SHOULDER, L_HAND}, {R_SHOULDER, R_HAND}, {L_HIP, L_FOOT}, {R_HIP, R_FOOT}};

	/** Pairs that may get further apart but not closer (stops limbs folding into the body). */
	private static final int[][] SPACERS = {{L_HAND, PELVIS}, {R_HAND, PELVIS}, {L_FOOT, R_FOOT}, {L_HAND, R_HAND}};

	private static final int SUBSTEPS = 2;
	private static final int ITERATIONS = 10;
	private static final double GRAVITY = 0.05;     // blocks per tick^2
	private static final double RADIUS = 0.12;      // how close a joint gets to a block
	private static final double BOUNCE = 0.5;       // share of speed kept when bouncing off a block
	private static final double HARD_HIT = 0.05;    // per substep: faster than this bounces, slower settles
	private static final AtomicInteger NEXT_ID = new AtomicInteger(-1_000_000);

	private final double[][] pos = new double[JOINTS][3];
	private final double[][] old = new double[JOINTS][3];       // previous substep (Verlet velocity)
	private final double[][] tickStart = new double[JOINTS][3]; // position at the start of this tick (drawing)
	private final double[] stickLength = new double[STICKS.length];
	private final double[] spacerLength = new double[SPACERS.length];
	private UUID playerId = new UUID(0, 0);
	private int restingTicks;
	/** Hardest hit this tick (for the thud sound). */
	private double impact;
	private int soundCooldown;
	/** -1: stays until removed (until the round ends). */
	private int lifetime = -1;

	public RagdollEntity(EntityType<? extends RagdollEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.setId(NEXT_ID.getAndDecrement()); // client-only: never clashes with server entity ids
	}

	/**
	 * Puts the body where the player stood and flings it.
	 *
	 * @param feet     the player's position
	 * @param yaw      the player's body rotation
	 * @param velocity launch velocity in blocks per tick
	 */
	public void launch(UUID playerId, Vec3 feet, float yaw, Vec3 velocity, int lifetimeTicks) {
		this.playerId = playerId;
		this.lifetime = lifetimeTicks;
		double rad = Math.toRadians(yaw);
		Vec3 forward = new Vec3(-Math.sin(rad), 0, Math.cos(rad));
		Vec3 down = new Vec3(0, -1, 0);
		Vec3 back = forward.scale(-1);
		Vec3 left = down.cross(back);
		Vec3 origin = feet.add(0, 1.5, 0);
		for (int i = 0; i < JOINTS; i++) {
			Vec3 p = origin.add(left.scale(MODEL[i][0] / 16.0)).add(down.scale(MODEL[i][1] / 16.0)).add(back.scale(MODEL[i][2] / 16.0));
			set(this.pos[i], p);
			// The upper body flies a bit faster than the legs, so the body tips over and tumbles.
			boolean upper = i <= R_HAND;
			Vec3 v = velocity.scale(upper ? 1.15 : 0.8).add(0, upper ? 0.08 : 0, 0)
					.add((this.random.nextDouble() - 0.5) * 0.12, 0, (this.random.nextDouble() - 0.5) * 0.12);
			Vec3 o = p.subtract(v.scale(1.0 / SUBSTEPS));
			set(this.old[i], o);
			set(this.tickStart[i], p);
		}
		for (int s = 0; s < STICKS.length; s++) {
			this.stickLength[s] = distance(STICKS[s][0], STICKS[s][1]);
		}
		for (int s = 0; s < SPACERS.length; s++) {
			this.spacerLength[s] = distance(SPACERS[s][0], SPACERS[s][1]) * 0.6;
		}
		this.updatePositionAndBox();
		this.setOldPosAndRot();
	}

	public UUID playerId() {
		return this.playerId;
	}

	/** Joint position, smoothly between ticks. */
	public Vec3 joint(int i, float partialTick) {
		double[] a = this.tickStart[i];
		double[] b = this.pos[i];
		return new Vec3(a[0] + (b[0] - a[0]) * partialTick, a[1] + (b[1] - a[1]) * partialTick, a[2] + (b[2] - a[2]) * partialTick);
	}

	@Override
	public void tick() {
		for (int i = 0; i < JOINTS; i++) {
			System.arraycopy(this.pos[i], 0, this.tickStart[i], 0, 3);
		}
		if (this.lifetime >= 0 && this.tickCount > this.lifetime) {
			this.discard();
			return;
		}
		if (this.restingTicks > 40) {
			return; // lying still: nothing to simulate
		}
		for (int step = 0; step < SUBSTEPS; step++) {
			this.integrate();
			for (int it = 0; it < ITERATIONS; it++) {
				this.solveSticks();
			}
		}
		// A thud when the body slams into something.
		if (this.soundCooldown > 0) {
			this.soundCooldown--;
		} else if (this.impact > 0.12) {
			double[] pelvis = this.pos[PELVIS];
			boolean big = this.impact > 0.25;
			this.level().playLocalSound(pelvis[0], pelvis[1], pelvis[2],
					big ? SoundEvents.PLAYER_BIG_FALL : SoundEvents.PLAYER_SMALL_FALL, SoundSource.PLAYERS,
					(float) Math.min(1.0, this.impact * 3), 0.9f + this.random.nextFloat() * 0.2f, false);
			this.soundCooldown = 4;
		}
		this.impact = 0;
		// Resting: the whole body moved less than a hair this tick.
		double moved = 0;
		for (int i = 0; i < JOINTS; i++) {
			moved += Math.abs(this.pos[i][0] - this.tickStart[i][0]) + Math.abs(this.pos[i][1] - this.tickStart[i][1])
					+ Math.abs(this.pos[i][2] - this.tickStart[i][2]);
		}
		this.restingTicks = moved < 0.01 ? this.restingTicks + 1 : 0;
		this.updatePositionAndBox();
	}

	/** Moves every joint by its velocity plus gravity, stopping at blocks. */
	private void integrate() {
		double g = GRAVITY / (SUBSTEPS * SUBSTEPS);
		for (int i = 0; i < JOINTS; i++) {
			double[] p = this.pos[i];
			double[] o = this.old[i];
			boolean wet = !this.level().getFluidState(BlockPos.containing(p[0], p[1], p[2])).isEmpty();
			double drag = wet ? 0.85 : 0.995;
			double vx = (p[0] - o[0]) * drag;
			double vy = (p[1] - o[1]) * drag - (wet ? g * 0.25 : g);
			double vz = (p[2] - o[2]) * drag;
			System.arraycopy(p, 0, o, 0, 3);

			// Move one axis at a time so the joint slides along walls and floors.
			boolean hitX = !this.tryMove(p, 0, vx);
			boolean hitY = !this.tryMove(p, 1, vy);
			boolean hitZ = !this.tryMove(p, 2, vz);
			if (hitY) {
				// Hard hits bounce back with about half their speed and skid on; soft ones settle.
				boolean hard = Math.abs(vy) > HARD_HIT;
				o[1] = p[1] + vy * (hard ? BOUNCE : 0);
				if (vy < 0) {
					double keep = hard ? 0.7 : 0.25;  // ground friction
					o[0] = p[0] - vx * keep;
					o[2] = p[2] - vz * keep;
				}
				this.impact = Math.max(this.impact, Math.abs(vy));
			}
			if (hitX) {
				o[0] = p[0] + vx * (Math.abs(vx) > HARD_HIT ? BOUNCE : 0.1);
				this.impact = Math.max(this.impact, Math.abs(vx));
			}
			if (hitZ) {
				o[2] = p[2] + vz * (Math.abs(vz) > HARD_HIT ? BOUNCE : 0.1);
				this.impact = Math.max(this.impact, Math.abs(vz));
			}
		}
	}

	/** Moves a joint along one axis if nothing is in the way. */
	private boolean tryMove(double[] p, int axis, double amount) {
		if (amount == 0) {
			return true;
		}
		p[axis] += amount;
		if (this.isFree(p)) {
			return true;
		}
		p[axis] -= amount;
		return false;
	}

	private boolean isFree(double[] p) {
		AABB box = new AABB(p[0] - RADIUS, p[1] - RADIUS, p[2] - RADIUS, p[0] + RADIUS, p[1] + RADIUS, p[2] + RADIUS);
		return this.level().noBlockCollision(null, box);
	}

	private void solveSticks() {
		for (int s = 0; s < STICKS.length; s++) {
			this.pull(STICKS[s][0], STICKS[s][1], this.stickLength[s], false);
		}
		for (int s = 0; s < SPACERS.length; s++) {
			this.pull(SPACERS[s][0], SPACERS[s][1], this.spacerLength[s], true);
		}
	}

	/** Moves two joints towards (or apart from) each other until they are {@code length} apart. */
	private void pull(int a, int b, double length, boolean onlyApart) {
		double[] pa = this.pos[a];
		double[] pb = this.pos[b];
		double dx = pb[0] - pa[0];
		double dy = pb[1] - pa[1];
		double dz = pb[2] - pa[2];
		double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (d < 1.0E-6 || (onlyApart && d >= length)) {
			return;
		}
		double f = (d - length) / d * 0.5;
		// Joints slide along blocks instead of being pulled into them.
		this.tryMove(pa, 0, dx * f);
		this.tryMove(pa, 1, dy * f);
		this.tryMove(pa, 2, dz * f);
		this.tryMove(pb, 0, -dx * f);
		this.tryMove(pb, 1, -dy * f);
		this.tryMove(pb, 2, -dz * f);
	}

	private void updatePositionAndBox() {
		double[] pelvis = this.pos[PELVIS];
		this.setPosRaw(pelvis[0], pelvis[1], pelvis[2]);
		double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE;
		double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
		for (double[] p : this.pos) {
			minX = Math.min(minX, p[0]);
			minY = Math.min(minY, p[1]);
			minZ = Math.min(minZ, p[2]);
			maxX = Math.max(maxX, p[0]);
			maxY = Math.max(maxY, p[1]);
			maxZ = Math.max(maxZ, p[2]);
		}
		this.setBoundingBox(new AABB(minX, minY, minZ, maxX, maxY, maxZ).inflate(0.4));
	}

	private double distance(int a, int b) {
		double dx = this.pos[a][0] - this.pos[b][0];
		double dy = this.pos[a][1] - this.pos[b][1];
		double dz = this.pos[a][2] - this.pos[b][2];
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	private static void set(double[] target, Vec3 v) {
		target[0] = v.x;
		target[1] = v.y;
		target[2] = v.z;
	}

	// ---------------------------------------------------------------- a body, not a creature

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
	}

	@Override
	public boolean isPickable() {
		return false;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 96 * 96;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
	}

	/** For tests. */
	public boolean isResting() {
		return this.restingTicks > 40;
	}

	/** For tests: the lowest point of the body. */
	public double lowestY() {
		double y = Double.MAX_VALUE;
		for (double[] p : this.pos) {
			y = Math.min(y, p[1]);
		}
		return y;
	}
}
