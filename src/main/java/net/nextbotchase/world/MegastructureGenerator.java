package net.nextbotchase.world;

import java.util.List;
import java.util.concurrent.CompletableFuture;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;

/**
 * The Megastructure: an endless, empty concrete complex. A grid of enormous halls (24 x 24 blocks, 10 to 48 blocks
 * tall), each one picked from the world seed: open halls with massive pillars, pits with catwalks, raised
 * platforms with a mezzanine, pillar mazes, stepped terraces and stacks of crates. Some halls are walled off with
 * doorways. Fluorescent panels in the ceiling, no sky, no day or night.
 * <p>
 * Everything is worked out from the block position and the seed alone, so chunks always fit together.
 */
public class MegastructureGenerator extends ChunkGenerator {
	public static final MapCodec<MegastructureGenerator> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
			BiomeSource.CODEC.fieldOf("biome_source").forGetter(g -> g.biomeSource)
	).apply(instance, MegastructureGenerator::new));

	/** Players stand on y = FLOOR. */
	public static final int FLOOR = 64;
	public static final int CELL = 24;
	private static final int TOP = FLOOR + 52;
	private static final int[] HEIGHTS = {10, 12, 16, 20, 28, 40, 48};
	private static final int[] HEIGHT_WEIGHTS = {18, 20, 20, 16, 11, 8, 7};

	private enum Hall { OPEN, PIT, PLATFORMS, MAZE, TERRACES, CRATES }

	private static final int[] HALL_WEIGHTS = {28, 14, 14, 16, 10, 18};

	/** The world seed, set when the server starts (one server per game). */
	static volatile long worldSeed;

	private static final BlockState AIR = Blocks.AIR.defaultBlockState();
	private static final BlockState BEDROCK = Blocks.BEDROCK.defaultBlockState();
	private static final BlockState FILL = Blocks.GRAY_CONCRETE.defaultBlockState();
	private static final BlockState FLOOR_TILE = Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState();
	private static final BlockState FLOOR_SEAM = Blocks.GRAY_CONCRETE.defaultBlockState();
	private static final BlockState WALL = Blocks.WHITE_CONCRETE.defaultBlockState();
	private static final BlockState SKIRTING = Blocks.GRAY_CONCRETE.defaultBlockState();
	private static final BlockState CEILING = Blocks.SMOOTH_STONE.defaultBlockState();
	private static final BlockState PANEL = Blocks.SEA_LANTERN.defaultBlockState();
	private static final BlockState PILLAR = Blocks.POLISHED_ANDESITE.defaultBlockState();
	private static final BlockState STRIPE_YELLOW = Blocks.YELLOW_CONCRETE.defaultBlockState();
	private static final BlockState STRIPE_BLACK = Blocks.BLACK_CONCRETE.defaultBlockState();
	private static final BlockState METAL = Blocks.IRON_BLOCK.defaultBlockState();
	private static final BlockState RAILING_POST = Blocks.POLISHED_ANDESITE.defaultBlockState();
	private static final BlockState COPPER = Blocks.WAXED_OXIDIZED_COPPER.defaultBlockState();
	private static final BlockState WATER = Blocks.WATER.defaultBlockState();
	private static final BlockState STEP = Blocks.SMOOTH_STONE.defaultBlockState();
	private static final BlockState LAMP = Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15);

	public MegastructureGenerator(BiomeSource biomeSource) {
		super(biomeSource);
	}

	@Override
	protected MapCodec<? extends ChunkGenerator> codec() {
		return CODEC;
	}

	// ---------------------------------------------------------------- the layout

	/** One hall of the grid, the same every time for the same seed. */
	private record CellInfo(Hall hall, int height, Edge west, Edge north) {
	}

	/** The wall on one side of a hall, with a doorway (or none). */
	private record Edge(boolean wall, int doorFrom, int doorTo, int doorHeight) {
		static final Edge OPEN = new Edge(false, 0, 0, 0);
	}

	private static long hash(long a, long b, long salt) {
		long h = worldSeed ^ (a * 0x9E3779B97F4A7C15L) ^ (b * 0xC2B2AE3D27D4EB4FL) ^ (salt * 0x165667B19E3779F9L);
		h ^= h >>> 33;
		h *= 0xff51afd7ed558ccdL;
		h ^= h >>> 33;
		h *= 0xc4ceb9fe1a85ec53L;
		h ^= h >>> 33;
		return h;
	}

	private static int pick(long h, int[] weights) {
		int total = 0;
		for (int w : weights) {
			total += w;
		}
		int r = (int) Math.floorMod(h, total);
		for (int i = 0; i < weights.length; i++) {
			r -= weights[i];
			if (r < 0) {
				return i;
			}
		}
		return 0;
	}

	private static boolean isSpawn(int cx, int cz) {
		return cx == 0 && cz == 0;
	}

	private static CellInfo cell(int cx, int cz) {
		if (isSpawn(cx, cz)) {
			return new CellInfo(Hall.OPEN, 16, Edge.OPEN, Edge.OPEN);
		}
		Hall hall = Hall.values()[pick(hash(cx, cz, 1), HALL_WEIGHTS)];
		int height = HEIGHTS[pick(hash(cx, cz, 2), HEIGHT_WEIGHTS)];
		if (hall == Hall.PLATFORMS) {
			height = Math.max(height, 12);
		}
		Edge west = isSpawn(cx - 1, cz) ? Edge.OPEN : edge(cx, cz, 3, height);
		Edge north = isSpawn(cx, cz - 1) ? Edge.OPEN : edge(cx, cz, 4, height);
		return new CellInfo(hall, height, west, north);
	}

	private static Edge edge(int cx, int cz, int salt, int height) {
		long h = hash(cx, cz, salt);
		if (Math.floorMod(h, 100) >= 38) {
			return Edge.OPEN;
		}
		int width = 4 + (int) Math.floorMod(h >>> 8, 9);            // 4..12 wide
		int from = 2 + (int) Math.floorMod(h >>> 16, CELL - 3 - width);
		boolean archway = Math.floorMod(h >>> 24, 3) == 0;          // some doorways go all the way up
		int doorHeight = archway ? height : 4 + (int) Math.floorMod(h >>> 32, 4);
		return new Edge(true, from, from + width, doorHeight);
	}

	/** What's at one spot: the whole column of blocks from bedrock to the top. */
	private static void column(int x, int z, BlockState[] out) {
		int cx = Math.floorDiv(x, CELL);
		int cz = Math.floorDiv(z, CELL);
		int lx = x - cx * CELL;
		int lz = z - cz * CELL;
		CellInfo c = cell(cx, cz);
		int ceiling = FLOOR + c.height;

		out[0] = BEDROCK;
		for (int y = 1; y < FLOOR - 1; y++) {
			out[y] = FILL;
		}
		out[FLOOR - 1] = (lx % 8 == 0 || lz % 8 == 0) ? FLOOR_SEAM : FLOOR_TILE;
		for (int y = FLOOR; y < ceiling; y++) {
			out[y] = AIR;
		}
		for (int y = ceiling; y < TOP; y++) {
			out[y] = CEILING;
		}
		for (int y = TOP; y < out.length; y++) {
			out[y] = AIR;
		}
		// Fluorescent panels in the ceiling; hidden lamps lower down so the floor isn't pitch black.
		boolean panel = lx % 8 >= 3 && lx % 8 <= 4 && lz % 8 >= 3 && lz % 8 <= 4;
		if (panel) {
			out[ceiling] = PANEL;
		}
		if (lx % 8 == 4 && lz % 8 == 4) {
			out[Math.min(ceiling - 1, FLOOR + 6)] = LAMP;
		}

		switch (c.hall) {
			case OPEN -> open(lx, lz, ceiling, out);
			case PIT -> pit(lx, lz, out);
			case PLATFORMS -> platforms(lx, lz, out);
			case MAZE -> maze(lx, lz, ceiling, out);
			case TERRACES -> terraces(lx, lz, out);
			case CRATES -> crates(cx, cz, lx, lz, out);
		}

		// Walls with doorways on the west and north side of the hall.
		wall(c.west, lx, lz, ceiling, out);
		wall(c.north, lz, lx, ceiling, out);
	}

	/** {@code across} is the position across the wall (0 = on the wall), {@code along} the position along it. */
	private static void wall(Edge e, int across, int along, int ceiling, BlockState[] out) {
		if (!e.wall || across != 0) {
			return;
		}
		boolean inDoor = along >= e.doorFrom && along < e.doorTo;
		for (int y = FLOOR; y < ceiling; y++) {
			if (inDoor && y < FLOOR + e.doorHeight) {
				out[y] = AIR;
			} else {
				out[y] = y == FLOOR ? SKIRTING : WALL;
			}
		}
	}

	/** Massive pillars, each with a glowing band. */
	private static void open(int lx, int lz, int ceiling, BlockState[] out) {
		boolean px = lx == 6 || lx == 7 || lx == 17 || lx == 18;
		boolean pz = lz == 6 || lz == 7 || lz == 17 || lz == 18;
		if (px && pz) {
			for (int y = FLOOR; y < ceiling; y++) {
				out[y] = y == FLOOR + 3 ? PANEL : PILLAR;
			}
		}
	}

	/**
	 * A deep pit with water at the bottom, hazard stripes around it and a catwalk across: a 2-wide walkway with a
	 * border on each side, iron railings along the borders and a post at each end of a railing.
	 */
	private static void pit(int lx, int lz, BlockState[] out) {
		boolean inPit = lx >= 4 && lx <= 19 && lz >= 4 && lz <= 19;
		boolean rim = !inPit && lx >= 3 && lx <= 20 && lz >= 3 && lz <= 20;
		boolean railingRow = lz == 10 || lz == 13;
		if (rim) {
			out[FLOOR - 1] = ((lx + lz) / 2) % 2 == 0 ? STRIPE_YELLOW : STRIPE_BLACK;
			if (railingRow && (lx == 3 || lx == 20)) {
				out[FLOOR] = RAILING_POST; // the railings start and end at a post on the rim
			}
		}
		if (!inPit) {
			return;
		}
		for (int y = FLOOR - 7; y < FLOOR; y++) {
			out[y] = y == FLOOR - 7 ? WATER : AIR;
		}
		out[FLOOR - 8] = FILL;
		if (lz >= 10 && lz <= 13) {
			out[FLOOR - 1] = METAL; // walkway (11-12) and the border under each railing (10, 13)
		}
		if (railingRow) {
			out[FLOOR] = railing(true, true, false, false); // runs along the catwalk, joined to its neighbours
		}
	}

	/** Iron bars joined up on the given sides. */
	private static BlockState railing(boolean east, boolean west, boolean north, boolean south) {
		return Blocks.IRON_BARS.defaultBlockState()
				.setValue(IronBarsBlock.EAST, east).setValue(IronBarsBlock.WEST, west)
				.setValue(IronBarsBlock.NORTH, north).setValue(IronBarsBlock.SOUTH, south);
	}

	/** Raised platforms, and a mezzanine walkway reached by a staircase. */
	private static void platforms(int lx, int lz, BlockState[] out) {
		int raise = 0;
		if (lx >= 3 && lx <= 11 && lz >= 3 && lz <= 20) {
			raise = 1;
		} else if (lx >= 12 && lx <= 20 && lz >= 3 && lz <= 10) {
			raise = 2;
		}
		for (int y = FLOOR; y < FLOOR + raise; y++) {
			out[y] = STEP;
		}
		// Mezzanine: a walkway 6 blocks up along the south side.
		boolean mezzanine = lx >= 12 && lx <= 21 && lz >= 17 && lz <= 21;
		if (mezzanine) {
			out[FLOOR + 5] = METAL;
			if (lz == 17 && lx > 17 && lx < 21) {
				out[FLOOR + 6] = railing(true, true, false, false);
			} else if (lz == 17 && lx == 21) {
				out[FLOOR + 6] = RAILING_POST; // the railing ends at a post on the corner
			}
			if ((lx == 12 || lx == 21) && (lz == 17 || lz == 21)) {
				for (int y = FLOOR; y < FLOOR + 5; y++) {
					out[y] = PILLAR;
				}
			}
		}
		// Stairs up to it, one block at a time.
		if (lz >= 15 && lz <= 16 && lx >= 12 && lx <= 17) {
			int top = FLOOR + (lx - 11);
			for (int y = FLOOR; y < top; y++) {
				out[y] = STEP;
			}
		}
	}

	/** Pillars in a checker pattern: a maze of concrete. */
	private static void maze(int lx, int lz, int ceiling, BlockState[] out) {
		int bx = lx / 6;
		int bz = lz / 6;
		int ix = lx % 6;
		int iz = lz % 6;
		if ((bx + bz) % 2 == 0 && ix >= 1 && ix <= 3 && iz >= 1 && iz <= 3) {
			for (int y = FLOOR; y < ceiling; y++) {
				out[y] = PILLAR;
			}
		}
	}

	/** A stepped pyramid: one block up every two blocks in. */
	private static void terraces(int lx, int lz, BlockState[] out) {
		int edge = Math.min(Math.min(lx, CELL - 1 - lx), Math.min(lz, CELL - 1 - lz));
		int h = Math.min(edge / 2, 5);
		for (int y = FLOOR; y < FLOOR + h; y++) {
			out[y] = y == FLOOR + h - 1 ? FLOOR_TILE : STEP;
		}
	}

	/** Stacks of metal and copper crates. */
	private static void crates(int cx, int cz, int lx, int lz, BlockState[] out) {
		int sx = lx / 4;
		int sz = lz / 4;
		if (sx == 0 || sz == 0 || lx % 4 == 3 || lz % 4 == 3) {
			return; // keep the edges and an aisle around each stack free
		}
		long h = hash(cx * 8L + sx, cz * 8L + sz, 5);
		if (Math.floorMod(h, 100) >= 45) {
			return;
		}
		int height = 1 + (int) Math.floorMod(h >>> 8, 3);
		BlockState block = Math.floorMod(h >>> 16, 2) == 0 ? METAL : COPPER;
		for (int y = FLOOR; y < FLOOR + height; y++) {
			out[y] = block;
		}
	}

	// ---------------------------------------------------------------- generator plumbing

	@Override
	public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState randomState, StructureManager structureManager,
			ChunkAccess chunk) {
		int minX = chunk.getPos().getMinBlockX();
		int minZ = chunk.getPos().getMinBlockZ();
		int height = chunk.getHeight();
		int minY = chunk.getMinY();
		BlockState[] col = new BlockState[height];
		for (int dx = 0; dx < 16; dx++) {
			for (int dz = 0; dz < 16; dz++) {
				column(minX + dx, minZ + dz, col);
				for (int i = 0; i < height; i++) {
					BlockState state = col[i];
					if (state == null || state.isAir()) {
						continue;
					}
					int y = minY + i;
					LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(y));
					section.setBlockState(dx, y & 15, dz, state, false);
				}
			}
		}
		return CompletableFuture.completedFuture(chunk);
	}

	@Override
	public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState randomState) {
		BlockState[] col = new BlockState[level.getHeight()];
		column(x, z, col);
		return new NoiseColumn(level.getMinY(), col);
	}

	@Override
	public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState randomState) {
		BlockState[] col = new BlockState[level.getHeight()];
		column(x, z, col);
		for (int i = col.length - 1; i >= 0; i--) {
			if (col[i] != null && type.isOpaque().test(col[i])) {
				return level.getMinY() + i + 1;
			}
		}
		return level.getMinY();
	}

	@Override
	public void applyCarvers(WorldGenRegion region, long seed, RandomState randomState, BiomeManager biomeManager,
			StructureManager structureManager, ChunkAccess chunk) {
	}

	@Override
	public void buildSurface(WorldGenRegion region, StructureManager structureManager, RandomState randomState, ChunkAccess chunk) {
	}

	@Override
	public void spawnOriginalMobs(WorldGenRegion region) {
	}

	@Override
	public int getGenDepth() {
		return 256;
	}

	@Override
	public int getSeaLevel() {
		return 0;
	}

	@Override
	public int getMinY() {
		return 0;
	}

	@Override
	public void addDebugScreenInfo(List<String> lines, RandomState randomState, BlockPos pos) {
		CellInfo c = cell(Math.floorDiv(pos.getX(), CELL), Math.floorDiv(pos.getZ(), CELL));
		lines.add("Megastructure hall: " + c.hall.name().toLowerCase() + ", " + c.height + " blocks tall");
	}

	/**
	 * The corner of the nearest hall with a pit in it (for tests and tools), or null if none within {@code radius} halls.
	 */
	public static BlockPos findPitHall(int radius) {
		for (int r = 1; r <= radius; r++) {
			for (int cx = -r; cx <= r; cx++) {
				for (int cz = -r; cz <= r; cz++) {
					if ((Math.abs(cx) == r || Math.abs(cz) == r) && cell(cx, cz).hall == Hall.PIT) {
						return new BlockPos(cx * CELL, FLOOR, cz * CELL);
					}
				}
			}
		}
		return null;
	}

	/** Where new players appear: the middle of the open hall at the origin. */
	public static BlockPos spawnPos() {
		return new BlockPos(CELL / 2, FLOOR, CELL / 2);
	}
}
