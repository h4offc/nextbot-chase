package net.nextbotchase.game;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.nextbotchase.NextbotChase;

/**
 * The Escape mode's goal: keys are scattered around; when everyone together has found them all, an exit opens
 * somewhere far away. Players who reach it escape (and win).
 * <p>
 * Keys and the exit are vanilla display entities (a glowing trial key; a green glowing doorway with an "EXIT" sign),
 * tagged so leftovers can always be cleaned up.
 */
final class EscapeObjective {
	static final String TAG = "nextbotchase_escape";
	private static final double PICKUP_RANGE = 1.5;
	private static final double EXIT_RANGE = 2.0;
	/** Keys go at least this far (and at most KEY_MAX_DISTANCE) from where the players start. */
	private static final int KEY_MIN_DISTANCE = 20;
	private static final int KEY_MAX_DISTANCE = 110;

	private record Key(Vec3 pos, UUID display) {
	}

	private final List<Key> keys = new ArrayList<>();
	private int total;
	private int found;
	@Nullable
	private ServerLevel level;
	@Nullable
	private Vec3 exit;
	private final List<UUID> exitDisplays = new ArrayList<>();
	/** The players still running, as of this tick. */
	private List<ServerPlayer> running = List.of();

	/** Set while {@link #summon} runs, so the entity-load hook can hand back what was summoned. */
	private static boolean summoning;
	@Nullable
	private static UUID lastSummoned;

