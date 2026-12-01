package net.nextbotchase.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.network.chat.Component;
import net.nextbotchase.client.worldcreation.NextbotGameModeButton;

/** Swaps the vanilla "Game Mode" button on the Create World screen for one that also has "Nextbot". */
@Mixin(targets = "net.minecraft.client.gui.screens.worldselection.CreateWorldScreen$GameTab")
public abstract class CreateWorldGameTabMixin {
	@WrapOperation(
			method = "<init>",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/gui/components/CycleButton$Builder;create(IIIILnet/minecraft/network/chat/Component;Lnet/minecraft/client/gui/components/CycleButton$OnValueChange;)Lnet/minecraft/client/gui/components/CycleButton;",
					ordinal = 0))
	private CycleButton<?> nextbotchase$addNextbotGameMode(CycleButton.Builder<?> builder, int x, int y, int width, int height,
			Component label, CycleButton.OnValueChange<?> onValueChange, Operation<CycleButton<?>> original) {
		if (Minecraft.getInstance().screen instanceof CreateWorldScreen screen) {
			return NextbotGameModeButton.create(screen.getUiState(), x, y, width, height, label);
		}
		return original.call(builder, x, y, width, height, label, onValueChange);
	}
}
