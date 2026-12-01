package net.nextbotchase.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.world.entity.LivingEntity;

/** Lets bunny hop movement skip vanilla's jump delay, so you hop the instant you land. */
@Mixin(LivingEntity.class)
public interface LivingEntityAccessor {
	@Accessor("noJumpDelay")
	void nextbotchase$setNoJumpDelay(int ticks);
}
