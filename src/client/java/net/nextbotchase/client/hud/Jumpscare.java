package net.nextbotchase.client.hud;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.nextbotchase.client.bots.BotTextures;
import net.nextbotchase.client.bots.ClientBots;
import net.nextbotchase.client.render.NextbotRenderer;
import net.nextbotchase.client.ClientState;

/** When you get caught: the nextbot's face fills the screen for a moment, shaking. */
public final class Jumpscare {
	private static final long DURATION_MS = 1300;
	private static final RandomSource SHAKE = RandomSource.create();

	private static String botId;
	/** How many jumpscares were shown (for tests). */
	public static int shownCount;
	private static long startMs = -1;

	private Jumpscare() {
	}

	public static void trigger(String id) {
		if (!ClientState.settings.jumpscare()) {
			return;
		}
		botId = id;
		startMs = Util.getMillis();
		shownCount++;
	}

	public static boolean isActive() {
		return startMs >= 0 && Util.getMillis() - startMs <= DURATION_MS;
	}

	public static void reset() {
		startMs = -1;
	}

	public static void render(GuiGraphics graphics, DeltaTracker delta) {
		if (startMs < 0) {
			return;
		}
		long t = Util.getMillis() - startMs;
		if (t > DURATION_MS) {
			startMs = -1;
			return;
		}
		ClientBots.Bot bot = ClientBots.get(botId);
		BotTextures textures = bot != null ? bot.textures : null;
		Identifier texture = textures != null ? textures.current() : NextbotRenderer.builtInTexture(botId);
		float aspect = textures != null ? Math.max(0.25f, Math.min(4.0f, textures.aspect())) : 1.0f;

		int sw = graphics.guiWidth();
		int sh = graphics.guiHeight();
		float grow = 1.0f + Math.min(t, 300) / 300f * 0.35f; // rushes at you, then holds
		// Big enough to cover the screen, keeping the picture's shape.
		float cover = Math.max(sw / aspect, sh);
		int ph = (int) (cover * grow);
		int pw = (int) (ph * aspect);
		int shake = t < DURATION_MS - 300 ? 14 : 4;
		int x = (sw - pw) / 2 + SHAKE.nextInt(shake * 2 + 1) - shake;
		int y = (sh - ph) / 2 + SHAKE.nextInt(shake * 2 + 1) - shake;
		graphics.fill(0, 0, sw, sh, 0xFF000000);
		graphics.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0f, 0f, pw, ph, pw, ph);
	}
}
