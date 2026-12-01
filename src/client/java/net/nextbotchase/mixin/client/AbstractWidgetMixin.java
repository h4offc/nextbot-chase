package net.nextbotchase.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.nextbotchase.client.worldcreation.NextbotGameModeButton;

/** Shows the Nextbot description as the game mode button's tooltip while "Nextbot" is picked. */
@Mixin(AbstractWidget.class)
public abstract class AbstractWidgetMixin {
	@ModifyVariable(method = "setTooltip", at = @At("HEAD"), argsOnly = true)
	private Tooltip nextbotchase$nextbotTooltip(Tooltip tooltip) {
		if (this instanceof NextbotGameModeButton.NextbotModeButtonAccess access && access.nextbot$showsNextbot()) {
			return NextbotGameModeButton.TOOLTIP;
		}
		return tooltip;
	}
}
