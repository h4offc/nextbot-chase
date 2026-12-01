package net.nextbotchase.game;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Maps out where a player can get to on foot, so Escape never puts a key or the exit somewhere nobody can reach.
 * <p>
 * Moves a player can always make in a Nextbot world: walk to a neighbouring block on the same level, step or jump up
 * one block, or walk off an edge and drop any height (there is no fall damage). Water, gaps to jump across and
 * anything fancier don't count, so what this finds is reachable for sure. Only loaded chunks are explored.
 */
final class Reachability {
	private static final int MAX_DROP = 64;
	private static final int MAX_NODES = 250_000;
	private static final Direction[] SIDES = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};

	/** Spots (feet positions) reachable from the starts, and, if asked, those from which you can also get back. */
	record Result(LongOpenHashSet reachable, @Nullable LongOpenHashSet roundTrip) {
	}

	private Reachability() {
	}

	/** Where the players stand (or will land, if they are mid-jump), as starting points. */
	static List<BlockPos> startsOf(ServerLevel level, List<ServerPlayer> players) {
		List<BlockPos> starts = new ArrayList<>();
		for (ServerPlayer player : players) {
			if (player.level() != level) {
				continue;
			}
			BlockPos.MutableBlockPos pos = player.blockPosition().mutable();
			for (int i = 0; i < MAX_DROP && pos.getY() > level.getMinY(); i++, pos.move(Direction.DOWN)) {
				if (standable(level, pos)) {
					starts.add(pos.immutable());
					break;
				}
			}
		}
		return starts;
	}

	/**
	 * Explores everything reachable within {@code radius} blocks (horizontally) of the starts.
	 *
	 * @param roundTrip also work out from which of those spots you can walk back to a start
	 */
	static Result explore(ServerLevel level, List<BlockPos> starts, int radius, boolean roundTrip) {
		LongOpenHashSet seen = new LongOpenHashSet();
		Long2ObjectOpenHashMap<LongArrayList> cameFrom = roundTrip ? new Long2ObjectOpenHashMap<>() : null;
		LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
		for (BlockPos start : starts) {
			if (seen.add(start.asLong())) {
				queue.enqueue(start.asLong());
			}
		}
		long radiusSq = (long) radius * radius;
		BlockPos.MutableBlockPos next = new BlockPos.MutableBlockPos();
		while (!queue.isEmpty() && seen.size() < MAX_NODES) {
			long here = queue.dequeueLong();
			int x = BlockPos.getX(here);
			int y = BlockPos.getY(here);
			int z = BlockPos.getZ(here);
			for (Direction side : SIDES) {
				int nx = x + side.getStepX();
				int nz = z + side.getStepZ();
				if (!near(starts, nx, nz, radiusSq) || !level.hasChunk(nx >> 4, nz >> 4)) {
					continue;
				}
				long to = step(level, x, y, z, nx, nz, next);
				if (to == Long.MIN_VALUE) {
					continue;
				}
				if (cameFrom != null) {
					cameFrom.computeIfAbsent(to, k -> new LongArrayList()).add(here);
				}
				if (seen.add(to)) {
					queue.enqueue(to);
				}
			}
		}
		if (cameFrom == null) {
			return new Result(seen, null);
		}
		// Walk the moves backwards from the starts: whatever that reaches can get back to a start.
		LongOpenHashSet back = new LongOpenHashSet();
		for (BlockPos start : starts) {
			if (back.add(start.asLong())) {
				queue.enqueue(start.asLong());
			}
		}
		while (!queue.isEmpty()) {
			LongArrayList from = cameFrom.get(queue.dequeueLong());
			if (from == null) {
				continue;
			}
			for (int i = 0; i < from.size(); i++) {
				long previous = from.getLong(i);
				if (back.add(previous)) {
					queue.enqueue(previous);
				}
			}
		}
		return new Result(seen, back);
	}

	/** Where you end up moving from (x, y, z) into the column (nx, nz), or Long.MIN_VALUE if you can't. */
	private static long step(ServerLevel level, int x, int y, int z, int nx, int nz, BlockPos.MutableBlockPos pos) {
		pos.set(nx, y, nz);
		if (standable(level, pos)) {
			return pos.asLong(); // same level
		}
		if (passable(level, pos) && passable(level, pos.setY(y + 1))) {
			// Off the edge: fall to whatever is below (no fall damage).
			for (int d = 1; d <= MAX_DROP && y - d > level.getMinY(); d++) {
				pos.setY(y - d);
				if (standable(level, pos)) {
					return pos.asLong();
				}
				if (!passable(level, pos)) {
					return Long.MIN_VALUE;
				}
			}
			return Long.MIN_VALUE;
		}
		// A block in the way: step (or jump) up onto it, if there's head room to jump here.
		pos.set(nx, y + 1, nz);
		if (standable(level, pos) && passable(level, new BlockPos(x, y + 2, z))) {
			return pos.asLong();
		}
		return Long.MIN_VALUE;
	}

	private static boolean near(List<BlockPos> starts, int x, int z, long radiusSq) {
		for (BlockPos start : starts) {
			long dx = x - start.getX();
			long dz = z - start.getZ();
			if (dx * dx + dz * dz <= radiusSq) {
				return true;
			}
		}
		return false;
	}

	/** Solid ground below, and room for a player (two free blocks) above it. */
	static boolean standable(ServerLevel level, BlockPos feet) {
		BlockPos below = feet.below();
		BlockState ground = level.getBlockState(below);
		if (ground.getCollisionShape(level, below).isEmpty() || !ground.getFluidState().isEmpty()) {
			return false;
		}
		return passable(level, feet) && passable(level, feet.above());
	}

	/** Full, flat ground: where a key or the exit looks right (not on top of a railing or a fence). */
	static boolean solidFloor(ServerLevel level, BlockPos feet) {
		BlockPos below = feet.below();
		return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
	}

	private static boolean passable(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty();
	}
}
