package net.nextbotchase.entity;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.nextbotchase.bots.BotRegistry;
import net.nextbotchase.config.NextbotConfig;
import net.nextbotchase.game.ChaseGame;
import net.nextbotchase.game.ModeRules;
import net.nextbotchase.game.SpawnFinder;

/**
 * A nextbot: a flat picture that slides after the nearest runner and catches them on touch.
 * It steers itself along the path at an exact speed (no slow turning or speeding up like normal mobs).
 */
public class NextbotEntity extends PathfinderMob {
	private static final EntityDataAccessor<String> BOT_ID =
			SynchedEntityData.defineId(NextbotEntity.class, EntityDataSerializers.STRING);
	private static final EntityDataAccessor<Float> SIZE =
			SynchedEntityData.defineId(NextbotEntity.class, EntityDataSerializers.FLOAT);

	/** Beyond this distance a nextbot that cannot see its target sneaks closer by teleporting. */
	private static final double CATCH_UP_DISTANCE = 56.0;

	@Nullable
	private ServerPlayer target;
	@Nullable
	private Path path;
	private int retargetCooldown;
	private int repathCooldown;
	private int stuckTicks;
	private int unseenFarTicks;
	/** Open ground between us and the target: skip the path and run straight at them. */
	private boolean straightToTarget;
	private Vec3 lastProgressPos = Vec3.ZERO;

	public NextbotEntity(EntityType<? extends NextbotEntity> type, Level level) {
		super(type, level);
		this.setPersistenceRequired();
		this.setInvulnerable(true);
		this.setPathfindingMalus(PathType.WATER, 0.0f);
		this.setPathfindingMalus(PathType.WATER_BORDER, 0.0f);
		this.setPathfindingMalus(PathType.DANGER_FIRE, 0.0f);
		this.setPathfindingMalus(PathType.DAMAGE_FIRE, 0.0f);
		this.setPathfindingMalus(PathType.LEAVES, 4.0f);
		this.getNavigation().setCanFloat(true);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Mob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 20.0)
				.add(Attributes.MOVEMENT_SPEED, 0.3)
				.add(Attributes.FOLLOW_RANGE, 96.0)
				.add(Attributes.STEP_HEIGHT, 1.1)
				.add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
				.add(Attributes.SAFE_FALL_DISTANCE, 1024.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(BOT_ID, BotRegistry.FALLBACK_ID);
		builder.define(SIZE, 2.2f);
	}

	public String getBotId() {
		return this.entityData.get(BOT_ID);
	}

	/** Size of the picture in blocks. */
	public float getBotSize() {
		return this.entityData.get(SIZE);
	}

	public void setBot(String id) {
		this.entityData.set(BOT_ID, id);
		this.entityData.set(SIZE, BotRegistry.size(id));
		this.refreshDimensions();
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
		super.onSyncedDataUpdated(accessor);
		if (SIZE.equals(accessor)) {
			this.refreshDimensions();
		}
	}

	// The hitbox stays small enough to fit through doors and 1-wide tunnels, however big the picture is.
	@Override
	protected EntityDimensions getDefaultDimensions(Pose pose) {
		float size = this.entityData == null ? 2.2f : this.getBotSize();
		float width = Math.min(size * 0.5f, 0.9f);
		float height = Math.min(size, 1.9f);
		return EntityDimensions.scalable(width, height).withEyeHeight(height * 0.8f);
	}

	@Override
	protected void registerGoals() {
	}

	// Nextbots only exist during a round; never write them to disk.
	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	public boolean removeWhenFarAway(double distanceToClosestPlayer) {
		return false;
	}

