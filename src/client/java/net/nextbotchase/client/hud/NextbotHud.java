package net.nextbotchase.client.hud;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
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
				int line = y + 36;
				if (ClientState.keysTotal > 0) {
					line = drawEscape(graphics, font, mc, centerX, line);
				}
				if (ClientState.escaped) {
					graphics.drawCenteredString(font, Component.translatable("nextbotchase.hud.escaped")
							.withStyle(ChatFormatting.GREEN), centerX, line, 0xFFFFFFFF);
				} else if (ClientState.caught) {
					graphics.drawCenteredString(font, Component.translatable("nextbotchase.hud.spectating")
							.withStyle(ChatFormatting.RED), centerX, line, 0xFFFFFFFF);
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
		MutableComponent line = Component.literal(String.format("%.1f", speed)).withStyle(color)
				.append(Component.literal(" b/s").withStyle(ChatFormatting.DARK_GRAY));
		graphics.drawCenteredString(mc.font, line, graphics.guiWidth() / 2, graphics.guiHeight() - 34, 0xFFFFFFFF);
	}

	private static final String[] ARROWS = {"\u2191", "\u2197", "\u2192", "\u2198", "\u2193", "\u2199", "\u2190", "\u2196"};

	/** Escape: keys found and which way the nearest one is; then which way and how far the exit is. */
	private static int drawEscape(GuiGraphics graphics, Font font, Minecraft mc, int centerX, int y) {
		boolean running = mc.player != null && !ClientState.escaped && !ClientState.caught;
		if (ClientState.exit == null) {
			MutableComponent line = Component.translatable("nextbotchase.hud.keys", ClientState.keysFound, ClientState.keysTotal)
					.withStyle(ChatFormatting.GOLD);
			if (running && ClientState.nearestKey != null) {
				line.append(Component.literal("   ")).append(pointer(mc, ClientState.nearestKey, ChatFormatting.YELLOW));
			}
			graphics.drawCenteredString(font, line, centerX, y, 0xFFFFFFFF);
			return y + 12;
		}
		if (!running) {
			return y;
		}
		graphics.drawCenteredString(font, Component.translatable("nextbotchase.hud.exit_label").withStyle(ChatFormatting.GREEN,
				ChatFormatting.BOLD).append(Component.literal(" ")).append(pointer(mc, ClientState.exit, ChatFormatting.GREEN)),
				centerX, y, 0xFFFFFFFF);
		return y + 12;
	}

	/** An arrow towards the target (relative to where we look), how far it is, and whether it's above or below us. */
	private static MutableComponent pointer(Minecraft mc, Vec3 target, ChatFormatting color) {
		double dx = target.x - mc.player.getX();
		double dz = target.z - mc.player.getZ();
		double dy = target.y - mc.player.getY();
		int distance = (int) Math.round(Math.sqrt(dx * dx + dz * dz));
		double toTarget = Math.toDegrees(Math.atan2(-dx, dz));
		double relative = ((toTarget - mc.player.getYRot()) % 360 + 360) % 360;
		String arrow = ARROWS[(int) Math.round(relative / 45.0) % 8];
		MutableComponent text = Component.literal(arrow + " ").withStyle(color, ChatFormatting.BOLD)
				.append(Component.translatable("nextbotchase.hud.distance", distance).withStyle(color));
		if (dy > 2.5) {
			text.append(Component.translatable("nextbotchase.hud.above", (int) Math.round(dy)).withStyle(ChatFormatting.AQUA));
		} else if (dy < -2.5) {
			text.append(Component.translatable("nextbotchase.hud.below", (int) Math.round(-dy)).withStyle(ChatFormatting.AQUA));
		}
		return text;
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
