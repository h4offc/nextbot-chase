package net.nextbotchase.mixin.client;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mojang.blaze3d.audio.SoundBuffer;

import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.nextbotchase.NextbotChase;
import net.nextbotchase.client.bots.BotTextures;
import net.nextbotchase.client.bots.ClientBots;
import net.nextbotchase.client.sound.BotAudio;

/**
 * Lets the sound engine load nextbot sounds that came from the server (instead of from a resource pack),
 * converted to mono.
 */
@Mixin(SoundBufferLibrary.class)
public abstract class SoundBufferLibraryMixin {
	@Shadow
	@Final
	private Map<Identifier, CompletableFuture<SoundBuffer>> cache;

	@Inject(method = "getCompleteBuffer", at = @At("HEAD"), cancellable = true)
	private void nextbotchase$botSound(Identifier id, CallbackInfoReturnable<CompletableFuture<SoundBuffer>> cir) {
		if (!BotTextures.NAMESPACE.equals(id.getNamespace())) {
			return;
		}
		cir.setReturnValue(this.cache.computeIfAbsent(id, key -> CompletableFuture.supplyAsync(() -> {
			byte[] data = ClientBots.openSound(key);
			if (data == null) {
				throw new CompletionException(new IllegalStateException("No nextbot sound " + key));
			}
			try {
				return BotAudio.decodeMono(data);
			} catch (Exception e) {
				NextbotChase.LOGGER.warn("Could not play nextbot sound {} (is it an Ogg Vorbis file?)", key, e);
				throw new CompletionException(e);
			}
		}, Util.nonCriticalIoPool())));
	}
}