	/**
	 * Watches tagged display entities as they load: catches the ones we summon, and removes keys or exits left over
	 * from an earlier round (say, the server stopped mid-round while their chunk wasn't loaded).
	 */
	static void register() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (!entity.getTags().contains(TAG)) {
				return;
			}
			if (summoning) {
				lastSummoned = entity.getUUID();
			} else if (!ChaseGame.get().ownsEscapeEntity(entity.getUUID())) {
				level.getServer().execute(() -> {
					if (!entity.isRemoved()) {
						entity.discard();
					}
				});
			}
		});
	}

	boolean owns(UUID id) {
		return this.exitDisplays.contains(id) || this.keys.stream().anyMatch(k -> k.display.equals(id));
	}

	int found() {
		return this.found;
	}

	int total() {
		return this.total;
	}

	@Nullable
	Vec3 exit() {
		return this.exit;
	}

	/**
	 * Scatters the keys around the players: only where they can walk to and back from, on solid floor, and spread
	 * out (each key goes as far as it can from the others).
	 */
	void placeKeys(MinecraftServer server, List<ServerPlayer> players, int count, RandomSource random) {
		if (players.isEmpty()) {
			return;
		}
		this.level = players.get(0).level();
		List<BlockPos> starts = Reachability.startsOf(this.level, players);
		int radius = keyRadius(players.get(0));
		LongArrayList spots = new LongArrayList();
		if (!starts.isEmpty()) {
			Reachability.Result map = Reachability.explore(this.level, starts, radius, true);
			int minDist = Math.min(KEY_MIN_DISTANCE, radius / 3);
			for (long spot : map.roundTrip()) {
				BlockPos pos = BlockPos.of(spot);
				if (distanceToNearest(starts, pos) >= minDist && Reachability.solidFloor(this.level, pos)) {
					spots.add(spot);
				}
			}
			NextbotChase.LOGGER.info("Escape: {} reachable spots ({} for keys) within {} blocks",
					map.reachable().size(), spots.size(), radius);
		}
		List<Vec3> chosen = new ArrayList<>();
		for (int i = 0; i < count && !spots.isEmpty(); i++) {
			// Best of a handful of random spots: the one farthest from the keys so far (and from the players).
			long best = 0;
			double bestScore = -1;
			for (int tries = 0; tries < 48; tries++) {
				long spot = spots.getLong(random.nextInt(spots.size()));
				Vec3 pos = Vec3.atBottomCenterOf(BlockPos.of(spot));
				double score = Double.MAX_VALUE;
				for (Vec3 other : chosen) {
					score = Math.min(score, other.distanceTo(pos));
				}
				score = Math.min(score, distanceToNearest(starts, BlockPos.of(spot)) * 1.5);
				if (score > bestScore) {
					bestScore = score;
					best = spot;
				}
			}
			Vec3 pos = Vec3.atBottomCenterOf(BlockPos.of(best));
			chosen.add(pos);
			UUID display = summon(server, this.level, pos.add(0, 0.7, 0), "item_display",
					"item:{id:\"minecraft:trial_key\",count:1},billboard:\"center\",glow_color_override:16766720,view_range:4f,"
							+ "transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],"
							+ "scale:[1.3f,1.3f,1.3f]}");
			if (display != null) {
				this.keys.add(new Key(pos, display));
			}
		}
		this.total = this.keys.size();
	}

	/** How far out keys go: wide, but never past what the players can see (or what the server keeps loaded). */
	private static int keyRadius(ServerPlayer player) {
		return (int) Math.max(24, Math.min(KEY_MAX_DISTANCE, ChaseGame.reachRadius(player) * 0.9));
	}

	private static double distanceToNearest(List<BlockPos> starts, BlockPos pos) {
		double best = Double.MAX_VALUE;
		for (BlockPos start : starts) {
			double dx = start.getX() - pos.getX();
			double dz = start.getZ() - pos.getZ();
			best = Math.min(best, Math.sqrt(dx * dx + dz * dz));
		}
		return best;
	}

	/** The key closest to this player, for the HUD's pointer. */
	@Nullable
	Vec3 nearestKey(ServerPlayer player) {
		if (player.level() != this.level) {
			return null;
		}
		Vec3 best = null;
		for (Key key : this.keys) {
			if (best == null || key.pos.distanceToSqr(player.position()) < best.distanceToSqr(player.position())) {
				best = key.pos;
			}
		}
		return best;
	}

	/**
	 * Picks up keys players touch, opens the exit once all are found, and lets players out through it.
	 *
	 * @return the players who reached the exit this tick
	 */
	List<ServerPlayer> tick(MinecraftServer server, List<ServerPlayer> running, int tick, ChaseGame game) {
		List<ServerPlayer> escaped = new ArrayList<>();
		if (this.level == null) {
			return escaped;
		}
		this.running = running;
		if (this.total == 0 && this.exit == null && !running.isEmpty()) {
			this.openExit(server, running.get(0), game); // no room for keys anywhere: straight to the exit
		}
		for (ServerPlayer player : running) {
			if (player.level() != this.level) {
				continue;
			}
			for (Key key : List.copyOf(this.keys)) {
				Vec3 feet = player.position();
				double dx = feet.x - key.pos.x;
				double dz = feet.z - key.pos.z;
				if (dx * dx + dz * dz < PICKUP_RANGE * PICKUP_RANGE && Math.abs(feet.y - key.pos.y) < 2.0) {
					this.collect(server, player, key, game);
				}
			}
			if (this.exit != null) {
				Vec3 feet = player.position();
				double dx = feet.x - this.exit.x;
				double dz = feet.z - this.exit.z;
				if (dx * dx + dz * dz < EXIT_RANGE * EXIT_RANGE && Math.abs(feet.y - this.exit.y) < 3.0) {
					escaped.add(player);
				}
			}
		}
		if (tick % 10 == 0) {
			this.sparkle();
		}
		return escaped;
	}

	private void collect(MinecraftServer server, ServerPlayer player, Key key, ChaseGame game) {
		this.keys.remove(key);
		Entity display = this.level.getEntity(key.display);
		if (display != null) {
			display.discard();
		}
		this.found++;
		this.level.playSound(null, key.pos.x, key.pos.y, key.pos.z, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0f, 0.7f);
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			ChaseGame.sound(p, SoundEvents.NOTE_BLOCK_CHIME.value(), 0.8f, 0.6f + 0.1f * this.found);
		}
		ChaseGame.broadcast(server, Component.translatable("nextbotchase.message.key_found", player.getDisplayName(),
				this.found, this.total).withStyle(ChatFormatting.GOLD));
		if (this.found >= this.total) {
			this.openExit(server, player, game);
		}
		game.syncAll(server); // the HUD's pointer moves on to the next key right away
	}

	/** All keys found: an exit opens somewhere far away. */
	private void openExit(MinecraftServer server, ServerPlayer opener, ChaseGame game) {
		this.exit = Vec3.atBottomCenterOf(this.findExitSpot(opener));
		Vec3 e = this.exit;
		// A green glowing doorway with a floating "EXIT" sign above it.
		UUID door = summon(server, this.level, e, "block_display",
				"block_state:{Name:\"minecraft:lime_stained_glass\"},glow_color_override:65280,view_range:4f,"
						+ "transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[-1f,0f,-1f],"
						+ "scale:[2f,3f,2f]}");
		UUID sign = summon(server, this.level, e.add(0, 3.6, 0), "text_display",
				"text:{text:\"EXIT\",color:\"green\",bold:true},billboard:\"center\",background:0,view_range:4f,"
						+ "transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],"
						+ "scale:[3f,3f,3f]}");
		if (door != null) {
			this.exitDisplays.add(door);
		}
		if (sign != null) {
			this.exitDisplays.add(sign);
		}
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			ChaseGame.sound(p, SoundEvents.BEACON_ACTIVATE, 1.0f, 1.0f);
		}
		ChaseGame.broadcast(server, Component.translatable("nextbotchase.message.exit_open").withStyle(ChatFormatting.GREEN));
		game.onExitOpened(server);
	}

	/**
	 * Somewhere far from whoever found the last key, but where the runners can walk to: ideally 45-90 blocks away,
	 * otherwise the farthest reachable spot.
	 */
	private BlockPos findExitSpot(ServerPlayer opener) {
		List<ServerPlayer> from = new ArrayList<>(this.running);
		if (!from.contains(opener)) {
			from.add(opener);
		}
		List<BlockPos> starts = Reachability.startsOf(this.level, from);
		if (starts.isEmpty()) {
			return opener.blockPosition();
		}
		Reachability.Result map = Reachability.explore(this.level, starts, Math.max(keyRadius(opener), 60), false);
		RandomSource random = opener.getRandom();
		LongArrayList ideal = new LongArrayList();
		long farthest = starts.get(0).asLong();
		double farthestDist = -1;
		for (long spot : map.reachable()) {
			BlockPos pos = BlockPos.of(spot);
			if (!Reachability.solidFloor(this.level, pos)) {
				continue;
			}
			double dx = pos.getX() + 0.5 - opener.getX();
			double dz = pos.getZ() + 0.5 - opener.getZ();
			double dist = Math.sqrt(dx * dx + dz * dz);
			if (dist >= 45 && dist <= 90) {
				ideal.add(spot);
			}
			if (dist > farthestDist) {
				farthestDist = dist;
				farthest = spot;
			}
		}
		return BlockPos.of(ideal.isEmpty() ? farthest : ideal.getLong(random.nextInt(ideal.size())));
	}

	/** Sparkles around the keys, and a pillar of light over the exit so it can be seen from afar. */
	private void sparkle() {
		for (Key key : this.keys) {
			this.level.sendParticles(ParticleTypes.END_ROD, key.pos.x, key.pos.y + 0.8, key.pos.z, 2, 0.25, 0.3, 0.25, 0.01);
		}
		if (this.exit != null) {
			for (int i = 0; i < 16; i++) {
				this.level.sendParticles(ParticleTypes.HAPPY_VILLAGER, true, true, this.exit.x, this.exit.y + i * 1.5,
						this.exit.z, 1, 0.3, 0.2, 0.3, 0.0);
			}
		}
	}

	/** Removes the keys and the exit (end of the round). */
	void cleanup() {
		if (this.level == null) {
			return;
		}
		for (Key key : this.keys) {
			Entity display = this.level.getEntity(key.display);
			if (display != null) {
				display.discard();
			}
		}
		for (UUID id : this.exitDisplays) {
			Entity display = this.level.getEntity(id);
			if (display != null) {
				display.discard();
			}
		}
		this.keys.clear();
		this.exitDisplays.clear();
	}

	/** Summons a glowing, full-bright display entity and returns its id. */
	@Nullable
	private static UUID summon(MinecraftServer server, ServerLevel level, Vec3 pos, String type, String data) {
		String id = level.dimension().identifier().toString();
		String command = String.format(Locale.ROOT,
				"execute in %s run summon minecraft:%s %.3f %.3f %.3f {Tags:[\"%s\"],Glowing:1b,brightness:{sky:15,block:15},%s}",
				id, type, pos.x, pos.y, pos.z, TAG, data);
		summoning = true;
		lastSummoned = null;
		try {
			server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
		} finally {
			summoning = false;
		}
		return lastSummoned;
	}
}
