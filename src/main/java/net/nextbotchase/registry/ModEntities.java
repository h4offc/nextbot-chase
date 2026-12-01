package net.nextbotchase.registry;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.nextbotchase.NextbotChase;
import net.nextbotchase.entity.NextbotEntity;

public final class ModEntities {
	private static final ResourceKey<EntityType<?>> NEXTBOT_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(NextbotChase.MOD_ID, "nextbot"));

	public static final EntityType<NextbotEntity> NEXTBOT = Registry.register(
			BuiltInRegistries.ENTITY_TYPE,
			NEXTBOT_KEY,
			EntityType.Builder.of(NextbotEntity::new, MobCategory.MISC)
					.sized(1.1f, 2.2f)
					.eyeHeight(1.6f)
					.clientTrackingRange(16)
					.updateInterval(1)
					.build(NEXTBOT_KEY));

	private ModEntities() {
	}

	public static void register() {
		FabricDefaultAttributeRegistry.register(NEXTBOT, NextbotEntity.createAttributes());
	}
}
