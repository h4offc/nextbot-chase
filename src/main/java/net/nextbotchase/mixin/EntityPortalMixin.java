package net.nextbotchase.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.nextbotchase.entity.NextbotEntity;
import net.nextbotchase.game.ModeRules;

/**
 * No portals in Nextbot worlds: nextbots only hunt in their own dimension, so a Nether portal would be
 * a free escape. Creative players (map builders) can still use them.
 */
@Mixin(Entity.class)
public abstract class EntityPortalMixin {
	@Inject(method = "canUsePortal", at = @At("HEAD"), cancellable = true)
	private void nextbotchase$noPortals(boolean allowPassengers, CallbackInfoReturnable<Boolean> cir) {
		Entity self = (Entity) (Object) this;
		boolean affected = self instanceof NextbotEntity || (self instanceof Player player && !player.isCreative());
		if (affected && ModeRules.isEnabled(self.level())) {
			cir.setReturnValue(false);
		}
	}
}
