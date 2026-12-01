package net.nextbotchase.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Camera;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.nextbotchase.client.ClientState;
import net.nextbotchase.client.hud.ProximityEffect;
import net.nextbotchase.client.movement.StepSmoothing;
import net.nextbotchase.client.ragdoll.DeathCam;

/** Smooth step-ups, the nearby-nextbot camera shake and the death cam, in Nextbot worlds only. */
@Mixin(Camera.class)
public abstract class CameraMixin {
	@Shadow
	private boolean detached;

	@Shadow
	protected abstract void setPosition(double x, double y, double z);

	@Shadow
	protected abstract void setRotation(float yaw, float pitch);

	@Shadow
	public abstract Vec3 position();

	@Inject(method = "setup", at = @At("TAIL"))
	private void nextbotchase$adjustCamera(Level level, Entity entity, boolean detached, boolean mirrored, float partialTick,
			CallbackInfo ci) {
		if (!(entity instanceof LocalPlayer) || !ClientState.modeEnabled) {
			return;
		}
		if (DeathCam.isActive()) {
			// Caught: watch your own body fly.
			double[] cam = DeathCam.frame(this.position(), partialTick);
			this.detached = true; // no hand in view
			this.setRotation((float) cam[3], (float) cam[4]);
			this.setPosition(cam[0], cam[1], cam[2]);
			return;
		}
		double down = StepSmoothing.cameraOffset();
		double shakeX = ProximityEffect.shake();
		double shakeY = ProximityEffect.shake();
		if (down == 0 && shakeX == 0 && shakeY == 0) {
			return;
		}
		Vec3 pos = this.position();
		this.setPosition(pos.x + shakeX, pos.y - down + shakeY, pos.z);
	}
}
