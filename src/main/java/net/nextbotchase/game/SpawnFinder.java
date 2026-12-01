package net.nextbotchase.game;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Finds safe places to put nextbots: solid ground, room to stand, not right next to the player. */
public final class SpawnFinder {
	private SpawnFinder() {
	}

	@Nullable
	public static BlockPos findSpotNear(ServerLevel level, ServerPlayer player, int minDist, int maxDist, RandomSource random) {
		for (int attempt = 0; attempt < 40; attempt++) {
			double angle = random.nextDouble() * Math.PI * 2;
			double dist = Mth.lerp(random.nextDouble(), minDist, maxDist);
			int x = Mth.floor(player.getX() + Math.cos(angle) * dist);
			int z = Mth.floor(player.getZ() + Math.sin(angle) * dist);
			if (!level.hasChunkAt(new BlockPos(x, 0, z))) {
				continue;
			}

			// Prefer a spot near the player's height (works in caves), fall back to the surface.
			BlockPos found = scanColumn(level, x, z, Mth.floor(player.getY()) + 8, Mth.floor(player.getY()) - 8);
			if (found == null) {
				int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
				found = scanColumn(level, x, z, top + 1, top - 2);
			}
			if (found != null && !canSee(player, found)) {
				return found;
			}
			if (found != null && attempt > 30) {
				return found; // nothing hidden available, any safe spot will do
			}
		}
		return null;
	}

	/**
	 * A free spot right next to the player (1 to 3 blocks away, about their height), water included.
	 * For a nextbot that got stuck close by: from here it can always reach them.
	 */
	@Nullable
	public static Vec3 findSpotNextTo(ServerLevel level, ServerPlayer player, float width, float height, RandomSource random) {
		Vec3 best = null;
		for (int attempt = 0; attempt < 48 && best == null; attempt++) {
			double angle = random.nextDouble() * Math.PI * 2;
			double dist = 1.2 + random.nextDouble() * 1.8;
			double x = player.getX() + Math.cos(angle) * dist;
			double z = player.getZ() + Math.sin(angle) * dist;
			for (int dy = 0; dy <= 1 && best == null; dy++) {
				double y = Math.floor(player.getY()) + dy;
				AABB box = new AABB(x - width / 2, y, z - width / 2, x + width / 2, y + height, z + width / 2);
				BlockPos below = BlockPos.containing(x, y - 0.5, z);
				boolean supported = !level.getBlockState(below).getCollisionShape(level, below).isEmpty()
						|| !level.getFluidState(below).isEmpty() || !level.getFluidState(BlockPos.containing(x, y, z)).isEmpty();
				if (supported && level.noCollision(box)) {
					best = new Vec3(x, y, z);
				}
			}
		}
		return best;
	}

	@Nullable
	private static BlockPos scanColumn(ServerLevel level, int x, int z, int fromY, int toY) {
		fromY = Math.min(fromY, level.getMaxY() - 3);
		toY = Math.max(toY, level.getMinY() + 1);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int y = fromY; y >= toY; y--) {
			pos.set(x, y, z);
			if (isStandable(level, pos)) {
				return pos.immutable();
			}
		}
		return null;
	}

	private static boolean isStandable(ServerLevel level, BlockPos feet) {
		BlockPos below = feet.below();
		BlockState ground = level.getBlockState(below);
		if (ground.getCollisionShape(level, below).isEmpty() || !level.getFluidState(below).isEmpty()) {
			return false;
		}
		if (!level.getFluidState(feet).isEmpty()) {
			return false;
		}
		AABB box = new AABB(feet.getX() + 0.05, feet.getY(), feet.getZ() + 0.05,
				feet.getX() + 0.95, feet.getY() + 2.3, feet.getZ() + 0.95);
		return level.noCollision(box);
	}

	private static boolean canSee(ServerPlayer player, BlockPos pos) {
		Vec3 target = Vec3.atBottomCenterOf(pos).add(0, 1.2, 0);
		Vec3 eye = player.getEyePosition();
		return player.level().clip(new net.minecraft.world.level.ClipContext(eye, target,
				net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE,
				player)).getType() == net.minecraft.world.phys.HitResult.Type.MISS;
	}
}
