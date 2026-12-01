package net.nextbotchase.client.config;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.nextbotchase.bots.BotRegistry;
import net.nextbotchase.client.ClientState;
import net.nextbotchase.config.NextbotConfig;
import net.nextbotchase.game.ChaseMode;
import net.nextbotchase.game.MovementMode;
import net.nextbotchase.game.SettingsSync;
import net.nextbotchase.network.SettingsPayload;

/**
 * Settings menu.
 * <ul>
 *   <li>In a Nextbot world: shows the <b>server's</b> settings, which everyone there plays with. Operators (or the
 *   owner of a singleplayer/LAN world) can change them for everyone; other players see them read-only.</li>
 *   <li>Outside a world: edits this computer's settings, used by your singleplayer worlds and LAN games.</li>
 * </ul>
 */
public class NextbotSettingsScreen extends Screen {
	@Nullable
	private final Screen parent;
	private final boolean inWorld;
	private final boolean editable;
	// Working copy of the settings
	private double botSpeed;
	private int roundSeconds;
	private int headStartSeconds;
	private int startBots;
	private int maxBots;
	private int botIntervalSeconds;
	private boolean proximityEffects;
	private MovementMode movement;
	private ChaseMode mode;
	private int escapeKeys;
	private boolean changed;

	public NextbotSettingsScreen(@Nullable Screen parent) {
		super(Component.translatable("nextbotchase.settings.title"));
		this.parent = parent;
		Minecraft mc = Minecraft.getInstance();
		this.inWorld = mc.getConnection() != null && ClientState.modeEnabled;
		this.editable = !this.inWorld || ClientState.canEditSettings;
		NextbotConfig.Values v = this.inWorld ? ClientState.settings : NextbotConfig.get().values();
		this.botSpeed = v.botSpeed();
		this.roundSeconds = v.roundSeconds();
		this.headStartSeconds = v.headStartSeconds();
		this.startBots = v.startBots();
		this.maxBots = v.maxBots();
		this.botIntervalSeconds = v.botIntervalSeconds();
		this.proximityEffects = v.proximityEffects();
		this.movement = v.movement();
		this.mode = v.mode();
		this.escapeKeys = v.escapeKeys();
	}

	private NextbotConfig.Values values() {
		return new NextbotConfig.Values(botSpeed, roundSeconds, headStartSeconds, startBots, maxBots, botIntervalSeconds,
				proximityEffects, movement, mode, escapeKeys).clamped();
	}