	// Nothing hurts a nextbot, except /kill.
	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && super.hurtServer(level, source, amount);
	}

	/** No death animation: a killed nextbot just vanishes. */
	@Override
	protected void tickDeath() {
		this.remove(RemovalReason.KILLED);
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	protected void doPush(Entity entity) {
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);

		// Nextbots belong to Nextbot worlds only.
		if (!ModeRules.isEnabled(level.getServer())) {
			this.discard();
			return;
		}

		if (--this.retargetCooldown <= 0 || this.target == null || !ChaseGame.isValidTarget(this.target, level)) {
			this.retargetCooldown = 20;
			ServerPlayer newTarget = this.findTarget(level);
			if (newTarget != this.target) {
				this.path = null;
				this.repathCooldown = 0;
			}
			this.target = newTarget;
		}

		ServerPlayer target = this.target;
		if (target == null) {
			this.setDeltaMovement(0, this.getDeltaMovement().y, 0);
			return;
		}

		// Catch: touching is enough - for anyone, not just the player this nextbot is after.
		AABB reach = this.getBoundingBox().inflate(0.25);
		for (ServerPlayer player : level.players()) {
			if (reach.intersects(player.getBoundingBox()) && ChaseGame.isValidTarget(player, level)) {
				ChaseGame.onCaught(level, player, this);
				this.target = null;
				this.path = null;
				this.retargetCooldown = 0;
				return;
			}
		}

		double distSq = this.distanceToSqr(target);
		this.chase(target, distSq);
		this.handleCatchUp(level, target, distSq);
	}

	private double speedPerTick() {
		return NextbotConfig.get().botSpeed * BotRegistry.speedMultiplier(this.getBotId()) / 20.0;
	}

	private void chase(ServerPlayer target, double distSq) {
		if (--this.repathCooldown <= 0) {
			this.repathCooldown = distSq < 16 * 16 ? 5 : 12;
			this.path = this.getNavigation().createPath(target, 0);
		}

		if (this.tickCount % 4 == 0) {
			this.straightToTarget = distSq < 40 * 40 && this.canWalkStraightTo(target.position());
		}
		boolean inFluid = this.isInWater() || this.isInLava();
		boolean targetInFluid = target.isInWater() || target.isInLava();
		double speed = this.speedPerTick() * (inFluid ? 0.8 : 1.0);
		Vec3 goal;
		boolean goalIsTarget;
		if (this.path == null || inFluid || targetInFluid || (distSq < 5 * 5 && this.hasLineOfSight(target))
				|| this.straightToTarget) {
			// Straight at them: close by, in water, open ground, or no path at all.
			goal = target.position();
			goalIsTarget = true;
		} else {
			// Skip waypoints we'd reach this tick anyway, so the nextbot never slows down at them.
			Path p = this.path;
			double reach = Math.max(0.45, speed + 0.05);
			while (!p.isDone()) {
				Vec3 node = p.getNextEntityPos(this);
				double dx = node.x - this.getX();
				double dz = node.z - this.getZ();
				if (dx * dx + dz * dz < reach * reach && Math.abs(node.y - this.getY()) < 1.2) {
					p.advance();
				} else {
					break;
				}
			}
			goalIsTarget = p.isDone();
			goal = goalIsTarget ? target.position() : p.getNextEntityPos(this);
			// Cut corners: head for the furthest of the next few waypoints we can walk to in a straight line.
			for (int i = Math.min(p.getNodeCount() - 1, p.getNextNodeIndex() + 6); !goalIsTarget && i > p.getNextNodeIndex(); i--) {
				Vec3 node = Vec3.atBottomCenterOf(p.getNodePos(i));
				if (this.canWalkStraightTo(node)) {
					goal = node;
					break;
				}
			}
		}

		double dx = goal.x - this.getX();
		double dz = goal.z - this.getZ();
		double len = Math.sqrt(dx * dx + dz * dz);
		double vx = 0;
		double vz = 0;
		if (len > 0.05) {
			// Full speed towards waypoints; only the final approach to the player is exact.
			double s = goalIsTarget ? Math.min(speed, len) : speed;
			vx = dx / len * s;
			vz = dz / len * s;
			this.setYRot((float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f);
			this.yBodyRot = this.getYRot();
			this.yHeadRot = this.getYRot();
		}

		double vy = this.getDeltaMovement().y;
		if (inFluid) {
			// Swim straight up/down towards them, no floating around helplessly.
			vy = Mth.clamp((goal.y + 0.3 - this.getY()) * 0.3, -speed, speed);
			if (this.horizontalCollision) {
				// Swim up over edges and walls; the step-up only works on land.
				vy = Math.max(vy, 0.3);
			}
		} else if (this.onGround() && this.horizontalCollision) {
			vy = 0.42; // hop over small obstacles the step-up can't handle
		}
		this.setDeltaMovement(vx, vy, vz);
	}

	/**
	 * Whether walking in a straight line to {@code to} works: no walls in the way, no drops deeper than 2 blocks,
	 * no steps higher than 1 block.
	 */
	private boolean canWalkStraightTo(Vec3 to) {
		Vec3 from = this.position();
		double dx = to.x - from.x;
		double dz = to.z - from.z;
		double len = Math.sqrt(dx * dx + dz * dz);
		if (len < 0.5) {
			return true;
		}
		int steps = (int) Math.ceil(len / 0.5);
		int lastFloor = Mth.floor(from.y);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int i = 1; i <= steps; i++) {
			double t = i / (double) steps;
			int x = Mth.floor(from.x + dx * t);
			int z = Mth.floor(from.z + dz * t);
			// Find the floor near the last floor height: step up 1, or drop up to 2.
			int floor = Integer.MIN_VALUE;
			for (int y = lastFloor + 1; y >= lastFloor - 2; y--) {
				pos.set(x, y - 1, z);
				boolean solidBelow = !this.level().getBlockState(pos).getCollisionShape(this.level(), pos).isEmpty();
				pos.set(x, y, z);
				boolean freeFeet = this.level().getBlockState(pos).getCollisionShape(this.level(), pos).isEmpty();
				pos.set(x, y + 1, z);
				boolean freeHead = this.level().getBlockState(pos).getCollisionShape(this.level(), pos).isEmpty();
				if (solidBelow && freeFeet && freeHead) {
					floor = y;
					break;
				}
			}
			if (floor == Integer.MIN_VALUE) {
				return false;
			}
			lastFloor = floor;
		}
		return Math.abs(lastFloor - Mth.floor(to.y)) <= 1;
	}

	/** Keeps nextbots relentless: if stuck or left far behind, they reappear somewhere closer, out of sight. */
	private void handleCatchUp(ServerLevel level, ServerPlayer target, double distSq) {
		if (this.tickCount % 20 != 0) {
			return;
		}

		boolean far = distSq > CATCH_UP_DISTANCE * CATCH_UP_DISTANCE;
		if (far && !target.hasLineOfSight(this)) {
			this.unseenFarTicks += 20;
		} else {
			this.unseenFarTicks = 0;
		}

		// Stuck: barely moved for a while without reaching them. (Also counts up close, or hiding right
		// behind a wall would keep you safe forever.)
		if (this.position().distanceToSqr(this.lastProgressPos) < 1.0 && distSq > 1.5 * 1.5) {
			this.stuckTicks += 20;
		} else {
			this.stuckTicks = 0;
		}
		this.lastProgressPos = this.position();

		if (this.unseenFarTicks >= 60 || this.stuckTicks >= 80) {
			// Stuck close by: come back from another side, still close. Otherwise reappear out of sight.
			// Stuck close by (a wall, a ledge, water in the way): come back right beside them.
			boolean close = this.stuckTicks >= 80 && distSq < 10 * 10;
			Vec3 beside = close ? SpawnFinder.findSpotNextTo(level, target, this.getBbWidth(), this.getBbHeight(), this.random) : null;
			if (beside != null) {
				this.teleportTo(beside.x, beside.y, beside.z);
				this.path = null;
				this.repathCooldown = 0;
				this.unseenFarTicks = 0;
				this.stuckTicks = 0;
				return;
			}
			BlockPos spot = SpawnFinder.findSpotNear(level, target, 20, 32, this.random);
			if (spot != null) {
				this.teleportTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
				this.path = null;
				this.repathCooldown = 0;
			}
			this.unseenFarTicks = 0;
			this.stuckTicks = 0;
		}
	}

	@Nullable
	private ServerPlayer findTarget(ServerLevel level) {
		ServerPlayer best = null;
		double bestDist = Double.MAX_VALUE;
		for (ServerPlayer player : level.players()) {
			if (!ChaseGame.isValidTarget(player, level)) {
				continue;
			}
			double d = this.distanceToSqr(player);
			if (d < bestDist) {
				bestDist = d;
				best = player;
			}
		}
		return best;
	}
}
