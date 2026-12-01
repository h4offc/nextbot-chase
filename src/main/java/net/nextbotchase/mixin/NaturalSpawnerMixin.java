package net.nextbotchase.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunk;
import net.nextbotchase.game.ModeRules;

/** No mobs in Nextbot worlds: neither natural spawning nor animals placed during world generation. */
@Mixin(NaturalSpawner.class)
public abstract class NaturalSpawnerMixin {
	@Inject(method = "spawnForChunk", at = @At("HEAD"), cancellable = true)
	private static void nextbotchase$noNaturalSpawns(ServerLevel level, LevelChunk chunk, NaturalSpawner.SpawnState state,
			List<MobCategory> categories, CallbackInfo ci) {
		if (ModeRules.isServerEnabled()) {
			ci.cancel();
		}
	}

	@Inject(method = "spawnMobsForChunkGeneration", at = @At("HEAD"), cancellable = true)
	private static void nextbotchase$noWorldgenSpawns(ServerLevelAccessor level, Holder<Biome> biome, ChunkPos pos,
			RandomSource random, CallbackInfo ci) {
		if (ModeRules.isServerEnabled()) {
			ci.cancel();
		}
	}
}
