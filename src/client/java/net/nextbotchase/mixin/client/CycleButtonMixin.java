package net.nextbotchase.mixin.client;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.nextbotchase.client.worldcreation.NextbotGameModeButton;

/**
 * While "Nextbot" is picked, the world is internally Survival. Vanilla keeps pushing "Survival" back into the
 * game mode button whenever any setting changes; this keeps the button showing "Nextbot" instead.
 */
@Mixin(CycleButton.class)
public abstract class CycleButtonMixin implements NextbotGameModeButton.NextbotModeButtonAccess {
	@Unique
	@Nullable
	private WorldCreationUiState nextbotchase$uiState;

	@Override
	public void nextbot$markGameModeButton(WorldCreationUiState uiState) {
		this.nextbotchase$uiState = uiState;
	}

	@Override
	public net.minecraft.client.gui.components.Tooltip nextbot$tooltip() {
		return NextbotGameModeButton.tooltipFor(this.nextbotchase$uiState);
	}

	@Override
	public boolean nextbot$showsNextbot() {
		return this.nextbotchase$uiState != null && NextbotGameModeButton.isNextbot(this.nextbotchase$uiState);
	}

	@Inject(method = "setValue", at = @At("HEAD"), cancellable = true)
	private void nextbotchase$keepNextbotSelected(Object value, CallbackInfo ci) {
		if (this.nextbot$showsNextbot() && value == WorldCreationUiState.SelectedGameMode.SURVIVAL) {
			ci.cancel();
		}
	}
}
