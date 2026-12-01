package net.nextbotchase.world;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.nextbotchase.NextbotChase;

/** The Megastructure dimension: registered here, defined in data/nextbotchase/dimension/megastructure.json. */
public final class ModWorldgen {
	public static final ResourceKey<Level> MEGASTRUCTURE =
			ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath(NextbotChase.MOD_ID, "megastructure"));

	private ModWorldgen() {
	}

	public static void register() {
		Registry.register(BuiltInRegistries.CHUNK_GENERATOR, Identifier.fromNamespaceAndPath(NextbotChase.MOD_ID, "megastructure"),
				MegastructureGenerator.CODEC);
		// The layout comes from the world seed, so every world has its own megastructure.
		ServerLifecycleEvents.SERVER_STARTING.register(server ->
				MegastructureGenerator.worldSeed = server.getWorldData().worldGenOptions().seed());
	}
}
