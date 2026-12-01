package net.nextbotchase.game;

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.Set;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelData;
import net.nextbotchase.NextbotChase;
import net.nextbotchase.bots.BotRegistry;
import net.nextbotchase.config.NextbotConfig;
import net.nextbotchase.entity.NextbotEntity;

/**
 * The Nextbot game mode. A world is a Nextbot world only if it was created as one (the "Nextbot"
 * game mode on the Create World screen, or nextbot-mode=true in server.properties for a new server world).
 * It can't be switched on or off afterwards, and none of the mod's gameplay runs in other worlds.
 * <p>
 * Rules: no health, no hunger, no fall damage, no mobs except nextbots, nothing to do but move.
 */
public final class ModeRules {
	/** Server-side flag for the running server (one server per JVM at a time). */
	private static volatile boolean serverEnabled;
	/** Client-side copy, filled in from the server's state packet. */
	public static volatile boolean clientEnabled;
	/** Set by the Create World screen when the "Nextbot" game mode was picked for a new world. */
	public static volatile boolean pendingEnableForNewWorld;

	/** server.properties key for dedicated servers; only used when the server creates a new world. */
	public static final String SERVER_PROPERTY = "nextbot-mode";

	private static final Identifier STEP_UP_ID = Identifier.fromNamespaceAndPath(NextbotChase.MOD_ID, "step_up");
	/** Players step up full blocks without jumping (vanilla is 0.6). */
	private static final AttributeModifier STEP_UP =
			new AttributeModifier(STEP_UP_ID, 0.45, AttributeModifier.Operation.ADD_VALUE);

	private static final List<Entity> TO_REMOVE = new ArrayList<>();

	private ModeRules() {
	}

	public static boolean isEnabled(MinecraftServer server) {
		return serverEnabled;
	}

	/** True on the server thread when this server runs a Nextbot world. Used by mixins. */
	public static boolean isServerEnabled() {
		return serverEnabled;
	}

	public static boolean isEnabled(Level level) {
		return level.isClientSide() ? clientEnabled : serverEnabled;
	}

