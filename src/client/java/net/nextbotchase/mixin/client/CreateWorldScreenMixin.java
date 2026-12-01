package net.nextbotchase.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.nextbotchase.client.worldcreation.NextbotGameModeButton;

@Mixin(CreateWorldScreen.class)
public abstract class CreateWorldScreenMixin {
	@Inject(method = "onCreate", at = @At("HEAD"))
	private void nextbotchase$rememberNextbotMode(CallbackInfo ci) {
		NextbotGameModeButton.onWorldCreate(((CreateWorldScreen) (Object) this).getUiState());
	}
}
