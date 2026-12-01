package net.nextbotchase.client.config;

import java.nio.file.Path;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.nextbotchase.bots.BotDefinition;
import net.nextbotchase.bots.BotLibrary;
import net.nextbotchase.bots.BotLibrary.SoundKind;

/**
 * Edit one nextbot: name, speed, size, picture, chase sound and caught sound.
 * Files can be chosen with a file dialog or dragged onto the window.
 */
public class BotEditScreen extends Screen {
	private static final int PREVIEW = 120;

	private final BotListScreen parent;
	private final BotDefinition def;
	private EditBox nameBox;
	private Button chaseButton;
	private Button caughtButton;
	private Component status = Component.empty();

	public BotEditScreen(BotListScreen parent, BotDefinition def) {
		super(Component.translatable("nextbotchase.edit.title"));
		this.parent = parent;
		this.def = def;
	}

	@Override
	protected void init() {
		int total = PREVIEW + 12 + 220;
		int left = (this.width - total) / 2;
		int x = left + PREVIEW + 12;
		int y = 36;

		this.nameBox = new EditBox(this.font, x, y, 220, 20, Component.translatable("nextbotchase.edit.name"));
		this.nameBox.setMaxLength(48);
		this.nameBox.setValue(this.def.name);
		this.addRenderableWidget(this.nameBox);
		y += 24;
		this.addRenderableWidget(new RangeSlider(x, y, 220, 20, 0.5, 2.0, 0.05, this.def.speed,
				v -> Component.translatable("nextbotchase.edit.speed", String.format("%.2f", v)), v -> this.def.speed = v));
		y += 24;
		this.addRenderableWidget(new RangeSlider(x, y, 220, 20, 1.0, 4.0, 0.1, this.def.size,
				v -> Component.translatable("nextbotchase.edit.size", String.format("%.1f", v)), v -> this.def.size = v));
		y += 24;
		this.addRenderableWidget(Button.builder(Component.translatable("nextbotchase.edit.picture"),
				b -> FilePicker.pickImage(this::setImage)).bounds(x, y, 220, 20).build());
		y += 24;
		this.chaseButton = this.addRenderableWidget(Button.builder(soundLabel(SoundKind.CHASE),
				b -> FilePicker.pickSound(p -> this.setSound(SoundKind.CHASE, p))).bounds(x, y, 196, 20).build());
		this.addRenderableWidget(Button.builder(Component.literal("X"), b -> this.setSound(SoundKind.CHASE, null))
				.bounds(x + 200, y, 20, 20).build());
		y += 24;
		this.caughtButton = this.addRenderableWidget(Button.builder(soundLabel(SoundKind.CAUGHT),
				b -> FilePicker.pickSound(p -> this.setSound(SoundKind.CAUGHT, p))).bounds(x, y, 196, 20).build());
		this.addRenderableWidget(Button.builder(Component.literal("X"), b -> this.setSound(SoundKind.CAUGHT, null))
				.bounds(x + 200, y, 20, 20).build());

		int bottom = this.height - 28;
		this.addRenderableWidget(Button.builder(Component.translatable("nextbotchase.edit.delete").withStyle(ChatFormatting.RED),
				b -> this.minecraft.setScreen(new ConfirmScreen(yes -> {
					if (yes) {
						try {
							BotLibrary.delete(this.def);
							this.parent.previews().invalidate(this.def);
							this.parent.markChanged();
							this.minecraft.setScreen(this.parent);
							return;
						} catch (Exception e) {
							this.status = Component.literal(String.valueOf(e.getMessage())).withStyle(ChatFormatting.RED);
						}
					}
					this.minecraft.setScreen(this);
				}, Component.translatable("nextbotchase.edit.delete"),
						Component.translatable("nextbotchase.edit.delete.confirm", this.def.name))))
				.bounds(this.width / 2 - 154, bottom, 150, 20).build());
		this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> this.onClose())
				.bounds(this.width / 2 + 4, bottom, 150, 20).build());
	}

	private Component soundLabel(SoundKind kind) {
		String file = kind == SoundKind.CHASE ? this.def.chaseSound : this.def.caughtSound;
		Component value = file == null
				? Component.translatable("nextbotchase.edit.sound_default").withStyle(ChatFormatting.GRAY)
				: Component.translatable("nextbotchase.edit.sound_custom").withStyle(ChatFormatting.GREEN);
		return Component.translatable(kind == SoundKind.CHASE ? "nextbotchase.edit.chase_sound" : "nextbotchase.edit.caught_sound", value);
	}

	private void setImage(Path file) {
		try {
			BotLibrary.setImage(this.def, file);
			this.parent.previews().invalidate(this.def);
			this.parent.markChanged();
			this.status = Component.translatable("nextbotchase.edit.picture_set").withStyle(ChatFormatting.GREEN);
		} catch (Exception e) {
			this.status = Component.literal(String.valueOf(e.getMessage())).withStyle(ChatFormatting.RED);
		}
	}

	private void setSound(SoundKind kind, Path file) {
		try {
			BotLibrary.setSound(this.def, kind, file);
			this.parent.markChanged();
			this.chaseButton.setMessage(soundLabel(SoundKind.CHASE));
			this.caughtButton.setMessage(soundLabel(SoundKind.CAUGHT));
			this.status = file == null ? Component.empty()
					: Component.translatable("nextbotchase.edit.sound_set").withStyle(ChatFormatting.GREEN);
		} catch (Exception e) {
			this.status = Component.literal(String.valueOf(e.getMessage())).withStyle(ChatFormatting.RED);
		}
	}

	/** Drop a picture to replace it; drop an .ogg on the "Caught sound" button for that one, anywhere else for the chase sound. */
	@Override
	public void onFilesDrop(List<Path> files) {
		for (Path file : files) {
			if (BotLibrary.isImageFile(file)) {
				this.setImage(file);
			} else if (BotLibrary.isSoundFile(file)) {
				this.setSound(this.caughtButton.isHovered() ? SoundKind.CAUGHT : SoundKind.CHASE, file);
			}
		}
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		super.render(graphics, mouseX, mouseY, delta);
		graphics.drawCenteredString(this.font, this.title, this.width / 2, 12, 0xFFFFFFFF);
		int total = PREVIEW + 12 + 220;
		int left = (this.width - total) / 2;
		this.parent.previews().draw(graphics, this.def, left, 36, PREVIEW);
		graphics.drawCenteredString(this.font, Component.translatable("nextbotchase.edit.drop_hint").withStyle(ChatFormatting.GRAY),
				this.width / 2, 36 + 6 * 24 + 4, 0xFFFFFFFF);
		graphics.drawCenteredString(this.font, Component.translatable("nextbotchase.edit.mono_hint").withStyle(ChatFormatting.DARK_GRAY),
				this.width / 2, 36 + 6 * 24 + 16, 0xFFFFFFFF);
		graphics.drawCenteredString(this.font, this.status, this.width / 2, this.height - 44, 0xFFFFFFFF);
	}

	@Override
	public void onClose() {
		String name = this.nameBox.getValue().trim();
		this.def.name = name.isEmpty() ? "Nextbot" : name;
		try {
			BotLibrary.save(this.def);
			this.parent.markChanged();
		} catch (Exception e) {
			this.status = Component.literal(String.valueOf(e.getMessage())).withStyle(ChatFormatting.RED);
			return;
		}
		this.minecraft.setScreen(this.parent);
	}
}
