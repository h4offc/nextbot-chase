package net.nextbotchase.client.bots;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.nextbotchase.NextbotChase;
import net.nextbotchase.network.BotAssetPayload;
import net.nextbotchase.network.BotListPayload;

/**
 * The nextbots of the server we're playing on: pictures (as textures) and sound files, received over the network.
 * Updated on the render thread; the sound loader reads it from a background thread.
 */
public final class ClientBots {
	public static final class Bot {
		public final String id;
		public final String name;
		public final float size;
		private final ByteArrayOutputStream[] parts = new ByteArrayOutputStream[3];
		private final int[] nextPart = new int[3];
		@Nullable
		public volatile BotTextures textures;
		@Nullable
		public volatile byte[] chaseSound;
		@Nullable
		public volatile byte[] caughtSound;

		Bot(BotListPayload.Entry entry) {
			this.id = entry.id();
			this.name = entry.name();
			this.size = entry.size();
		}
	}

	/** Replaced as a whole (never changed in place), so other threads always see a complete list. */
	private static volatile Map<String, Bot> bots = Map.of();
	/** The server's list version; asset pieces from an older list are ignored. */
	private static int serverVersion = -1;
	/**
	 * Goes up with every list we receive, from any server. Texture and sound names include it, so a nextbot from
	 * another server (or from before a reload) can never be mixed up with the current one.
	 */
	private static volatile int generation;

	private ClientBots() {
	}

	public static void onList(BotListPayload payload) {
		clear();
		Map<String, Bot> map = new LinkedHashMap<>();
		for (BotListPayload.Entry entry : payload.bots()) {
			map.put(entry.id(), new Bot(entry));
		}
		serverVersion = payload.version();
		bots = Collections.unmodifiableMap(map);
	}

	public static void onAsset(BotAssetPayload payload) {
		Bot bot = bots.get(payload.id());
		if (bot == null || payload.version() != serverVersion || payload.kind() < 0 || payload.kind() > 2) {
			return;
		}
		int kind = payload.kind();
		if (payload.part() == 0) {
			bot.parts[kind] = new ByteArrayOutputStream();
			bot.nextPart[kind] = 0;
		}
		if (bot.parts[kind] == null || payload.part() != bot.nextPart[kind]) {
			return; // out of order, ignore
		}
		bot.parts[kind].writeBytes(payload.data());
		bot.nextPart[kind]++;
		if (bot.nextPart[kind] < payload.totalParts()) {
			return;
		}

		byte[] data = bot.parts[kind].toByteArray();
		bot.parts[kind] = null;
		switch (kind) {
			case BotAssetPayload.IMAGE -> loadPicture(bot, data);
			case BotAssetPayload.CHASE_SOUND -> bot.chaseSound = data;
			case BotAssetPayload.CAUGHT_SOUND -> bot.caughtSound = data;
			default -> {
			}
		}
	}

	/** Decodes the picture in the background (big GIFs take a moment) and puts it on the GPU when done. */
	private static void loadPicture(Bot bot, byte[] data) {
		int gen = generation;
		CompletableFuture.supplyAsync(() -> {
			try {
				return BotTextures.decode(data);
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		}, Util.backgroundExecutor()).whenCompleteAsync((decoded, error) -> {
			if (error != null) {
				NextbotChase.LOGGER.warn("Could not load the picture of nextbot {}", bot.id, error);
				return;
			}
			if (gen != generation || bots.get(bot.id) != bot) {
				decoded.close(); // left the server or the list changed meanwhile
				return;
			}
			BotTextures old = bot.textures;
			bot.textures = decoded.upload("bot/" + bot.id + "/g" + gen);
			if (old != null) {
				old.close();
			}
		}, Minecraft.getInstance());
	}

	/** The server's nextbots, in its order. */
	public static List<Bot> all() {
		return new ArrayList<>(bots.values());
	}

	@Nullable
	public static Bot get(String id) {
		return bots.get(id);
	}

	/** Render thread only. */
	public static void clear() {
		for (Bot bot : bots.values()) {
			BotTextures textures = bot.textures;
			bot.textures = null;
			if (textures != null) {
				textures.close();
			}
		}
		bots = Map.of();
		serverVersion = -1;
		generation++;
	}

	// ---------------------------------------------------------------- sounds as fake resources

	/** Sound location for a nextbot's custom sound, served by {@link #openSound}. */
	public static Identifier soundLocation(String botId, boolean chase) {
		return Identifier.fromNamespaceAndPath(BotTextures.NAMESPACE, "g" + generation + "/" + botId + "/" + (chase ? "chase" : "caught"));
	}

	/** Called by the sound loader (on a background thread) for files in our namespace: "sounds/g&lt;n&gt;/&lt;bot&gt;/chase.ogg". */
	@Nullable
	public static byte[] openSound(Identifier file) {
		String[] parts = file.getPath().split("/");
		if (parts.length != 4 || !parts[0].equals("sounds") || !parts[1].equals("g" + generation)) {
			return null;
		}
		Bot bot = bots.get(parts[2]);
		if (bot == null) {
			return null;
		}
		return switch (parts[3]) {
			case "chase.ogg" -> bot.chaseSound;
			case "caught.ogg" -> bot.caughtSound;
			default -> null;
		};
	}
}
