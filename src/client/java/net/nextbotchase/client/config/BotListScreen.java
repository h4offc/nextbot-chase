package net.nextbotchase.client.config;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.nextbotchase.NextbotChase;
import net.nextbotchase.bots.BotDefinition;
import net.nextbotchase.bots.BotLibrary;

/**
 * All nextbots as cards (picture, name, Edit, On/Off), a page at a time.
 * New nextbots: "Add nextbot..." or drag & drop .png / .gif files onto the window.
 */
public class BotListScreen extends Screen {
	private static final int CARD_W = 96;
	private static final int CARD_H = 112;
	private static final int PREVIEW = 56;

	private final Screen parent;
	private final Previews previews = new Previews();
	private List<BotDefinition> bots = new ArrayList<>();
	private int page;
	private boolean changed;
	private Component status = Component.empty();

	public BotListScreen(Screen parent) {
		super(Component.translatable("nextbotchase.bots.title"));
		this.parent = parent;
	}

	private int cols() {
		return Math.max(1, (this.width - 20) / (CARD_W + 6));
	}

	private int rows() {
		return Math.max(1, (this.height - 110) / (CARD_H + 6));
	}

	private int pages() {
		int perPage = cols() * rows();
		return Math.max(1, (this.bots.size() + perPage - 1) / perPage);
	}

