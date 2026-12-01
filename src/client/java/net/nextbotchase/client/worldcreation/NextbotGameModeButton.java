package net.nextbotchase.client.worldcreation;

import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState.SelectedGameMode;
import net.minecraft.network.chat.Component;
import net.nextbotchase.game.ModeRules;

/**
 * Replaces the Create World screen's "Game Mode" button with one that also offers "Nextbot".
 * Vanilla only knows Survival/Hardcore/Creative, so a Nextbot world is created as Survival and marked as a
 * Nextbot world when it first loads.
 */
public final class NextbotGameModeButton {
	/** Stand-in value for the Nextbot option in the cycle button. */
	public static final Object NEXTBOT = new Object();
	public static final Component NAME = Component.translatable("nextbotchase.gamemode.nextbot");
	public static final Tooltip TOOLTIP = Tooltip.create(Component.translatable("nextbotchase.gamemode.nextbot.info"));


	private NextbotGameModeButton() {
	}

	public static boolean isNextbot(WorldCreationUiState uiState) {
		return ((NextbotWorldCreation) uiState).nextbotchase$isNextbot();
	}

	public static Tooltip tooltipFor(WorldCreationUiState uiState) {
		return TOOLTIP;
	}

	public static CycleButton<Object> create(WorldCreationUiState uiState, int x, int y, int width, int height, Component label) {
		Object initial = isNextbot(uiState) ? NEXTBOT : uiState.getGameMode();
		CycleButton<Object> button = CycleButton.<Object>builder(NextbotGameModeButton::nameOf, initial)
				.withValues(SelectedGameMode.SURVIVAL, SelectedGameMode.HARDCORE, SelectedGameMode.CREATIVE, NEXTBOT)
				.create(x, y, width, height, label, (btn, value) -> {
					if (value == NEXTBOT) {
						((NextbotWorldCreation) uiState).nextbotchase$setNextbot(true);
						btn.setTooltip(tooltipFor(uiState));
					} else {
						((NextbotWorldCreation) uiState).nextbotchase$setNextbot(false);
						uiState.setGameMode((SelectedGameMode) value);
					}
				});
		((NextbotModeButtonAccess) button).nextbot$markGameModeButton(uiState);
		return button;
	}

	/** Called when the world is actually created. */
	public static void onWorldCreate(WorldCreationUiState uiState) {
		ModeRules.pendingEnableForNewWorld = isNextbot(uiState);
	}

	private static Component nameOf(Object value) {
		if (value instanceof SelectedGameMode mode) {
			return mode.displayName;
		}
		return NAME;
	}

	/** Implemented on CycleButton by a mixin. */
	public interface NextbotModeButtonAccess {
		void nextbot$markGameModeButton(WorldCreationUiState uiState);

		/** True if this is the game mode button and "Nextbot" is picked. */
		boolean nextbot$showsNextbot();

		/** The tooltip for the Nextbot mode that's picked. */
		Tooltip nextbot$tooltip();
	}
}
