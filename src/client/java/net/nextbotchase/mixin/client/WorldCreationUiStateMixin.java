package net.nextbotchase.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.nextbotchase.client.worldcreation.NextbotWorldCreation;

@Mixin(WorldCreationUiState.class)
public abstract class WorldCreationUiStateMixin implements NextbotWorldCreation {
	@Unique
	private boolean nextbotchase$nextbot;


	@Override
	public boolean nextbotchase$isNextbot() {
		return this.nextbotchase$nextbot;
	}

	@Override
	public void nextbotchase$setNextbot(boolean nextbot) {
		this.nextbotchase$nextbot = nextbot;
		if (nextbot) {
			// Nextbot worlds are created as Survival internally; players become Adventure when they join.
			((WorldCreationUiState) (Object) this).setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
		}
	}
}
