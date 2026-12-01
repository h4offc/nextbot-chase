package net.nextbotchase.config;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.Mth;
import net.nextbotchase.NextbotChase;
import net.nextbotchase.game.ChaseMode;
import net.nextbotchase.game.MovementMode;

/**
 * Settings stored in config/nextbotchase/settings.json.
 * In singleplayer the menu edits these directly; on a server, the server's file is used.
 */
public final class NextbotConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static NextbotConfig instance;

	/** Nextbot speed in blocks per second. Sprinting is about 5.6, sprint-jumping about 7. */
	public double botSpeed = 6.8;
	public int roundSeconds = 180;
	public int headStartSeconds = 10;
	public int startBots = 1;
	public int maxBots = 6;
	public int botIntervalSeconds = 30;
	/** Red screen edges and a little camera shake when a nextbot gets close. */
	public boolean proximityEffects = true;
	/** How players move: "full" (bunny hopping), "lite" or "off" (plain Minecraft). */
	public String movement = MovementMode.FULL.id();
	/** What /nextbot start plays without a mode: "survive" or "escape". */
	public String mode = ChaseMode.SURVIVE.id();
	/** Escape: how many keys there are to find. */
	public int escapeKeys = 6;

	/** The settings as one value, as sent between server and clients. Everyone on a server uses the server's. */
	public record Values(double botSpeed, int roundSeconds, int headStartSeconds, int startBots, int maxBots,
			int botIntervalSeconds, boolean proximityEffects, MovementMode movement, ChaseMode mode, int escapeKeys) {
		public Values clamped() {
			int max = Mth.clamp(maxBots, 1, 30);
			return new Values(Mth.clamp(botSpeed, 2.0, 20.0), Mth.clamp(roundSeconds, 20, 3600),
					Mth.clamp(headStartSeconds, 0, 60), Mth.clamp(startBots, 1, max), max,
					Mth.clamp(botIntervalSeconds, 5, 600), proximityEffects, movement == null ? MovementMode.FULL : movement,
					mode == null || !mode.isImplemented() ? ChaseMode.SURVIVE : mode, Mth.clamp(escapeKeys, 1, 20));
		}
	}

	public synchronized Values values() {
		ChaseMode m = ChaseMode.byId(mode);
		return new Values(botSpeed, roundSeconds, headStartSeconds, startBots, maxBots, botIntervalSeconds,
				proximityEffects, MovementMode.byId(movement), m == null ? ChaseMode.SURVIVE : m, escapeKeys);
	}

	public synchronized void apply(Values v) {
		Values c = v.clamped();
		botSpeed = c.botSpeed();
		roundSeconds = c.roundSeconds();
		headStartSeconds = c.headStartSeconds();
		startBots = c.startBots();
		maxBots = c.maxBots();
		botIntervalSeconds = c.botIntervalSeconds();
		proximityEffects = c.proximityEffects();
		movement = c.movement().id();
		mode = c.mode().id();
		escapeKeys = c.escapeKeys();
	}

	/** Re-reads settings.json (after someone edited the file by hand). */
	public static synchronized void reload() {
		instance = load();
	}

	public static Path dir() {
		return FabricLoader.getInstance().getConfigDir().resolve(NextbotChase.MOD_ID);
	}

	private static Path file() {
		return dir().resolve("settings.json");
	}

	public static synchronized NextbotConfig get() {
		if (instance == null) {
			instance = load();
		}
		return instance;
	}

	private static NextbotConfig load() {
		Path file = file();
		if (Files.isRegularFile(file)) {
			try (Reader reader = Files.newBufferedReader(file)) {
				NextbotConfig config = GSON.fromJson(reader, NextbotConfig.class);
				if (config != null) {
					config.clamp();
					return config;
				}
			} catch (Exception e) {
				NextbotChase.LOGGER.warn("Could not read {}, using defaults", file, e);
			}
		}
		NextbotConfig config = new NextbotConfig();
		config.save();
		return config;
	}

	public synchronized void save() {
		this.clamp();
		try {
			Files.createDirectories(dir());
			try (Writer writer = Files.newBufferedWriter(file())) {
				GSON.toJson(this, writer);
			}
		} catch (IOException e) {
			NextbotChase.LOGGER.error("Could not save Nextbot settings", e);
		}
	}

	private void clamp() {
		botSpeed = Mth.clamp(botSpeed, 2.0, 20.0);
		roundSeconds = Mth.clamp(roundSeconds, 20, 3600);
		headStartSeconds = Mth.clamp(headStartSeconds, 0, 60);
		maxBots = Mth.clamp(maxBots, 1, 30);
		startBots = Mth.clamp(startBots, 1, maxBots);
		botIntervalSeconds = Mth.clamp(botIntervalSeconds, 5, 600);
		movement = MovementMode.byId(movement == null ? "" : movement).id();
		ChaseMode m = ChaseMode.byId(mode == null ? "" : mode);
		mode = (m == null || !m.isImplemented() ? ChaseMode.SURVIVE : m).id();
		escapeKeys = Mth.clamp(escapeKeys, 1, 20);
	}
}
