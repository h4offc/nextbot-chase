package net.nextbotchase.client.hud;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.nextbotchase.NextbotChase;
import net.nextbotchase.client.ClientState;
import net.nextbotchase.client.NextbotChaseClient;
import net.nextbotchase.client.movement.SourceMovement;
import net.nextbotchase.game.ChaseGame;
import net.nextbotchase.game.RoundPhase;

/** Hides health/hunger/armor/xp in Nextbot worlds and shows the round timer at the top of the screen. */
public final class NextbotHud {
	private static final Identifier ROUND_INFO = Identifier.fromNamespaceAndPath(NextbotChase.MOD_ID, "round_info");
	private static final Identifier SPEEDOMETER = Identifier.fromNamespaceAndPath(NextbotChase.MOD_ID, "speedometer");
	private static final Identifier PROXIMITY = Identifier.fromNamespaceAndPath(NextbotChase.MOD_ID, "proximity");
	private static final Identifier JUMPSCARE = Identifier.fromNamespaceAndPath(NextbotChase.MOD_ID, "jumpscare");

	private NextbotHud() {
	}

	public static void register() {
		hideInNextbotMode(VanillaHudElements.HEALTH_BAR);
		hideInNextbotMode(VanillaHudElements.FOOD_BAR);
		hideInNextbotMode(VanillaHudElements.ARMOR_BAR);
		hideInNextbotMode(VanillaHudElements.AIR_BAR);
		hideInNextbotMode(VanillaHudElements.MOUNT_HEALTH);
		hideInNextbotMode(VanillaHudElements.EXPERIENCE_LEVEL);
		hideInNextbotMode(VanillaHudElements.INFO_BAR);

		HudElementRegistry.attachElementAfter(VanillaHudElements.BOSS_BAR, ROUND_INFO, NextbotHud::render);
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, SPEEDOMETER, NextbotHud::renderSpeed);
		HudElementRegistry.attachElementBefore(VanillaHudElements.MISC_OVERLAYS, PROXIMITY, ProximityEffect::render);
		HudElementRegistry.addLast(JUMPSCARE, Jumpscare::render);
	}

	private static void hideInNextbotMode(Identifier element) {
		HudElementRegistry.replaceElement(element, original -> (graphics, delta) -> {
			if (!ClientState.modeEnabled) {
				original.render(graphics, delta);
			}
		});
	}

	private static void render(GuiGraphics graphics, DeltaTracker delta) {
		if (!ClientState.modeEnabled) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.options.hideGui) {
			return;
		}
		Font font = mc.font;
		int centerX = graphics.guiWidth() / 2;
		int y = 22; // below the boss bar area

		switch (ClientState.phase) {
			case LOBBY -> {
				graphics.drawCenteredString(font,
						Component.translatable("nextbotchase.hud.lobby").withStyle(ChatFormatting.GRAY), centerX, 6, 0xFFFFFFFF);
				graphics.drawCenteredString(font, Component.translatable("nextbotchase.hud.settings_hint",
						NextbotChaseClient.OPEN_SETTINGS.getTranslatedKeyMessage()).withStyle(ChatFormatting.DARK_GRAY), centerX, 17, 0xFFFFFFFF);
			}
			case COUNTDOWN -> {
				drawHeader(graphics, font, centerX, y);
				graphics.drawCenteredString(font, Component.translatable("nextbotchase.hud.head_start",
						seconds(ClientState.ticksLeft)).withStyle(ChatFormatting.YELLOW), centerX, y + 12, 0xFFFFFFFF);
			}
			case RUNNING -> {
				drawHeader(graphics, font, centerX, y);
				ChatFormatting timeColor = ClientState.ticksLeft < 20 * 20 ? ChatFormatting.GREEN : ChatFormatting.WHITE;
				graphics.drawCenteredString(font, Component.literal(ChaseGame.formatTime(ClientState.ticksLeft + 19))
						.withStyle(timeColor, ChatFormatting.BOLD), centerX, y + 12, 0xFFFFFFFF);
				graphics.drawCenteredString(font, Component.translatable("nextbotchase.hud.alive",
						ClientState.alive, ClientState.total, ClientState.bots).withStyle(ChatFormatting.GRAY), centerX, y + 24, 0xFFFFFFFF);
				if (ClientState.caught) {
					graphics.drawCenteredString(font, Component.translatable("nextbotchase.hud.spectating")
							.withStyle(ChatFormatting.RED), centerX, y + 36, 0xFFFFFFFF);
				}
			}
			case ENDING -> graphics.drawCenteredString(font, Component.translatable("nextbotchase.hud.round_over")
					.withStyle(ChatFormatting.GRAY), centerX, y, 0xFFFFFFFF);
		}
	}

	/** Current speed above the hotbar, handy for bunny hopping. */
	private static void renderSpeed(GuiGraphics graphics, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (!ClientState.modeEnabled || mc.player == null || mc.options.hideGui || mc.player.isSpectator()) {
			return;
		}
		double speed = SourceMovement.horizontalSpeed(mc.player);
		ChatFormatting color = speed > 7.5 ? ChatFormatting.AQUA : speed > 5.0 ? ChatFormatting.WHITE : ChatFormatting.GRAY;
		graphics.drawCenteredString(mc.font, Component.literal(String.format("%.1f", speed)).withStyle(color)
						.append(Component.literal(" b/s").withStyle(ChatFormatting.DARK_GRAY)),
				graphics.guiWidth() / 2, graphics.guiHeight() - 34, 0xFFFFFFFF);
	}

	private static void drawHeader(GuiGraphics graphics, Font font, int centerX, int y) {
		Component modeName = ClientState.mode != null
				? Component.translatable(ClientState.mode.translationKey())
				: Component.literal("?");
		graphics.drawCenteredString(font, modeName.copy().withStyle(ChatFormatting.RED, ChatFormatting.BOLD), centerX, y, 0xFFFFFFFF);
	}

	private static int seconds(int ticks) {
		return (ticks + 19) / 20;
	}
}
