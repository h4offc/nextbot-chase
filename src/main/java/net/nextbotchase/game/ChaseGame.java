package net.nextbotchase.game;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.nextbotchase.entity.NextbotEntity;
import net.nextbotchase.bots.BotRegistry;
import net.nextbotchase.config.NextbotConfig;
import net.nextbotchase.network.CaughtPayload;
import net.nextbotchase.network.StatePayload;
import net.nextbotchase.registry.ModEntities;

/**
 * Runs rounds: lobby -> head start countdown -> nextbots hunt -> results -> back to lobby.
 * Only one round runs at a time per server, with every non-creative player taking part.
 */
public final class ChaseGame {
	private static final ChaseGame INSTANCE = new ChaseGame();

	public static final int ENDING_TICKS = 6 * 20;

	/** Round settings. Times are in seconds. */
	public record Settings(int durationSeconds, int headStartSeconds, int startBots, int maxBots, int botIntervalSeconds,
			int escapeKeys) {
		/** The values from the settings menu / settings.json. */
		public static Settings fromConfig() {
			NextbotConfig.Values c = NextbotConfig.get().values().clamped();
			return new Settings(c.roundSeconds(), c.headStartSeconds(), c.startBots(), c.maxBots(), c.botIntervalSeconds(),
					c.escapeKeys());
		}
	}

	private static final class Runner {
		final String name;
		final ResourceKey<Level> startDimension;
		final Vec3 startPos;
		final float startYaw;
		boolean caught;
		/** Escape: made it out through the exit. */
		boolean escaped;
		int survivedTicks;

		Runner(ServerPlayer player) {
			this.name = player.getGameProfile().name();
			this.startDimension = player.level().dimension();
			this.startPos = player.position();
			this.startYaw = player.getYRot();
		}
	}

	private RoundPhase phase = RoundPhase.LOBBY;
	@Nullable
	private ChaseMode mode;
	private Settings settings = Settings.fromConfig();
	private int phaseTicks;
	private int runningTicks;
	private int nextBotTicks;
	private int skinCursor;
	/** How many nextbots should be hunting right now (lost ones are replaced). */
	private int wantedBots;
	private final Map<UUID, Runner> runners = new LinkedHashMap<>();
	/** Players who joined mid-round and were put in spectator; restored at round end. */
	private final Set<UUID> lateJoiners = new java.util.HashSet<>();
	private final List<NextbotEntity> bots = new ArrayList<>();
	/** Escape mode's keys and exit, while an Escape round is running. */
	@Nullable
	private EscapeObjective escape;

	private ChaseGame() {
	}

