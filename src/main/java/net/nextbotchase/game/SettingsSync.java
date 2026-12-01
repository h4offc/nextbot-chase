package net.nextbotchase.game;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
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
	/** What each player was last told about editing the settings, to notice when that changes (op / deop). */
	private static final Map<UUID, Boolean> SENT_CAN_EDIT = new HashMap<>();

	private SettingsSync() {
	}

	public static void register() {
		// Being made an operator (or losing it) while online: tell the player right away, not on the next join.
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 != 0) {
				return;
			}
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				Boolean sent = SENT_CAN_EDIT.get(player.getUUID());
				if (sent != null && sent != canEdit(player)) {
					sendTo(player);
				}
			}
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
				server.execute(() -> SENT_CAN_EDIT.remove(handler.player.getUUID())));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> SENT_CAN_EDIT.clear());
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
			boolean canEdit = canEdit(player);
			SENT_CAN_EDIT.put(player.getUUID(), canEdit);
			ServerPlayNetworking.send(player, new SettingsPayload(NextbotConfig.get().values(), canEdit));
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
