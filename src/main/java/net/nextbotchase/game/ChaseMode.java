package net.nextbotchase.game;

import java.util.Locale;

/**
 * The different ways to play a round. Only SURVIVE is implemented so far; the others are planned.
 */
public enum ChaseMode {
	SURVIVE(true),
	INFECTION(false),
	ESCAPE(false),
	DARKNESS(false),
	HIDE_AND_SEEK(false);

	private final boolean implemented;

	ChaseMode(boolean implemented) {
		this.implemented = implemented;
	}

	public boolean isImplemented() {
		return implemented;
	}

	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	public String translationKey() {
		return "nextbotchase.mode." + id();
	}

	public static ChaseMode byId(String id) {
		for (ChaseMode mode : values()) {
			if (mode.id().equals(id)) {
				return mode;
			}
		}
		return null;
	}
}
