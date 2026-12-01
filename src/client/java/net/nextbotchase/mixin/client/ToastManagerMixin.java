package net.nextbotchase.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.nextbotchase.client.ClientState;

/** No pop-ups (recipes, tutorial hints, advancements) in Nextbot worlds. */
@Mixin(ToastManager.class)
public abstract class ToastManagerMixin {
	@Inject(method = "addToast", at = @At("HEAD"), cancellable = true)
	private void nextbotchase$noToasts(Toast toast, CallbackInfo ci) {
		if (ClientState.modeEnabled) {
			ci.cancel();
		}
	}
}