	public static void register() {
		// Decide as soon as the overworld exists, before spawn chunks generate (so no mobs spawn there).
		ServerWorldEvents.LOAD.register((server, level) -> {
			if (level.dimension() != Level.OVERWORLD) {
				return;
			}
			NextbotWorldData data = NextbotWorldData.get(level);
			boolean brandNew = level.getGameTime() == 0 && !data.isDecided();
			if (brandNew) {
				boolean nextbot = server.isDedicatedServer()
						? Boolean.parseBoolean(readServerProperty(server, SERVER_PROPERTY, "false"))
						: pendingEnableForNewWorld;
				data.decide(nextbot);
				if (nextbot) {
					NextbotChase.LOGGER.info("New world created in Nextbot game mode");
				}
			}
			pendingEnableForNewWorld = false;
			serverEnabled = data.isEnabled();
			if (serverEnabled) {
				freezeTime(server, level, brandNew);
			}
		});
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			if (serverEnabled) {
				BotRegistry.reload();
			}
			if (serverEnabled && Spawns.inMegastructure(server)) {
				Spawns.keepLoaded(server);
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			serverEnabled = false;
			TO_REMOVE.clear();
		});

		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			applyTo(handler.player);
			if (serverEnabled) {
				SettingsSync.sendTo(handler.player);
				BotRegistry.syncTo(handler.player);
			}
			ChaseGame.get().onJoin(server, handler.player);
		});
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> applyTo(newPlayer));

		// No health: players never take damage. Only "/kill" gets through (the void just lifts you back up).
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (entity instanceof ServerPlayer && serverEnabled) {
				return source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && !source.is(DamageTypes.FELL_OUT_OF_WORLD);
			}
			return true;
		});

		// No mobs at all except nextbots. (Natural spawning is also switched off by a mixin.)
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (serverEnabled && entity instanceof Mob && !(entity instanceof NextbotEntity)) {
				TO_REMOVE.add(entity);
			}
		});

		ServerTickEvents.END_SERVER_TICK.register(ModeRules::tick);

		// Nothing to do except move: no breaking, placing, using or attacking.
		AttackBlockCallback.EVENT.register((player, level, hand, pos, dir) -> block(player, level));
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> block(player, level));
		UseItemCallback.EVENT.register((player, level, hand) -> block(player, level));
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> block(player, level));
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> block(player, level));
	}

	/** Time and weather never change in a Nextbot world. New worlds start at noon with clear skies. */
	private static void freezeTime(MinecraftServer server, ServerLevel overworld, boolean brandNew) {
		overworld.getGameRules().set(GameRules.ADVANCE_TIME, false, server);
		overworld.getGameRules().set(GameRules.ADVANCE_WEATHER, false, server);
		if (brandNew) {
			overworld.setDayTime(6000);
			overworld.setWeatherParameters(0, 0, false, false);
		}
	}

	private static String readServerProperty(MinecraftServer server, String key, String fallback) {
		Path file = server.getServerDirectory().resolve("server.properties");
		if (!Files.isRegularFile(file)) {
			return fallback;
		}
		Properties properties = new Properties();
		try (Reader reader = Files.newBufferedReader(file)) {
			properties.load(reader);
		} catch (Exception e) {
			NextbotChase.LOGGER.warn("Could not read {}", file, e);
			return fallback;
		}
		return properties.getProperty(key, fallback).trim();
	}


	private static InteractionResult block(Player player, Level level) {
		if (isEnabled(level) && !player.isCreative() && !player.isSpectator()) {
			return InteractionResult.FAIL;
		}
		return InteractionResult.PASS;
	}

	private static void tick(MinecraftServer server) {
		if (!TO_REMOVE.isEmpty()) {
			for (Entity entity : TO_REMOVE) {
				entity.discard();
			}
			TO_REMOVE.clear();
		}
		if (!serverEnabled) {
			return;
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			// No hunger: always full, so sprinting always works.
			if (player.getFoodData().getFoodLevel() < 20) {
				player.getFoodData().setFoodLevel(20);
			}
			player.getFoodData().setSaturation(5.0f);
			player.setAirSupply(player.getMaxAirSupply());
			player.clearFire();

			if (player.getY() < player.level().getMinY() - 24 && !player.isSpectator()) {
				rescueFromVoid(server, player);
			}
		}
	}

	/** Survival players become Adventure players (can't break or place). Creative/Spectator are left alone. */
	public static void applyTo(ServerPlayer player) {
		if (!serverEnabled) {
			return;
		}
		if (player.gameMode() == GameType.SURVIVAL) {
			player.setGameMode(GameType.ADVENTURE);
		}
		AttributeInstance stepHeight = player.getAttribute(Attributes.STEP_HEIGHT);
		if (stepHeight != null) {
			// Minecraft movement means plain Minecraft: no stepping up full blocks.
			if (NextbotConfig.get().values().movement() == MovementMode.OFF) {
				stepHeight.removeModifier(STEP_UP_ID);
			} else {
				stepHeight.addOrUpdateTransientModifier(STEP_UP);
			}
		}
	}

	private static void rescueFromVoid(MinecraftServer server, ServerPlayer player) {
		ServerLevel level = player.level();
		int x = player.getBlockX();
		int z = player.getBlockZ();
		int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		if (top > level.getMinY()) {
			player.teleportTo(level, x + 0.5, top, z + 0.5, Set.<Relative>of(), player.getYRot(), player.getXRot(), true);
		} else {
			LevelData.RespawnData spawn = server.getRespawnData();
			BlockPos pos = spawn.globalPos().pos();
			ServerLevel spawnLevel = server.getLevel(spawn.globalPos().dimension());
			if (spawnLevel == null) {
				spawnLevel = server.overworld();
			}
			player.teleportTo(spawnLevel, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, Set.<Relative>of(), spawn.yaw(), spawn.pitch(), true);
		}
		player.fallDistance = 0;
		player.displayClientMessage(Component.translatable("nextbotchase.message.void_rescue"), true);
	}
}
