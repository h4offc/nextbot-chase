package net.nextbotchase.client.config;

import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.nextbotchase.NextbotChase;
import net.nextbotchase.bots.BotDefinition;
import net.nextbotchase.bots.BotLibrary;
import net.nextbotchase.client.bots.BotTextures;

/** Picture previews for the settings screens, loaded straight from the nextbot folders. */
public final class Previews implements AutoCloseable {
	private final Map<String, BotTextures> loaded = new HashMap<>();
	private final Map<String, Boolean> failed = new HashMap<>();
	private int counter;

	@Nullable
	public BotTextures get(BotDefinition def) {
		String key = key(def);
		if (this.failed.containsKey(key)) {
			return null;
		}
		BotTextures textures = this.loaded.get(key);
		if (textures == null) {
			try {
				byte[] bytes = Files.readAllBytes(BotLibrary.folder(def).resolve(def.image));
				textures = BotTextures.upload(bytes, "preview/" + def.id + "/" + (this.counter++));
				this.loaded.put(key, textures);
			} catch (Exception e) {
				NextbotChase.LOGGER.warn("Could not preview nextbot {}", def.id, e);
				this.failed.put(key, true);
				return null;
			}
		}
		return textures;
	}

	/** Draws the picture fitted into a box, keeping its shape. */
	public void draw(GuiGraphics graphics, BotDefinition def, int x, int y, int box) {
		drawFitted(graphics, this.get(def), x, y, box);
	}

	/** Draws a picture into a square box, keeping its shape. */
	public static void drawFitted(GuiGraphics graphics, @Nullable BotTextures textures, int x, int y, int box) {
		graphics.fill(x, y, x + box, y + box, 0x66000000);
		if (textures == null) {
			return;
		}
		float aspect = textures.aspect();
		int w = aspect >= 1 ? box : Math.round(box * aspect);
		int h = aspect >= 1 ? Math.round(box / aspect) : box;
		int dx = x + (box - w) / 2;
		int dy = y + (box - h) / 2;
		graphics.blit(RenderPipelines.GUI_TEXTURED, textures.current(), dx, dy, 0f, 0f, w, h, w, h);
	}

	/** Forget a nextbot's preview (after its picture changed). */
	public void invalidate(BotDefinition def) {
		String prefix = def.id + "|";
		this.loaded.entrySet().removeIf(e -> {
			if (e.getKey().startsWith(prefix)) {
				e.getValue().close();
				return true;
			}
			return false;
		});
		this.failed.keySet().removeIf(k -> k.startsWith(prefix));
	}

	private static String key(BotDefinition def) {
		return def.id + "|" + def.image;
	}

	@Override
	public void close() {
		this.loaded.values().forEach(BotTextures::close);
		this.loaded.clear();
		this.failed.clear();
	}
}
