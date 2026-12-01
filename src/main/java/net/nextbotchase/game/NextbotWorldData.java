package net.nextbotchase.game;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.LevelData;

/** Per-world save data: whether this world is a Nextbot world, and where its normal-terrain spawn was. */
public class NextbotWorldData extends SavedData {
	public static final Codec<NextbotWorldData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.BOOL.optionalFieldOf("enabled", false).forGetter(data -> data.enabled),
			Codec.BOOL.optionalFieldOf("decided", false).forGetter(data -> data.decided),
			UUIDUtil.CODEC.listOf().optionalFieldOf("restore_on_join", List.of())
					.forGetter(data -> List.copyOf(data.restoreOnJoin)),
			LevelData.RespawnData.CODEC.optionalFieldOf("terrain_spawn").forGetter(data -> data.terrainSpawn)
	).apply(instance, NextbotWorldData::new));

	public static final SavedDataType<NextbotWorldData> TYPE =
			new SavedDataType<>("nextbotchase_world", NextbotWorldData::new, CODEC, null);

	private boolean enabled;
	/** Whether the game mode was fixed when the world was created. */
	private boolean decided;
	/** Players who were spectating because of a round when they left; they get un-spectated on join. */
	private final Set<UUID> restoreOnJoin = new HashSet<>();
	/** The world spawn before /nextbot map megastructure moved it, so /nextbot map overworld can go back. */
	private Optional<LevelData.RespawnData> terrainSpawn;

	public NextbotWorldData() {
		this(false, false, List.of(), Optional.empty());
	}

	private NextbotWorldData(boolean enabled, boolean decided, List<UUID> restoreOnJoin,
			Optional<LevelData.RespawnData> terrainSpawn) {
		this.enabled = enabled;
		this.decided = decided;
		this.restoreOnJoin.addAll(restoreOnJoin);
		this.terrainSpawn = terrainSpawn;
	}

	public void markForRestore(UUID player) {
		if (this.restoreOnJoin.add(player)) {
			this.setDirty();
		}
	}

	/** @return true if the player was waiting to be restored */
	public boolean takeRestore(UUID player) {
		if (this.restoreOnJoin.remove(player)) {
			this.setDirty();
			return true;
		}
		return false;
	}

	public Optional<LevelData.RespawnData> terrainSpawn() {
		return this.terrainSpawn;
	}

	public void setTerrainSpawn(LevelData.RespawnData spawn) {
		this.terrainSpawn = Optional.of(spawn);
		this.setDirty();
	}

	public static NextbotWorldData get(MinecraftServer server) {
		return get(server.overworld());
	}

	public static NextbotWorldData get(ServerLevel overworld) {
		return overworld.getDataStorage().computeIfAbsent(TYPE);
	}

	public boolean isEnabled() {
		return enabled;
	}

	public boolean isDecided() {
		return decided;
	}

	/** Fixes the game mode of a brand-new world. Can only happen once. */
	public void decide(boolean enabled) {
		if (!this.decided) {
			this.decided = true;
			this.enabled = enabled;
			this.setDirty();
		}
	}
}