	@Override
	protected void init() {
		this.bots = BotLibrary.loadAll();
		this.page = Math.min(this.page, pages() - 1);
		int cols = cols();
		int rows = rows();
		int perPage = cols * rows;
		int gridW = cols * CARD_W + (cols - 1) * 6;
		int left = (this.width - gridW) / 2;
		int top = 34;

		for (int i = 0; i < perPage; i++) {
			int index = this.page * perPage + i;
			if (index >= this.bots.size()) {
				break;
			}
			BotDefinition def = this.bots.get(index);
			int cx = left + (i % cols) * (CARD_W + 6);
			int cy = top + (i / cols) * (CARD_H + 6);
			int by = cy + CARD_H - 24;
			this.addRenderableWidget(Button.builder(Component.translatable("nextbotchase.bots.edit"),
					b -> this.minecraft.setScreen(new BotEditScreen(this, def))).bounds(cx + 4, by, 44, 20).build());
			this.addRenderableWidget(Button.builder(onOff(def.enabled), b -> {
				def.enabled = !def.enabled;
				this.saveQuietly(def);
				b.setMessage(onOff(def.enabled));
			}).bounds(cx + CARD_W - 48, by, 44, 20).build());
		}

		int bottom = this.height - 28;
		if (pages() > 1) {
			this.addRenderableWidget(Button.builder(Component.literal("<"), b -> {
				this.page = (this.page + pages() - 1) % pages();
				this.rebuildWidgets();
			}).bounds(this.width / 2 - 70, bottom - 26, 20, 20).build());
			this.addRenderableWidget(Button.builder(Component.literal(">"), b -> {
				this.page = (this.page + 1) % pages();
				this.rebuildWidgets();
			}).bounds(this.width / 2 + 50, bottom - 26, 20, 20).build());
		}

		int bw = 98;
		int bx = this.width / 2 - (bw * 4 + 12) / 2;
		this.addRenderableWidget(Button.builder(Component.translatable("nextbotchase.bots.add"),
				b -> FilePicker.pickImage(this::addBot)).bounds(bx, bottom, bw, 20).build());
		this.addRenderableWidget(Button.builder(Component.translatable("nextbotchase.bots.open_folder"),
				b -> Util.getPlatform().openPath(BotLibrary.botsDir())).bounds(bx + bw + 4, bottom, bw, 20).build());
		this.addRenderableWidget(Button.builder(Component.translatable("nextbotchase.bots.restore"),
				b -> this.minecraft.setScreen(new ConfirmScreen(yes -> {
					if (yes) {
						BotLibrary.installDefaults();
						this.previews.close();
						this.changed = true;
					}
					this.minecraft.setScreen(this);
				}, Component.translatable("nextbotchase.bots.restore"), Component.translatable("nextbotchase.bots.restore.confirm"))))
				.bounds(bx + (bw + 4) * 2, bottom, bw, 20).build());
		this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> this.onClose())
				.bounds(bx + (bw + 4) * 3, bottom, bw, 20).build());
	}

	private static Component onOff(boolean enabled) {
		return enabled ? Component.translatable("nextbotchase.bots.on").withStyle(ChatFormatting.GREEN)
				: Component.translatable("nextbotchase.bots.off").withStyle(ChatFormatting.RED);
	}

	private void saveQuietly(BotDefinition def) {
		try {
			BotLibrary.save(def);
			this.changed = true;
		} catch (Exception e) {
			this.status = Component.literal(e.getMessage()).withStyle(ChatFormatting.RED);
		}
	}

	private void addBot(Path image) {
		try {
			BotDefinition def = BotLibrary.create(image);
			this.changed = true;
			this.status = Component.translatable("nextbotchase.bots.added", def.name).withStyle(ChatFormatting.GREEN);
			this.minecraft.setScreen(new BotEditScreen(this, def));
		} catch (Exception e) {
			NextbotChase.LOGGER.warn("Could not add nextbot from {}", image, e);
			this.status = Component.literal(String.valueOf(e.getMessage())).withStyle(ChatFormatting.RED);
		}
	}

	/** Drag & drop pictures onto the window to add them as nextbots. */
	@Override
	public void onFilesDrop(List<Path> files) {
		int added = 0;
		for (Path file : files) {
			if (!BotLibrary.isImageFile(file)) {
				continue;
			}
			try {
				BotLibrary.create(file);
				added++;
			} catch (Exception e) {
				this.status = Component.literal(file.getFileName() + ": " + e.getMessage()).withStyle(ChatFormatting.RED);
			}
		}
		if (added > 0) {
			this.changed = true;
			this.status = Component.translatable("nextbotchase.bots.added_count", added).withStyle(ChatFormatting.GREEN);
			this.rebuildWidgets();
		}
	}

	void markChanged() {
		this.changed = true;
	}

	Previews previews() {
		return this.previews;
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		super.render(graphics, mouseX, mouseY, delta);
		graphics.drawCenteredString(this.font, this.title, this.width / 2, 12, 0xFFFFFFFF);
		graphics.drawCenteredString(this.font, Component.translatable("nextbotchase.bots.drop_hint").withStyle(ChatFormatting.GRAY),
				this.width / 2, 22, 0xFFFFFFFF);

		int cols = cols();
		int perPage = cols * rows();
		int gridW = cols * CARD_W + (cols - 1) * 6;
		int left = (this.width - gridW) / 2;
		int top = 34;
		for (int i = 0; i < perPage; i++) {
			int index = this.page * perPage + i;
			if (index >= this.bots.size()) {
				break;
			}
			BotDefinition def = this.bots.get(index);
			int cx = left + (i % cols) * (CARD_W + 6);
			int cy = top + (i / cols) * (CARD_H + 6);
			graphics.fill(cx, cy, cx + CARD_W, cy + CARD_H, def.enabled ? 0x55000000 : 0x55300000);
			graphics.renderOutline(cx, cy, CARD_W, CARD_H, 0x44FFFFFF);
			this.previews.draw(graphics, def, cx + (CARD_W - PREVIEW) / 2, cy + 4, PREVIEW);
			String name = this.font.plainSubstrByWidth(def.name, CARD_W - 6);
			graphics.drawCenteredString(this.font, Component.literal(name), cx + CARD_W / 2, cy + PREVIEW + 8, 0xFFFFFFFF);
			if (def.isGif()) {
				graphics.drawString(this.font, Component.literal("GIF").withStyle(ChatFormatting.AQUA), cx + 3, cy + 3, 0xFFFFFFFF);
			}
		}
		if (this.bots.isEmpty()) {
			graphics.drawCenteredString(this.font, Component.translatable("nextbotchase.bots.empty"), this.width / 2, this.height / 2 - 20, 0xFFFFFFFF);
		}
		if (pages() > 1) {
			graphics.drawCenteredString(this.font, Component.translatable("nextbotchase.bots.page", this.page + 1, pages()),
					this.width / 2, this.height - 48, 0xFFFFFFFF);
		}
		graphics.drawCenteredString(this.font, this.status, this.width / 2, this.height - 62, 0xFFFFFFFF);
	}

	@Override
	public void removed() {
		// Called when switching to the edit screen too; previews are kept until onClose.
	}

	@Override
	public void onClose() {
		this.previews.close();
		if (this.changed) {
			NextbotSettingsScreen.reloadIntegratedServerBots();
		}
		this.minecraft.setScreen(this.parent);
	}
}
