package net.nextbotchase.game;

import java.util.Set;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelData;
import net.nextbotchase.world.MegastructureGenerator;
import net.nextbotchase.world.ModWorldgen;

/**
 * One spawn point for everyone: the world spawn (set with /setworldspawn, or moved by /nextbot map). New players,
 * respawns and everyone at the end of a round go there.
 */
public final class Spawns {
	private Spawns() {
	}

	/** Puts a player on the world spawn, standing on solid ground. */
	public static void sendToSpawn(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		LevelData.RespawnData spawn = server.getRespawnData();
		ServerLevel level = server.getLevel(spawn.globalPos().dimension());
		if (level == null) {
			level = server.overworld();
		}
		BlockPos pos = safeSpot(level, spawn.globalPos().pos());
		player.teleportTo(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, Set.<Relative>of(), spawn.yaw(), spawn.pitch(), true);
		player.fallDistance = 0;
		player.setDeltaMovement(0, 0, 0);
	}

	/** The spawn spot, moved up out of any blocks (and down onto the ground if it's in the air). */
	private static BlockPos safeSpot(ServerLevel level, BlockPos pos) {
		level.getChunk(pos); // make sure it's loaded and generated
		BlockPos.MutableBlockPos p = pos.mutable();
		while (!free(level, p) && p.getY() < level.getMaxY() - 2) {
			p.move(0, 1, 0);
		}
		while (free(level, p.below()) && p.getY() > level.getMinY() + 1) {
			p.move(0, -1, 0);
		}
		return p.immutable();
	}

	private static boolean free(ServerLevel level, BlockPos feet) {
		return level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
				&& level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty();
	}

	/** Whether the world spawn is in the Megastructure. */
	public static boolean inMegastructure(MinecraftServer server) {
		return server.getRespawnData().globalPos().dimension() == ModWorldgen.MEGASTRUCTURE;
	}

	/**
	 * /nextbot map: moves the world spawn (and everyone) into the Megastructure or back to the Overworld.
	 *
	 * @return an error, or null when done
	 */
	@Nullable
	public static Component switchMap(MinecraftServer server, boolean megastructure) {
		if (ChaseGame.get().phase() != RoundPhase.LOBBY) {
			return Component.translatable("nextbotchase.error.map_during_round");
		}
		NextbotWorldData data = NextbotWorldData.get(server);
		LevelData.RespawnData current = server.getRespawnData();
		if (megastructure) {
			ServerLevel mega = server.getLevel(ModWorldgen.MEGASTRUCTURE);
			if (mega == null) {
				return Component.literal("The Megastructure dimension is missing.");
			}
			if (!inMegastructure(server)) {
				data.setTerrainSpawn(current);
			}
			BlockPos spawn = MegastructureGenerator.spawnPos();
			keepLoaded(server);
			server.setRespawnData(LevelData.RespawnData.of(ModWorldgen.MEGASTRUCTURE, spawn, 0, 0));
		} else if (inMegastructure(server)) {
			LevelData.RespawnData back = data.terrainSpawn().orElseGet(() -> {
				ServerLevel overworld = server.overworld();
				int y = overworld.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
				return LevelData.RespawnData.of(Level.OVERWORLD, new BlockPos(0, y, 0), 0, 0);
			});
			server.setRespawnData(back);
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			sendToSpawn(player);
		}
		return null;
	}

	/**
	 * Keeps the Megastructure's spawn hall loaded, like the normal spawn area. (Spawn placement looks for the floor
	 * and would sink to the bottom of an unloaded chunk.) Called when the world spawn is or goes there.
	 */
	public static void keepLoaded(MinecraftServer server) {
		ServerLevel mega = server.getLevel(ModWorldgen.MEGASTRUCTURE);
		if (mega != null) {
			BlockPos spawn = MegastructureGenerator.spawnPos();
			mega.setChunkForced(spawn.getX() >> 4, spawn.getZ() >> 4, true);
		}
	}
}
