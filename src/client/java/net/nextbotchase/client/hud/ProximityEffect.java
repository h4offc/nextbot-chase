package net.nextbotchase.client.hud;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.nextbotchase.client.ClientState;
import net.nextbotchase.entity.NextbotEntity;

/**
 * The closer a nextbot gets, the redder the screen edges turn, and the camera starts to shake.
 * Turned on or off by the server's "Proximity effects" setting.
 */
public final class ProximityEffect {
	private static final double START = 24.0; // blocks: effect begins
	private static final double FULL = 4.0;   // blocks: full strength
	private static final RandomSource SHAKE = RandomSource.create();
	private static float intensity;

	private ProximityEffect() {
	}

	/** 0 (no nextbot near) to 1 (right next to you). Updated every client tick. */
	public static float intensity() {
		return intensity;
	}

	public static void tick(Minecraft mc) {
		float target = 0;
		if (mc.level != null && mc.player != null && ClientState.modeEnabled && ClientState.settings.proximityEffects()
				&& !mc.player.isSpectator()) {
			double nearest = Double.MAX_VALUE;
			for (Entity entity : mc.level.entitiesForRendering()) {
				if (entity instanceof NextbotEntity) {
					nearest = Math.min(nearest, entity.distanceTo(mc.player));
				}
			}
			target = (float) Mth.clamp((START - nearest) / (START - FULL), 0.0, 1.0);
		}
		intensity += (target - intensity) * 0.3f; // fade in and out
	}

	/** Small random camera offset (blocks) for this frame. */
	public static double shake() {
		float i = intensity;
		if (i < 0.35f) {
			return 0;
		}
		return (SHAKE.nextDouble() - 0.5) * 0.06 * (i - 0.35f) / 0.65f;
	}

	public static void render(GuiGraphics graphics, DeltaTracker delta) {
		float i = intensity;
		if (i < 0.02f) {
			return;
		}
		int w = graphics.guiWidth();
		int h = graphics.guiHeight();
		int depth = (int) (Math.min(w, h) * (0.12f + 0.25f * i));
		int maxAlpha = (int) (200 * i);
		int strips = Math.max(1, depth); // one ring per pixel: a smooth fade
		for (int s = 0; s < strips; s++) {
			float f = 1.0f - s / (float) strips; // 1 at the edge, fading inwards
			int alpha = (int) (maxAlpha * f * f);
			int color = (alpha << 24) | 0x8B0000;
			int inset = depth * s / strips;
			int next = depth * (s + 1) / strips;
			graphics.fill(inset, inset, w - inset, next, color);           // top
			graphics.fill(inset, h - next, w - inset, h - inset, color);   // bottom
			graphics.fill(inset, next, next, h - next, color);             // left
			graphics.fill(w - next, next, w - inset, h - next, color);     // right
		}
	}
}
