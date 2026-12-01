package net.nextbotchase.network;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;

public final class ModNetworking {
	private ModNetworking() {
	}

	public static void register() {
		PayloadTypeRegistry.playS2C().register(StatePayload.TYPE, StatePayload.CODEC);
		PayloadTypeRegistry.playS2C().register(BotListPayload.TYPE, BotListPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(BotAssetPayload.TYPE, BotAssetPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(CaughtPayload.TYPE, CaughtPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(SettingsPayload.TYPE, SettingsPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(SettingsPayload.TYPE, SettingsPayload.CODEC);
	}
}