	@Override
	protected void init() {
		int w = 200;
		int gap = 4;
		int left = this.width / 2 - w - gap / 2;
		int right = this.width / 2 + gap / 2;
		int y = 40;
		List<AbstractWidget> settingWidgets = new ArrayList<>();

		settingWidgets.add(new RangeSlider(left, y, w, 20, 3.0, 14.0, 0.1, botSpeed,
				v -> Component.translatable("nextbotchase.settings.bot_speed", speedValue(v)), v -> set(() -> botSpeed = v)));
		settingWidgets.add(new RangeSlider(right, y, w, 20, 30, 600, 10, roundSeconds,
				v -> Component.translatable("nextbotchase.settings.round_length", formatTime((int) v)), v -> set(() -> roundSeconds = (int) v)));
		y += 24;
		settingWidgets.add(new RangeSlider(left, y, w, 20, 0, 30, 1, headStartSeconds,
				v -> Component.translatable("nextbotchase.settings.head_start", (int) v), v -> set(() -> headStartSeconds = (int) v)));
		settingWidgets.add(new RangeSlider(right, y, w, 20, 1, 20, 1, maxBots,
				v -> Component.translatable("nextbotchase.settings.max_bots", (int) v), v -> set(() -> maxBots = (int) v)));
		y += 24;
		settingWidgets.add(new RangeSlider(left, y, w, 20, 1, 10, 1, startBots,
				v -> Component.translatable("nextbotchase.settings.start_bots", (int) v), v -> set(() -> startBots = (int) v)));
		settingWidgets.add(new RangeSlider(right, y, w, 20, 5, 120, 5, botIntervalSeconds,
				v -> Component.translatable("nextbotchase.settings.bot_interval", (int) v), v -> set(() -> botIntervalSeconds = (int) v)));
		y += 24;
		settingWidgets.add(CycleButton.<MovementMode>builder(m -> Component.translatable(m.translationKey()), movement)
				.withValues(MovementMode.values())
				.withTooltip(m -> Tooltip.create(Component.translatable(m.translationKey() + ".info")))
				.create(left, y, w, 20, Component.translatable("nextbotchase.settings.movement"),
						(button, value) -> set(() -> movement = value)));
		settingWidgets.add(CycleButton.onOffBuilder(proximityEffects)
				.create(right, y, w, 20, Component.translatable("nextbotchase.settings.proximity"),
						(button, value) -> set(() -> proximityEffects = value)));
		y += 24;
		ChaseMode[] playable = java.util.Arrays.stream(ChaseMode.values()).filter(ChaseMode::isImplemented).toArray(ChaseMode[]::new);
		settingWidgets.add(CycleButton.<ChaseMode>builder(m -> Component.translatable(m.translationKey()), mode)
				.withValues(playable)
				.withTooltip(m -> Tooltip.create(Component.translatable(m.translationKey() + ".info")))
				.create(left, y, w, 20, Component.translatable("nextbotchase.settings.mode"),
						(button, value) -> set(() -> mode = value)));
		settingWidgets.add(new RangeSlider(right, y, w, 20, 1, 20, 1, escapeKeys,
				v -> Component.translatable("nextbotchase.settings.escape_keys", (int) v), v -> set(() -> escapeKeys = (int) v)));
		y += 24;
		for (AbstractWidget widget : settingWidgets) {
			widget.active = this.editable;
			this.addRenderableWidget(widget);
		}

		this.addRenderableWidget(Button.builder(Component.translatable("nextbotchase.settings.manage_bots"),
				b -> this.minecraft.setScreen(this.managesLocalBots() ? new BotListScreen(this) : new ServerBotsScreen(this)))
				.bounds(this.width / 2 - 100, y, 200, 20).build());

		this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> this.onClose())
				.bounds(this.width / 2 - 100, this.height - 28, 200, 20).build());
	}

	/** Nextbots can be edited here unless we're a guest on someone else's server. */
	private boolean managesLocalBots() {
		Minecraft mc = Minecraft.getInstance();
		return !this.inWorld || mc.getSingleplayerServer() != null;
	}

	private void set(Runnable change) {
		change.run();
		this.changed = true;
	}

	private static Component speedValue(double speed) {
		ChatFormatting color = speed < 5.6 ? ChatFormatting.GREEN : speed < 7.0 ? ChatFormatting.YELLOW : ChatFormatting.RED;
		return Component.literal(String.format("%.1f b/s", speed)).withStyle(color);
	}

	private static String formatTime(int seconds) {
		return String.format("%d:%02d", seconds / 60, seconds % 60);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		super.render(graphics, mouseX, mouseY, delta);
		graphics.drawCenteredString(this.font, this.title, this.width / 2, 15, 0xFFFFFFFF);
		Component note;
		if (!this.inWorld) {
			note = Component.translatable("nextbotchase.settings.note_local");
		} else if (this.editable) {
			note = Component.translatable("nextbotchase.settings.note_everyone");
		} else {
			note = Component.translatable("nextbotchase.settings.note_read_only");
		}
		graphics.drawCenteredString(this.font, note.copy().withStyle(ChatFormatting.GRAY), this.width / 2, 26, 0xFFFFFFFF);
	}

	@Override
	public void onClose() {
		if (this.changed && this.editable) {
			if (this.inWorld) {
				// The server checks permission, saves, and sends the new settings to everyone.
				ClientPlayNetworking.send(new SettingsPayload(this.values(), true));
			} else {
				NextbotConfig config = NextbotConfig.get();
				config.apply(this.values());
				config.save();
			}
		}
		this.minecraft.setScreen(this.parent);
	}

	/** In singleplayer, the built-in server picks up changed nextbots right away. */
	public static void reloadIntegratedServerBots() {
		IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
		if (server == null) {
			return;
		}
		server.execute(() -> {
			BotRegistry.reload();
			BotRegistry.syncAll(server);
			SettingsSync.sendToAll(server);
		});
	}
}
