package net.nextbotchase.game;

import java.util.Locale;

/** How players move in a Nextbot world. Set by the server, the same for everyone. */
public enum MovementMode {
	/** Garry's Mod / Source movement: bunny hopping and air strafing, with its real numbers. */
	FULL,
	/** Easy bunny hopping: hold jump and steer, every hop adds a little speed. */
	LITE,
	/** Plain Minecraft movement. */
	OFF;

	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	public String translationKey() {
		return "nextbotchase.movement." + id();
	}

	public boolean isBhop() {
		return this == FULL || this == LITE;
	}

	public static MovementMode byId(String id) {
		for (MovementMode mode : values()) {
			if (mode.id().equals(id)) {
				return mode;
			}
		}
		return FULL;
	}

	public static MovementMode byOrdinal(int ordinal) {
		MovementMode[] all = values();
		return ordinal >= 0 && ordinal < all.length ? all[ordinal] : FULL;
	}
}