	public static ChaseGame get() {
		return INSTANCE;
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(server -> INSTANCE.tick(server));
		// DISCONNECT can fire on a network thread; the round state belongs to the server thread.
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			UUID id = handler.player.getUUID();
			Component name = handler.player.getDisplayName();
			server.execute(() -> INSTANCE.onLeave(server, id, name));
		});
		EscapeObjective.register();
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			// Remember who is spectating because of the round so they get restored next time.
			for (Map.Entry<UUID, Runner> e : INSTANCE.runners.entrySet()) {
				if (e.getValue().caught || e.getValue().escaped) {
					NextbotWorldData.get(server).markForRestore(e.getKey());
				}
			}
			for (UUID id : INSTANCE.lateJoiners) {
				NextbotWorldData.get(server).markForRestore(id);
			}
			INSTANCE.clearState();
		});
	}

	public RoundPhase phase() {
		return phase;
	}

	// ---------------------------------------------------------------- starting / stopping

	/** @return an error message, or null if the round started */
	@Nullable
	public Component start(MinecraftServer server, ChaseMode mode, Settings settings) {
		if (!ModeRules.isEnabled(server)) {
			return Component.translatable("nextbotchase.error.not_nextbot_world");
		}
		if (this.phase != RoundPhase.LOBBY) {
			return Component.translatable("nextbotchase.error.already_running");
		}
		if (!mode.isImplemented()) {
			return Component.translatable("nextbotchase.error.mode_not_ready", Component.translatable(mode.translationKey()));
		}

		this.clearState();
		// Clear out test nextbots from /nextbot spawn so the round starts fair.
		for (ServerLevel level : server.getAllLevels()) {
			for (NextbotEntity stray : level.getEntities(ModEntities.NEXTBOT, bot -> true)) {
				stray.discard();
			}
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (!player.isCreative() && !player.isSpectator()) {
				this.runners.put(player.getUUID(), new Runner(player));
			}
		}
		if (this.runners.isEmpty()) {
			return Component.translatable("nextbotchase.error.no_players");
		}

		this.mode = mode;
		this.settings = settings;
		this.phase = RoundPhase.COUNTDOWN;
		this.phaseTicks = Math.max(1, settings.headStartSeconds() * 20);

		for (ServerPlayer player : this.participants(server)) {
			title(player, Component.translatable("nextbotchase.title.get_ready").withStyle(ChatFormatting.GOLD),
					Component.translatable("nextbotchase.title.head_start", settings.headStartSeconds()), 5, 50, 10);
		}
		broadcast(server, Component.translatable("nextbotchase.message.round_started",
				Component.translatable(mode.translationKey()).withStyle(ChatFormatting.RED), this.runners.size()));
		this.syncAll(server);
		return null;
	}

	/** Stops a round immediately (command, mode switched off, ...). */
	public void forceStop(MinecraftServer server, @Nullable Component reason) {
		if (this.phase == RoundPhase.LOBBY) {
			return;
		}
		if (reason != null) {
			broadcast(server, reason);
		}
		this.resetToLobby(server);
	}

	// ---------------------------------------------------------------- ticking

	private void tick(MinecraftServer server) {
		switch (this.phase) {
			case LOBBY -> {
			}
			case COUNTDOWN -> this.tickCountdown(server);
			case RUNNING -> this.tickRunning(server);
			case ENDING -> {
				if (--this.phaseTicks <= 0) {
					this.resetToLobby(server);
				}
			}
		}
		if (server.getTickCount() % 10 == 0) {
			this.syncAll(server);
		}
	}

	private void tickCountdown(MinecraftServer server) {
		this.phaseTicks--;
		if (this.phaseTicks > 0 && this.phaseTicks <= 60 && this.phaseTicks % 20 == 0) {
			int seconds = this.phaseTicks / 20;
			for (ServerPlayer player : this.participants(server)) {
				title(player, Component.literal(String.valueOf(seconds)).withStyle(ChatFormatting.RED), Component.empty(), 0, 20, 0);
				sound(player, SoundEvents.NOTE_BLOCK_HAT.value(), 1.0f, 0.8f);
			}
		}
		if (this.phaseTicks > 0) {
			return;
		}

		this.phase = RoundPhase.RUNNING;
		this.phaseTicks = this.settings.durationSeconds() * 20;
		this.runningTicks = 0;
		this.nextBotTicks = this.settings.botIntervalSeconds() * 20;
		this.wantedBots = this.settings.startBots();
		for (int i = 0; i < this.settings.startBots(); i++) {
			this.spawnBot(server);
		}
		Component subtitle = Component.translatable("nextbotchase.title.they_are_coming");
		if (this.mode == ChaseMode.ESCAPE) {
			this.escape = new EscapeObjective();
			this.escape.placeKeys(server, this.aliveRunners(server), this.settings.escapeKeys(), server.overworld().getRandom());
			subtitle = Component.translatable("nextbotchase.title.find_keys", this.escape.total()).withStyle(ChatFormatting.GOLD);
		}
		for (ServerPlayer player : this.participants(server)) {
			title(player, Component.translatable("nextbotchase.title.run").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD),
					subtitle, 0, 40, 10);
		}
	}

	private void tickRunning(MinecraftServer server) {
		this.phaseTicks--;
		this.runningTicks++;
		this.bots.removeIf(bot -> bot.isRemoved());

		for (Map.Entry<UUID, Runner> e : this.runners.entrySet()) {
			if (!e.getValue().caught && !e.getValue().escaped) {
				e.getValue().survivedTicks = this.runningTicks;
			}
		}
		if (this.escape != null) {
			for (ServerPlayer player : this.escape.tick(server, this.aliveRunners(server), this.runningTicks, this)) {
				this.onEscaped(server, player);
			}
			if (this.phase != RoundPhase.RUNNING) {
				return;
			}
		}

		if (--this.nextBotTicks <= 0) {
			this.nextBotTicks = this.settings.botIntervalSeconds() * 20;
			if (this.wantedBots < this.settings.maxBots()) {
				this.wantedBots++;
				if (this.spawnBot(server)) {
					broadcast(server, Component.translatable("nextbotchase.message.another_bot").withStyle(ChatFormatting.RED));
				}
			}
		}
		if (this.runningTicks % 20 == 0) {
			this.keepHuntersClose(server);
		}

		if (this.aliveRunners(server).isEmpty()) {
			this.endRound(server, this.anyEscaped());
		} else if (this.phaseTicks <= 0) {
			// Survive: lasting until the end is the win. Escape: only those who got out win.
			this.endRound(server, this.mode != ChaseMode.ESCAPE || this.anyEscaped());
		}
	}

	private boolean anyEscaped() {
		return this.runners.values().stream().anyMatch(r -> r.escaped);
	}

	/** Escape: a player made it through the exit. They're safe and watch the rest of the round. */
	private void onEscaped(MinecraftServer server, ServerPlayer player) {
		Runner runner = this.runners.get(player.getUUID());
		if (runner == null || runner.caught || runner.escaped) {
			return;
		}
		runner.escaped = true;
		runner.survivedTicks = this.runningTicks;
		player.setGameMode(GameType.SPECTATOR);
		title(player, Component.translatable("nextbotchase.title.escaped").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD),
				Component.translatable("nextbotchase.title.escaped_sub", formatTime(runner.survivedTicks)), 5, 60, 20);
		sound(player, SoundEvents.PLAYER_LEVELUP, 1.0f, 1.0f);
		broadcast(server, Component.translatable("nextbotchase.message.escaped", player.getDisplayName(),
				formatTime(runner.survivedTicks)).withStyle(ChatFormatting.GREEN));
		this.syncAll(server);
		if (this.aliveRunners(server).isEmpty()) {
			this.endRound(server, true);
		}
	}

	/** Escape: the exit just opened. One more nextbot comes to stop the runners getting out. */
	void onExitOpened(MinecraftServer server) {
		this.wantedBots++;
		if (this.spawnBot(server)) {
			broadcast(server, Component.translatable("nextbotchase.message.another_bot").withStyle(ChatFormatting.RED));
		}
		this.syncAll(server);
	}

	/** Whether a tagged Escape display entity belongs to the round that is running now. */
	boolean ownsEscapeEntity(UUID id) {
		return this.escape != null && this.escape.owns(id);
	}

	/**
	 * How far away a nextbot may be from a player and still be seen (and move at all): the smaller of the player's
	 * view distance and the server's simulation distance, minus a chunk.
	 */
	public static double reachRadius(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		int view = Math.min(player.requestedViewDistance(), server.getPlayerList().getViewDistance());
		int chunks = Math.min(view, server.getPlayerList().getSimulationDistance());
		return Math.max(24.0, (chunks - 1) * 16.0);
	}

	/**
	 * Checks the hunters every second: a nextbot left in a dimension where no runner is any more starts over near
	 * them, and nextbots that were removed (by /kill, say) are replaced.
	 */
	private void keepHuntersClose(MinecraftServer server) {
		this.bots.removeIf(NextbotEntity::isRemoved);
		List<ServerPlayer> alive = this.aliveRunners(server);
		if (alive.isEmpty()) {
			return;
		}
		for (NextbotEntity bot : List.copyOf(this.bots)) {
			ServerPlayer nearest = null;
			double best = Double.MAX_VALUE;
			for (ServerPlayer player : alive) {
				if (player.level() == bot.level() && player.distanceToSqr(bot) < best) {
					best = player.distanceToSqr(bot);
					nearest = player;
				}
			}
			if (nearest == null) {
				// Everyone left this dimension: start over near one of them.
				bot.discard();
				continue;
			}
		}
		this.bots.removeIf(NextbotEntity::isRemoved);
		int missing = this.wantedBots - this.bots.size(); // wantedBots only goes past maxBots for the Escape exit
		for (int i = 0; i < missing; i++) {
			this.spawnBot(server);
		}
	}

	private boolean spawnBot(MinecraftServer server) {
		List<ServerPlayer> alive = this.aliveRunners(server);
		if (alive.isEmpty()) {
			return false;
		}
		RandomSource random = server.overworld().getRandom();
		ServerPlayer near = alive.get(random.nextInt(alive.size()));
		ServerLevel level = near.level();
		// Out of sight, but within what they can see (small render distances included).
		int max = (int) Math.min(40, reachRadius(near) * 0.85);
		int min = Math.min(24, max * 3 / 5);
		BlockPos spot = reachableSpawn(level, near, min, max, random);
		if (spot == null) {
			spot = SpawnFinder.findSpotNear(level, near, min, max, random);
		}
		if (spot == null) {
			spot = SpawnFinder.findSpotNear(level, near, 10, Math.max(12, min), random);
		}
		if (spot == null) {
			return false;
		}
		NextbotEntity bot = ModEntities.NEXTBOT.create(level, EntitySpawnReason.EVENT);
		if (bot == null) {
			return false;
		}
		List<String> ids = BotRegistry.enabledIds();
		bot.setBot(ids.isEmpty() ? BotRegistry.FALLBACK_ID : ids.get(this.skinCursor++ % ids.size()));
		bot.snapTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, random.nextFloat() * 360f, 0f);
		level.addFreshEntity(bot);
		this.bots.add(bot);
		return true;
	}

	/**
	 * A spot out of the player's sight from which a nextbot can walk to them (so not at the bottom of a pit they
	 * can't climb out of). Null if there's none, say when the player is swimming.
	 */
	@Nullable
	private static BlockPos reachableSpawn(ServerLevel level, ServerPlayer player, int min, int max, RandomSource random) {
		List<BlockPos> starts = Reachability.startsOf(level, List.of(player));
		if (starts.isEmpty()) {
			return null;
		}
		Reachability.Result map = Reachability.explore(level, starts, max + 2, true);
		List<BlockPos> hidden = new ArrayList<>();
		List<BlockPos> any = new ArrayList<>();
		for (long spot : map.roundTrip()) {
			BlockPos pos = BlockPos.of(spot);
			double dx = pos.getX() + 0.5 - player.getX();
			double dz = pos.getZ() + 0.5 - player.getZ();
			double dist = Math.sqrt(dx * dx + dz * dz);
			if (dist < min || dist > max || !SpawnFinder.fitsNextbot(level, pos)) {
				continue;
			}
			any.add(pos);
		}
		// Check sight only for a sample: it's the expensive part.
		for (int i = 0; i < 40 && !any.isEmpty(); i++) {
			BlockPos pos = any.get(random.nextInt(any.size()));
			if (!SpawnFinder.canSee(player, pos)) {
				hidden.add(pos);
				break;
			}
		}
		if (!hidden.isEmpty()) {
			return hidden.get(0);
		}
		return any.isEmpty() ? null : any.get(random.nextInt(any.size()));
	}

	private void endRound(MinecraftServer server, boolean survivorsWin) {
		this.phase = RoundPhase.ENDING;
		this.phaseTicks = ENDING_TICKS;
		for (NextbotEntity bot : this.bots) {
			bot.getNavigation().stop();
		}

		boolean escapeMode = this.mode == ChaseMode.ESCAPE;
		List<String> survivors = new ArrayList<>();
		for (Runner runner : this.runners.values()) {
			if (escapeMode ? runner.escaped : !runner.caught) {
				survivors.add(runner.name);
			}
		}

		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			Runner runner = this.runners.get(player.getUUID());
			boolean won = runner != null && (escapeMode ? runner.escaped : !runner.caught);
			if (won) {
				title(player, Component.translatable(escapeMode ? "nextbotchase.title.escaped" : "nextbotchase.title.survived")
								.withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD),
						escapeMode ? Component.translatable("nextbotchase.title.escaped_sub", formatTime(runner.survivedTicks))
								: Component.translatable("nextbotchase.title.survived_sub"), 5, 80, 20);
				sound(player, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f);
			} else {
				title(player, Component.translatable("nextbotchase.title.nextbots_win").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD),
						runner != null ? Component.translatable("nextbotchase.title.you_lasted", formatTime(runner.survivedTicks)) : Component.empty(),
						5, 80, 20);
			}
		}

		if (survivorsWin) {
			broadcast(server, Component.translatable(escapeMode ? "nextbotchase.message.escapers_win"
					: "nextbotchase.message.survivors_win", String.join(", ", survivors)).withStyle(ChatFormatting.GREEN));
		} else if (escapeMode) {
			broadcast(server, Component.translatable("nextbotchase.message.nobody_escaped").withStyle(ChatFormatting.DARK_RED));
		} else {
			broadcast(server, Component.translatable("nextbotchase.message.nextbots_win", formatTime(this.runningTicks))
					.withStyle(ChatFormatting.DARK_RED));
		}
		this.syncAll(server);
	}

	private void resetToLobby(MinecraftServer server) {
		for (NextbotEntity bot : this.bots) {
			bot.discard();
		}
		// Everyone who took part (caught or not) and everyone who watched goes back to the one shared spawn.
		NextbotWorldData data = NextbotWorldData.get(server);
		for (Map.Entry<UUID, Runner> e : this.runners.entrySet()) {
			ServerPlayer player = server.getPlayerList().getPlayer(e.getKey());
			if (player == null) {
				if (e.getValue().caught || e.getValue().escaped) {
					data.markForRestore(e.getKey());
				}
				continue;
			}
			if (player.isSpectator()) {
				player.setGameMode(GameType.ADVENTURE);
			}
			Spawns.sendToSpawn(player);
		}
		for (UUID id : this.lateJoiners) {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			if (player == null) {
				data.markForRestore(id); // left while watching: un-spectate them when they come back
				continue;
			}
			if (player.isSpectator()) {
				player.setGameMode(GameType.ADVENTURE);
			}
			Spawns.sendToSpawn(player);
		}
		this.clearState();
		broadcast(server, Component.translatable("nextbotchase.message.back_to_lobby").withStyle(ChatFormatting.GRAY));
		this.syncAll(server);
	}

	private void clearState() {
		if (this.escape != null) {
			this.escape.cleanup();
			this.escape = null;
		}
		this.phase = RoundPhase.LOBBY;
		this.mode = null;
		this.phaseTicks = 0;
		this.runningTicks = 0;
		this.runners.clear();
		this.lateJoiners.clear();
		this.bots.clear();
		this.wantedBots = 0;
	}

	// ---------------------------------------------------------------- nextbot callbacks

	/** Whether a nextbot should chase this player. */
	public static boolean isValidTarget(ServerPlayer player, ServerLevel level) {
		if (!player.isAlive() || player.isSpectator() || player.isCreative() || player.level() != level) {
			return false;
		}
		ChaseGame game = INSTANCE;
		return switch (game.phase) {
			case RUNNING -> {
				Runner runner = game.runners.get(player.getUUID());
				yield runner != null && !runner.caught && !runner.escaped;
			}
			case COUNTDOWN, ENDING -> false;
			case LOBBY -> true; // a nextbot summoned by hand outside of a round still hunts
		};
	}

	public static void onCaught(ServerLevel level, ServerPlayer player, NextbotEntity bot) {
		ChaseGame game = INSTANCE;
		MinecraftServer server = level.getServer();
		sendCaught(level, player, bot);

		Runner runner = game.runners.get(player.getUUID());
		if (game.phase == RoundPhase.RUNNING && runner != null && !runner.caught && !runner.escaped) {
			runner.caught = true;
			runner.survivedTicks = game.runningTicks;
			player.setGameMode(GameType.SPECTATOR);
			title(player, Component.translatable("nextbotchase.title.caught").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD),
					Component.translatable("nextbotchase.title.you_lasted", formatTime(runner.survivedTicks)), 0, 60, 20);
			broadcast(server, Component.translatable("nextbotchase.message.caught", player.getDisplayName(),
					formatTime(runner.survivedTicks)).withStyle(ChatFormatting.RED));
			game.syncAll(server);
			return;
		}

		// Outside of a round (a test nextbot from /nextbot spawn): no health here, so the fling is all that
		// happens, and the test nextbot is done.
		bot.discard();
	}

	/**
	 * Everyone nearby sees the caught player's body get flung away (Garry's Mod style) and hears the bot's caught
	 * sound; the caught player's camera follows their body.
	 */
	private static void sendCaught(ServerLevel level, ServerPlayer caught, NextbotEntity bot) {
		// Thrown the way the nextbot was going (or away from it), and up.
		Vec3 dir = bot.getDeltaMovement().multiply(1, 0, 1);
		if (dir.lengthSqr() < 0.0025) {
			dir = caught.position().subtract(bot.position()).multiply(1, 0, 1);
		}
		dir = dir.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : dir.normalize();
		Vec3 fling = dir.scale(0.5).add(0, 0.45, 0);
		for (ServerPlayer player : level.players()) {
			if (player.distanceToSqr(caught) < 64 * 64 && ServerPlayNetworking.canSend(player, CaughtPayload.TYPE)) {
				ServerPlayNetworking.send(player, new CaughtPayload(bot.getBotId(), caught.getUUID(), caught.position(),
						caught.yBodyRot, fling, player == caught));
			}
		}
	}

	public void onJoin(MinecraftServer server, ServerPlayer player) {
		if (!ModeRules.isEnabled(server)) {
			return;
		}
		boolean inRound = this.phase != RoundPhase.LOBBY;
		// Spectating because of an earlier round (caught, or joined late) when they left?
		boolean restore = NextbotWorldData.get(server).takeRestore(player.getUUID());
		Runner runner = this.runners.get(player.getUUID());
		if (!inRound) {
			if (restore) {
				if (player.isSpectator()) {
					player.setGameMode(GameType.ADVENTURE);
				}
				Spawns.sendToSpawn(player);
			}
		} else if (runner != null) {
			// Back in a round they left: leaving counts as caught, so they watch until it's over.
			if ((runner.caught || runner.escaped) && !player.isSpectator() && !player.isCreative()) {
				player.setGameMode(GameType.SPECTATOR);
			}
		} else if (!player.isCreative()) {
			if (!player.isSpectator() || restore) {
				this.lateJoiners.add(player.getUUID());
				player.setGameMode(GameType.SPECTATOR);
			}
			player.sendSystemMessage(Component.translatable("nextbotchase.message.round_in_progress").withStyle(ChatFormatting.YELLOW));
		}
		this.sync(server, player);
	}

	/** Leaving during a round counts as being caught (otherwise you could hide by logging out). */
	private void onLeave(MinecraftServer server, UUID id, Component name) {
		if (!ModeRules.isEnabled(server) || (this.phase != RoundPhase.COUNTDOWN && this.phase != RoundPhase.RUNNING)) {
			return;
		}
		Runner runner = this.runners.get(id);
		if (runner == null || runner.caught || runner.escaped) {
			return;
		}
		runner.caught = true;
		runner.survivedTicks = this.runningTicks;
		broadcast(server, Component.translatable("nextbotchase.message.left_round", name).withStyle(ChatFormatting.GRAY));
		this.syncAll(server);
	}

	// ---------------------------------------------------------------- state sync / helpers

	public void syncAll(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			this.sync(server, player);
		}
	}

	private void sync(MinecraftServer server, ServerPlayer player) {
		if (!ServerPlayNetworking.canSend(player, StatePayload.TYPE)) {
			return;
		}
		Runner runner = this.runners.get(player.getUUID());
		int alive = 0;
		for (Runner r : this.runners.values()) {
			if (!r.caught && !r.escaped) {
				alive++;
			}
		}
		EscapeObjective escape = this.phase == RoundPhase.ENDING ? null : this.escape;
		ServerPlayNetworking.send(player, new StatePayload(
				ModeRules.isEnabled(server),
				this.phase.ordinal(),
				this.mode == null ? "" : this.mode.id(),
				Math.max(0, this.phaseTicks),
				alive,
				this.runners.size(),
				this.bots.size(),
				runner != null && runner.caught,
				runner != null && runner.escaped,
				escape == null ? 0 : escape.found(),
				escape == null ? 0 : escape.total(),
				Optional.ofNullable(escape == null ? null : escape.exit()),
				Optional.ofNullable(escape == null || escape.exit() != null ? null : escape.nearestKey(player))));
	}

	private List<ServerPlayer> participants(MinecraftServer server) {
		List<ServerPlayer> list = new ArrayList<>();
		for (UUID id : this.runners.keySet()) {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			if (player != null) {
				list.add(player);
			}
		}
		return list;
	}

	private List<ServerPlayer> aliveRunners(MinecraftServer server) {
		List<ServerPlayer> list = new ArrayList<>();
		for (Map.Entry<UUID, Runner> e : this.runners.entrySet()) {
			if (e.getValue().caught || e.getValue().escaped) {
				continue;
			}
			ServerPlayer player = server.getPlayerList().getPlayer(e.getKey());
			if (player != null && player.isAlive() && !player.isSpectator()) {
				list.add(player);
			}
		}
		return list;
	}

	public static String formatTime(int ticks) {
		int seconds = ticks / 20;
		return String.format("%d:%02d", seconds / 60, seconds % 60);
	}

	private static void title(ServerPlayer player, Component title, Component subtitle, int fadeIn, int stay, int fadeOut) {
		player.connection.send(new ClientboundSetTitlesAnimationPacket(fadeIn, stay, fadeOut));
		player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
		player.connection.send(new ClientboundSetTitleTextPacket(title));
	}

	static void sound(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.MASTER, volume, pitch);
	}

	static void broadcast(MinecraftServer server, Component message) {
		server.getPlayerList().broadcastSystemMessage(message, false);
	}
}
