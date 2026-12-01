package net.nextbotchase.game;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.nextbotchase.NextbotChase;
import net.nextbotchase.config.NextbotConfig;
import net.nextbotchase.network.SettingsPayload;

/**
 * Everyone on a server plays with the server's settings. Players get them on join and whenever they change;
 * only operators (or the owner of a singleplayer/LAN world) may change them from the in-game menu.
 */
public final class SettingsSync {
	private SettingsSync() {
	}

	public static void register() {
		ServerPlayNetworking.registerGlobalReceiver(SettingsPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			MinecraftServer server = player.level().getServer();
			if (!ModeRules.isEnabled(server) || !canEdit(player)) {
				NextbotChase.LOGGER.warn("{} tried to change Nextbot settings without permission", player.getGameProfile().name());
				sendTo(player);
				return;
			}
			NextbotConfig config = NextbotConfig.get();
			config.apply(payload.values());
			config.save();
			NextbotChase.LOGGER.info("{} changed the Nextbot settings", player.getGameProfile().name());
			sendToAll(server);
		});
	}

	public static boolean canEdit(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		return player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)
				|| (server.isSingleplayer() && server.isSingleplayerOwner(player.nameAndId()));
	}

	public static void sendTo(ServerPlayer player) {
		if (ServerPlayNetworking.canSend(player, SettingsPayload.TYPE)) {
			ServerPlayNetworking.send(player, new SettingsPayload(NextbotConfig.get().values(), canEdit(player)));
		}
	}

	/** Sends the settings to everyone and applies what the server itself enforces (like the step-up). */
	public static void sendToAll(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			ModeRules.applyTo(player);
			sendTo(player);
		}
	}
}
