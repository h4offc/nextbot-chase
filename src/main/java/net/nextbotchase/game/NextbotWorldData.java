package net.nextbotchase.game;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Per-world save data: whether this world is a Nextbot world. */
public class NextbotWorldData extends SavedData {
	public static final Codec<NextbotWorldData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.BOOL.optionalFieldOf("enabled", false).forGetter(data -> data.enabled),
			Codec.BOOL.optionalFieldOf("decided", false).forGetter(data -> data.decided),
			UUIDUtil.CODEC.listOf().optionalFieldOf("restore_on_join", List.of())
					.forGetter(data -> List.copyOf(data.restoreOnJoin))
	).apply(instance, NextbotWorldData::new));

	public static final SavedDataType<NextbotWorldData> TYPE =
			new SavedDataType<>("nextbotchase_world", NextbotWorldData::new, CODEC, null);

	private boolean enabled;
	/** Whether the game mode was fixed when the world was created. */
	private boolean decided;
	/** Players who were caught (spectating) when they left or the server stopped; they get un-spectated on join. */
	private final Set<UUID> restoreOnJoin = new HashSet<>();

	public NextbotWorldData() {
		this(false, false, List.of());
	}

	private NextbotWorldData(boolean enabled, boolean decided, List<UUID> restoreOnJoin) {
		this.enabled = enabled;
		this.decided = decided;
		this.restoreOnJoin.addAll(restoreOnJoin);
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
