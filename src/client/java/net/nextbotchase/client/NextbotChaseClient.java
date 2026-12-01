package net.nextbotchase.client;

import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import net.nextbotchase.NextbotChase;
import net.nextbotchase.client.bots.ClientBots;
import net.nextbotchase.client.config.NextbotSettingsScreen;
import net.nextbotchase.client.hud.NextbotHud;
import net.nextbotchase.client.hud.ProximityEffect;
import net.nextbotchase.client.movement.SourceMovement;
import net.nextbotchase.client.movement.StepSmoothing;
import net.nextbotchase.mixin.client.LivingEntityAccessor;
import net.nextbotchase.client.ragdoll.DeathCam;
import net.nextbotchase.client.ragdoll.RagdollRenderer;
import net.nextbotchase.client.ragdoll.Ragdolls;
import net.nextbotchase.client.render.NextbotRenderer;
import net.nextbotchase.client.sound.BotSounds;
import net.nextbotchase.network.BotAssetPayload;
import net.nextbotchase.network.BotListPayload;
import net.nextbotchase.network.CaughtPayload;
import net.nextbotchase.network.SettingsPayload;
import net.nextbotchase.network.StatePayload;
import net.nextbotchase.entity.RagdollEntity;
import net.nextbotchase.game.RoundPhase;
import net.nextbotchase.registry.ModEntities;

public class NextbotChaseClient implements ClientModInitializer {
	public static final KeyMapping.Category KEY_CATEGORY =
			KeyMapping.Category.register(Identifier.fromNamespaceAndPath(NextbotChase.MOD_ID, "main"));
	public static final KeyMapping OPEN_SETTINGS = new KeyMapping("key.nextbotchase.settings",
			InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_N, KEY_CATEGORY);

	@Override
	public void onInitializeClient() {
		EntityRendererRegistry.register(ModEntities.NEXTBOT, NextbotRenderer::new);
		EntityRendererRegistry.register(ModEntities.RAGDOLL, RagdollRenderer::new);

		ClientPlayNetworking.registerGlobalReceiver(StatePayload.TYPE, (payload, context) -> ClientState.update(payload));
		ClientPlayNetworking.registerGlobalReceiver(BotListPayload.TYPE, (payload, context) -> ClientBots.onList(payload));
		ClientPlayNetworking.registerGlobalReceiver(BotAssetPayload.TYPE, (payload, context) -> ClientBots.onAsset(payload));
		ClientPlayNetworking.registerGlobalReceiver(SettingsPayload.TYPE, (payload, context) -> ClientState.updateSettings(payload));
		ClientPlayNetworking.registerGlobalReceiver(CaughtPayload.TYPE, (payload, context) -> {
			// Garry's Mod style: the body gets flung away, and the caught player's camera follows it.
			BotSounds.playCaught(payload.botId(), payload.pos().x, payload.pos().y, payload.pos().z, payload.you());
			RagdollEntity body = Ragdolls.spawn(payload);
			if (payload.you() && body != null) {
				// In a round, the camera stays on the body until the round ends.
				DeathCam.start(body, payload.fling(), ClientState.phase != RoundPhase.LOBBY);
			}
		});
		// DISCONNECT can fire on the network thread; textures may only be freed on the render thread.
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
			BotSounds.stopAll();
			ClientState.reset();
			ClientBots.clear();
			Ragdolls.clear();
			DeathCam.reset();
			StepSmoothing.reset();
		}));


		KeyBindingHelper.registerKeyBinding(OPEN_SETTINGS);
		ClientTickEvents.START_CLIENT_TICK.register(client -> {
			// Bunny hopping: no jump delay, you hop again the instant you land.
			if (client.player != null && SourceMovement.applies(client.player)) {
				((LivingEntityAccessor) client.player).nextbotchase$setNoJumpDelay(0);
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			// Each nextbot carries its own looping chase sound (if it has one).
			BotSounds.tick(client);
			ProximityEffect.tick(client);
			while (OPEN_SETTINGS.consumeClick()) {
				// Only in Nextbot worlds; the mod stays out of the way everywhere else (Mod Menu has the settings too).
				if (client.screen == null && ClientState.modeEnabled) {
					client.setScreen(new NextbotSettingsScreen(null));
				}
			}
		});

		NextbotHud.register();
	}
}
