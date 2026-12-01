package net.nextbotchase.client.movement;

import net.minecraft.util.Util;

/**
 * When you step up a block, Minecraft moves the camera up instantly, which feels like a jolt.
 * This lowers the camera by the step and lets it glide back up over a fraction of a second, like in Source games.
 */
public final class StepSmoothing {
	private static final double SPEED = 14.0; // how fast the camera catches up (1/s)
	private static double offset;
	private static long lastNanos = Util.getNanos();

	private StepSmoothing() {
	}

	public static void add(double rise) {
		offset = Math.min(offset + rise, 1.5);
	}

	/** How far below its real position the camera should be right now. Call once per frame. */
	public static double cameraOffset() {
		long now = Util.getNanos();
		double dt = Math.min((now - lastNanos) / 1.0E9, 0.1);
		lastNanos = now;
		offset *= Math.exp(-dt * SPEED);
		if (offset < 0.001) {
			offset = 0;
		}
		return offset;
	}

	public static void reset() {
		offset = 0;
	}
}
