package net.nextbotchase.client.config;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.nextbotchase.client.bots.ClientBots;

/**
 * On someone else's server: the server's nextbots, read-only. The server owner manages them in the server's
 * config/nextbotchase/nextbots folder and runs /nextbot reload.
 */
public class ServerBotsScreen extends Screen {
	private static final int CARD_W = 96;
	private static final int CARD_H = 92;
	private static final int PREVIEW = 56;

	private final Screen parent;
	private int page;

	public ServerBotsScreen(Screen parent) {
		super(Component.translatable("nextbotchase.server_bots.title"));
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
		return Math.max(1, (ClientBots.all().size() + perPage - 1) / perPage);
	}

	@Override
	protected void init() {
		int bottom = this.height - 28;
		if (pages() > 1) {
			this.addRenderableWidget(Button.builder(Component.literal("<"), b -> this.page = (this.page + pages() - 1) % pages())
					.bounds(this.width / 2 - 70, bottom - 26, 20, 20).build());
			this.addRenderableWidget(Button.builder(Component.literal(">"), b -> this.page = (this.page + 1) % pages())
					.bounds(this.width / 2 + 50, bottom - 26, 20, 20).build());
		}
		this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> this.onClose())
				.bounds(this.width / 2 - 100, bottom, 200, 20).build());
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		super.render(graphics, mouseX, mouseY, delta);
		graphics.drawCenteredString(this.font, this.title, this.width / 2, 12, 0xFFFFFFFF);
		graphics.drawCenteredString(this.font, Component.translatable("nextbotchase.server_bots.note").withStyle(ChatFormatting.GRAY),
				this.width / 2, 22, 0xFFFFFFFF);

		List<ClientBots.Bot> bots = ClientBots.all();
		int cols = cols();
		int perPage = cols * rows();
		int gridW = cols * CARD_W + (cols - 1) * 6;
		int left = (this.width - gridW) / 2;
		int top = 36;
		for (int i = 0; i < perPage; i++) {
			int index = this.page * perPage + i;
			if (index >= bots.size()) {
				break;
			}
			ClientBots.Bot bot = bots.get(index);
			int cx = left + (i % cols) * (CARD_W + 6);
			int cy = top + (i / cols) * (CARD_H + 6);
			graphics.fill(cx, cy, cx + CARD_W, cy + CARD_H, 0x55000000);
			graphics.renderOutline(cx, cy, CARD_W, CARD_H, 0x44FFFFFF);
			int px = cx + (CARD_W - PREVIEW) / 2;
			int py = cy + 6;
			Previews.drawFitted(graphics, bot.textures, px, py, PREVIEW);
			String name = this.font.plainSubstrByWidth(bot.name, CARD_W - 6);
			graphics.drawCenteredString(this.font, Component.literal(name), cx + CARD_W / 2, cy + PREVIEW + 12, 0xFFFFFFFF);
			Component sounds = Component.literal((bot.chaseSound != null ? "♫ chase " : "") + (bot.caughtSound != null ? "♫ caught" : ""))
					.withStyle(ChatFormatting.DARK_GRAY);
			graphics.drawCenteredString(this.font, sounds, cx + CARD_W / 2, cy + PREVIEW + 24, 0xFFFFFFFF);
		}
		if (bots.isEmpty()) {
			graphics.drawCenteredString(this.font, Component.translatable("nextbotchase.bots.empty"), this.width / 2, this.height / 2 - 20, 0xFFFFFFFF);
		}
		if (pages() > 1) {
			graphics.drawCenteredString(this.font, Component.translatable("nextbotchase.bots.page", this.page + 1, pages()),
					this.width / 2, this.height - 48, 0xFFFFFFFF);
		}
	}

	@Override
	public void onClose() {
		this.minecraft.setScreen(this.parent);
	}
}
