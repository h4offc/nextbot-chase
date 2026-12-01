package net.nextbotchase.bots;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.nextbotchase.NextbotChase;
import net.nextbotchase.network.BotAssetPayload;
import net.nextbotchase.network.BotListPayload;

/**
 * The nextbots the running server uses, loaded from disk. Their pictures and sounds are sent to
 * every client, so players on a server don't need the files themselves.
 */
public final class BotRegistry {
	/** Used if every nextbot was deleted or disabled. Clients draw it with the mod's built-in "test" picture. */
	public static final String FALLBACK_ID = BotLibrary.DEFAULT_ID;
	private static final int CHUNK_SIZE = 256 * 1024;

	public record LoadedBot(BotDefinition def, byte[] image, @Nullable byte[] chase, @Nullable byte[] caught) {
	}

	private static final Map<String, LoadedBot> BOTS = new LinkedHashMap<>();
	private static int version;

	private BotRegistry() {
	}

	public static synchronized void reload() {
		BOTS.clear();
		version++;
		for (BotDefinition def : BotLibrary.loadAll()) {
			byte[] image = BotLibrary.readFile(def, def.image);
			if (image == null) {
				continue;
			}
			BOTS.put(def.id, new LoadedBot(def, image, BotLibrary.readFile(def, def.chaseSound),
					BotLibrary.readFile(def, def.caughtSound)));
		}
		NextbotChase.LOGGER.info("Loaded {} nextbot(s)", BOTS.size());
	}

	@Nullable
	public static synchronized LoadedBot get(String id) {
		return BOTS.get(id);
	}

	public static synchronized List<String> enabledIds() {
		List<String> ids = new ArrayList<>();
		for (LoadedBot bot : BOTS.values()) {
			if (bot.def().enabled) {
				ids.add(bot.def().id);
			}
		}
		return ids;
	}

	public static synchronized List<String> allIds() {
		return new ArrayList<>(BOTS.keySet());
	}

	public static String randomEnabled(RandomSource random) {
		List<String> ids = enabledIds();
		return ids.isEmpty() ? FALLBACK_ID : ids.get(random.nextInt(ids.size()));
	}

	public static double speedMultiplier(String id) {
		LoadedBot bot = get(id);
		return bot == null ? 1.0 : bot.def().speed;
	}

	public static float size(String id) {
		LoadedBot bot = get(id);
		return bot == null ? 2.2f : (float) bot.def().size;
	}

	public static String displayName(String id) {
		LoadedBot bot = get(id);
		return bot == null ? "Nextbot" : bot.def().name;
	}

	// ---------------------------------------------------------------- sending to clients

	public static void syncAll(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			syncTo(player);
		}
	}

	public static synchronized void syncTo(ServerPlayer player) {
		if (!ServerPlayNetworking.canSend(player, BotListPayload.TYPE)) {
			return;
		}
		List<BotListPayload.Entry> entries = new ArrayList<>();
		for (LoadedBot bot : BOTS.values()) {
			BotDefinition def = bot.def();
			entries.add(new BotListPayload.Entry(def.id, def.name, (float) def.size, def.isGif(),
					bot.chase() != null, bot.caught() != null));
		}
		ServerPlayNetworking.send(player, new BotListPayload(version, entries));
		for (LoadedBot bot : BOTS.values()) {
			sendChunks(player, bot.def().id, BotAssetPayload.IMAGE, bot.image());
			if (bot.chase() != null) {
				sendChunks(player, bot.def().id, BotAssetPayload.CHASE_SOUND, bot.chase());
			}
			if (bot.caught() != null) {
				sendChunks(player, bot.def().id, BotAssetPayload.CAUGHT_SOUND, bot.caught());
			}
		}
	}

	private static void sendChunks(ServerPlayer player, String id, int kind, byte[] data) {
		int parts = Math.max(1, (data.length + CHUNK_SIZE - 1) / CHUNK_SIZE);
		for (int i = 0; i < parts; i++) {
			int from = i * CHUNK_SIZE;
			int to = Math.min(data.length, from + CHUNK_SIZE);
			byte[] part = java.util.Arrays.copyOfRange(data, from, to);
			ServerPlayNetworking.send(player, new BotAssetPayload(version, id, kind, i, parts, part));
		}
	}
}
