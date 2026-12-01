package net.nextbotchase.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.nextbotchase.client.movement.SourceMovement;

/** Hooks Source-style movement into the local player's physics in Nextbot worlds. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMovementMixin {
	@Shadow
	protected abstract double getEffectiveGravity();

	@Inject(method = "travelInAir", at = @At("HEAD"), cancellable = true)
	private void nextbotchase$sourceMovement(Vec3 input, CallbackInfo ci) {
		if (!((Object) this instanceof LocalPlayer player)) {
			return;
		}
		if (SourceMovement.applies(player)) {
			SourceMovement.travel(player, input, this.getEffectiveGravity());
			ci.cancel();
		}
	}

	/** Vanilla gives a big forward push on every sprint-jump; Source doesn't (speed comes from strafing). */
	@WrapOperation(method = "jumpFromGround",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;addDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"))
	private void nextbotchase$noSprintJumpBoost(LivingEntity self, Vec3 boost, Operation<Void> original) {
		if (self instanceof LocalPlayer player && SourceMovement.applies(player)) {
			return;
		}
		original.call(self, boost);
	}
}
