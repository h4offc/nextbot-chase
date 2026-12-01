package net.nextbotchase.mixin;

import java.util.Collection;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.nextbotchase.game.ModeRules;

/** No crafting in Nextbot worlds, so no recipes get unlocked (and no "New Recipes" pop-ups). */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {
	@Inject(method = "awardRecipes", at = @At("HEAD"), cancellable = true)
	private void nextbotchase$noRecipes(Collection<RecipeHolder<?>> recipes, CallbackInfoReturnable<Integer> cir) {
		if (ModeRules.isServerEnabled()) {
			cir.setReturnValue(0);
		}
	}
}
