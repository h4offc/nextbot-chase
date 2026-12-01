package net.nextbotchase.command;

import java.util.Arrays;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.nextbotchase.bots.BotRegistry;
import net.nextbotchase.entity.NextbotEntity;
import net.nextbotchase.game.ChaseGame;
import net.nextbotchase.game.ChaseMode;
import net.nextbotchase.game.ModeRules;
import net.nextbotchase.game.SettingsSync;
import net.nextbotchase.game.SpawnFinder;
import net.nextbotchase.game.Spawns;
import net.nextbotchase.config.NextbotConfig;
import net.nextbotchase.registry.ModEntities;

/**
 * Only available in Nextbot worlds:
 * /nextbot start [mode] [seconds] [maxBots] - start a round (defaults come from the settings)
 * /nextbot stop                            - stop the current round
 * /nextbot reload                          - reload settings and nextbots from the config folder
 * /nextbot spawn [nextbot]                 - put a test nextbot near you
 * /nextbot map megastructure|overworld     - move the world spawn (and everyone) to that dimension
 */
public final class NextbotCommand {
	private NextbotCommand() {
	}

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> build(dispatcher));
	}

	/** Operators, or the owner of a singleplayer world even without cheats - and only in Nextbot worlds. */
	private static boolean canUse(CommandSourceStack source) {
		MinecraftServer server = source.getServer();
		if (!ModeRules.isEnabled(server)) {
			return false;
		}
		if (source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) {
			return true;
		}
		ServerPlayer player = source.getPlayer();
		return player != null && server.isSingleplayer() && server.isSingleplayerOwner(player.nameAndId());
	}

	private static void build(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("nextbot")
				.requires(NextbotCommand::canUse)
				.then(Commands.literal("start")
						.executes(ctx -> start(ctx, NextbotConfig.get().values().clamped().mode(), -1, -1))
						.then(Commands.argument("mode", StringArgumentType.word())
								.suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
										Arrays.stream(ChaseMode.values()).map(ChaseMode::id), builder))
								.executes(ctx -> start(ctx, mode(ctx), -1, -1))
								.then(Commands.argument("seconds", IntegerArgumentType.integer(20, 3600))
										.executes(ctx -> start(ctx, mode(ctx), IntegerArgumentType.getInteger(ctx, "seconds"), -1))
										.then(Commands.argument("maxBots", IntegerArgumentType.integer(1, 30))
												.executes(ctx -> start(ctx, mode(ctx), IntegerArgumentType.getInteger(ctx, "seconds"),
														IntegerArgumentType.getInteger(ctx, "maxBots")))))))
				.then(Commands.literal("stop").executes(ctx -> {
					ChaseGame.get().forceStop(ctx.getSource().getServer(),
							Component.translatable("nextbotchase.message.round_stopped").withStyle(ChatFormatting.YELLOW));
					return 1;
				}))
				.then(Commands.literal("map")
						.then(Commands.literal("megastructure").executes(ctx -> map(ctx, true)))
						.then(Commands.literal("overworld").executes(ctx -> map(ctx, false))))
				.then(Commands.literal("reload").executes(ctx -> {
					NextbotConfig.reload();
					BotRegistry.reload();
					SettingsSync.sendToAll(ctx.getSource().getServer());
					BotRegistry.syncAll(ctx.getSource().getServer());
					ctx.getSource().sendSuccess(() -> Component.translatable("nextbotchase.message.reloaded",
							BotRegistry.allIds().size()), true);
					return 1;
				}))
				.then(Commands.literal("spawn")
						.executes(ctx -> spawnTestBot(ctx, null))
						.then(Commands.argument("nextbot", StringArgumentType.word())
								.suggests((ctx, builder) -> SharedSuggestionProvider.suggest(BotRegistry.allIds(), builder))
								.executes(ctx -> spawnTestBot(ctx, StringArgumentType.getString(ctx, "nextbot"))))));
	}

	/** Moves the world spawn, and everyone, into the Megastructure or back to the Overworld. */
	private static int map(CommandContext<CommandSourceStack> ctx, boolean megastructure) {
		Component error = Spawns.switchMap(ctx.getSource().getServer(), megastructure);
		if (error != null) {
			ctx.getSource().sendFailure(error);
			return 0;
		}
		ctx.getSource().sendSuccess(() -> Component.translatable(megastructure
				? "nextbotchase.message.map_megastructure" : "nextbotchase.message.map_overworld"), true);
		return 1;
	}

	private static ChaseMode mode(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
		String id = StringArgumentType.getString(ctx, "mode");
		ChaseMode mode = ChaseMode.byId(id);
		if (mode == null) {
			throw new SimpleCommandExceptionType(Component.translatable("nextbotchase.error.unknown_mode", id)).create();
		}
		return mode;
	}

	private static int start(CommandContext<CommandSourceStack> ctx, ChaseMode mode, int seconds, int maxBots) {
		ChaseGame.Settings c = ChaseGame.Settings.fromConfig();
		int max = maxBots > 0 ? maxBots : c.maxBots();
		ChaseGame.Settings settings = new ChaseGame.Settings(seconds > 0 ? seconds : c.durationSeconds(),
				c.headStartSeconds(), Math.min(c.startBots(), max), max, c.botIntervalSeconds(), c.escapeKeys());
		Component error = ChaseGame.get().start(ctx.getSource().getServer(), mode, settings);
		if (error != null) {
			ctx.getSource().sendFailure(error);
			return 0;
		}
		return 1;
	}

	private static int spawnTestBot(CommandContext<CommandSourceStack> ctx, String botId) throws CommandSyntaxException {
		ServerPlayer player = ctx.getSource().getPlayerOrException();
		if (botId != null && BotRegistry.get(botId) == null) {
			throw new SimpleCommandExceptionType(Component.translatable("nextbotchase.error.unknown_bot", botId)).create();
		}
		BlockPos spot = SpawnFinder.findSpotNear(player.level(), player, 12, 20, player.getRandom());
		if (spot == null) {
			ctx.getSource().sendFailure(Component.translatable("nextbotchase.error.no_spawn_spot"));
			return 0;
		}
		NextbotEntity bot = ModEntities.NEXTBOT.create(player.level(), EntitySpawnReason.COMMAND);
		if (bot == null) {
			return 0;
		}
		bot.setBot(botId != null ? botId : BotRegistry.randomEnabled(player.getRandom()));
		bot.snapTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 0f, 0f);
		player.level().addFreshEntity(bot);
		ctx.getSource().sendSuccess(() -> Component.translatable("nextbotchase.message.test_bot"), false);
		return 1;
	}
}
