package net.nextbotchase.bots;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.security.MessageDigest;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

import org.jetbrains.annotations.Nullable;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import net.nextbotchase.NextbotChase;
import net.nextbotchase.config.NextbotConfig;

/**
 * Reads and writes nextbots on disk: config/nextbotchase/nextbots/&lt;id&gt;/ with bot.json, a picture
 * (.png or .gif) and optional chase / caught sounds (.ogg).
 */
public final class BotLibrary {
	public static final long MAX_IMAGE_BYTES = 8L * 1024 * 1024;
	public static final long MAX_SOUND_BYTES = 4L * 1024 * 1024;

	public enum SoundKind {
		CHASE("chase"), CAUGHT("caught");

		public final String fileStem;

		SoundKind(String fileStem) {
			this.fileStem = fileStem;
		}
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	/** The only built-in nextbot: a plain picture saying "test". No sounds. */
	public static final String DEFAULT_ID = "test";

	/**
	 * SHA-256 of the files that older versions installed (Grin, Stare, Smile and their sounds).
	 * Untouched copies of them are removed once; anything the player changed is kept.
	 */
	private static final Set<String> OLD_DEFAULT_IMAGES = Set.of(
			"d3a1285fd9857d4ffaeb186be4fe882068e35725a81a7454d62f9cc98663ca5c",
			"800e07994b4cc8df941509925811d56fac60af29a10c6ecae6ee459969ac492d",
			"e7947e98d51fdbd96f2ed1162600a98bb7e80a3710ecb56066e0569937a1dcfb");
	private static final Set<String> OLD_DEFAULT_SOUNDS = Set.of(
			"6d67b69a3922a4c3108c40aa494afe1a7cd7d3727d66340ad42596b9d29ed37a",
			"9f1909f9c4afe23f971e1c4c02b14b29830cad79b329d12790b493def8d58ca2");

	private BotLibrary() {
	}

	public static Path botsDir() {
		return NextbotConfig.dir().resolve("nextbots");
	}

	public static Path folder(BotDefinition def) {
		return botsDir().resolve(def.id);
	}

	/** All nextbots on disk. Installs the built-in ones the first time. */
	public static synchronized List<BotDefinition> loadAll() {
		Path dir = botsDir();
		if (!Files.isDirectory(dir)) {
			installDefaults();
		}
		removeOldDefaults();
		List<BotDefinition> result = new ArrayList<>();
		try (Stream<Path> folders = Files.list(dir)) {
			for (Path folder : folders.sorted().toList()) {
				BotDefinition def = read(folder);
				if (def != null) {
					result.add(def);
				}
			}
		} catch (IOException e) {
			NextbotChase.LOGGER.error("Could not list nextbots in {}", dir, e);
		}
		return result;
	}

	@Nullable
	private static BotDefinition read(Path folder) {
		Path json = folder.resolve("bot.json");
		if (!Files.isRegularFile(json)) {
			return null;
		}
		try (Reader reader = Files.newBufferedReader(json)) {
			BotDefinition def = GSON.fromJson(reader, BotDefinition.class);
			if (def != null) {
				// File names must point inside the nextbot's own folder.
				def.image = plainFileName(def.image);
				def.chaseSound = plainFileName(def.chaseSound);
				def.caughtSound = plainFileName(def.caughtSound);
			}
			if (def == null || def.image == null || !Files.isRegularFile(folder.resolve(def.image))) {
				NextbotChase.LOGGER.warn("Skipping nextbot {}: missing picture", folder.getFileName());
				return null;
			}
			def.id = folder.getFileName().toString();
			if (!isValidId(def.id)) {
				NextbotChase.LOGGER.warn("Skipping nextbot folder '{}': use only a-z, 0-9, _ and -", def.id);
				return null;
			}
			if (def.chaseSound != null && !Files.isRegularFile(folder.resolve(def.chaseSound))) {
				def.chaseSound = null;
			}
			if (def.caughtSound != null && !Files.isRegularFile(folder.resolve(def.caughtSound))) {
				def.caughtSound = null;
			}
			def.speed = Math.max(0.25, Math.min(4.0, def.speed));
			def.size = Math.max(0.5, Math.min(8.0, def.size));
			return def;
		} catch (Exception e) {
			NextbotChase.LOGGER.warn("Could not read nextbot {}", folder, e);
			return null;
		}
	}

	public static synchronized void save(BotDefinition def) throws IOException {
		Path folder = folder(def);
		Files.createDirectories(folder);
		try (Writer writer = Files.newBufferedWriter(folder.resolve("bot.json"))) {
			GSON.toJson(def, writer);
		}
	}

	/** Makes a new nextbot from a picture file. */
	public static synchronized BotDefinition create(Path imageFile) throws IOException {
		checkImage(imageFile);
		String baseName = stripExtension(imageFile.getFileName().toString());
		BotDefinition def = new BotDefinition();
		def.name = baseName.isBlank() ? "Nextbot" : baseName;
		def.id = uniqueId(slug(baseName));
		Files.createDirectories(folder(def));
		setImage(def, imageFile);
		return def;
	}

	public static synchronized void setImage(BotDefinition def, Path imageFile) throws IOException {
		checkImage(imageFile);
		Path folder = folder(def);
		String newName = "image" + extension(imageFile);
		Files.copy(imageFile, folder.resolve(newName + ".tmp"), StandardCopyOption.REPLACE_EXISTING);
		if (def.image != null && !def.image.equals(newName)) {
			Files.deleteIfExists(folder.resolve(def.image));
		}
		Files.move(folder.resolve(newName + ".tmp"), folder.resolve(newName), StandardCopyOption.REPLACE_EXISTING);
		def.image = newName;
		save(def);
	}

	public static synchronized void setSound(BotDefinition def, SoundKind kind, @Nullable Path soundFile) throws IOException {
		Path folder = folder(def);
		String current = kind == SoundKind.CHASE ? def.chaseSound : def.caughtSound;
		String newName = null;
		Path temp = null;
		if (soundFile != null) {
			checkSound(soundFile);
			newName = kind.fileStem + ".ogg";
			// Copy first: the chosen file might be the one we're about to replace.
			temp = folder.resolve(newName + ".tmp");
			Files.copy(soundFile, temp, StandardCopyOption.REPLACE_EXISTING);
		}
		if (current != null) {
			Files.deleteIfExists(folder.resolve(current));
		}
		if (temp != null) {
			Files.move(temp, folder.resolve(newName), StandardCopyOption.REPLACE_EXISTING);
		}
		if (kind == SoundKind.CHASE) {
			def.chaseSound = newName;
		} else {
			def.caughtSound = newName;
		}
		save(def);
	}

	public static synchronized void delete(BotDefinition def) throws IOException {
		Path folder = folder(def);
		if (!Files.isDirectory(folder) || !folder.startsWith(botsDir())) {
			return;
		}
		try (Stream<Path> files = Files.walk(folder)) {
			for (Path p : files.sorted(Comparator.reverseOrder()).toList()) {
				Files.deleteIfExists(p);
			}
		}
	}

	/** Puts the built-in "test" nextbot (back) into the folder. */
	public static synchronized void installDefaults() {
		try {
			BotDefinition def = new BotDefinition();
			def.id = DEFAULT_ID;
			def.name = "Test";
			Path folder = folder(def);
			Files.createDirectories(folder);
			copyResource("/assets/nextbotchase/textures/entity/nextbot/test.png", folder.resolve("image.png"));
			def.image = "image.png";
			save(def);
		} catch (IOException e) {
			NextbotChase.LOGGER.error("Could not install the default nextbot", e);
		}
	}

	/** Older versions came with Grin, Stare, Smile and default sounds. Remove the copies nobody changed. */
	private static void removeOldDefaults() {
		Path marker = NextbotConfig.dir().resolve(".old-defaults-removed");
		if (Files.exists(marker)) {
			return;
		}
		try (Stream<Path> folders = Files.list(botsDir())) {
			for (Path folder : folders.toList()) {
				BotDefinition def = read(folder);
				if (def == null) {
					continue;
				}
				boolean oldImage = OLD_DEFAULT_IMAGES.contains(sha256(folder.resolve(def.image)));
				boolean oldChase = def.chaseSound != null && OLD_DEFAULT_SOUNDS.contains(sha256(folder.resolve(def.chaseSound)));
				boolean oldCaught = def.caughtSound != null && OLD_DEFAULT_SOUNDS.contains(sha256(folder.resolve(def.caughtSound)));
				boolean customChase = def.chaseSound != null && !oldChase;
				boolean customCaught = def.caughtSound != null && !oldCaught;
				if (oldImage && !customChase && !customCaught) {
					delete(def);
					NextbotChase.LOGGER.info("Removed old built-in nextbot {}", def.id);
					continue;
				}
				if (oldChase) {
					setSound(def, SoundKind.CHASE, null);
				}
				if (oldCaught) {
					setSound(def, SoundKind.CAUGHT, null);
				}
			}
			boolean empty;
			try (Stream<Path> left = Files.list(botsDir())) {
				empty = left.findAny().isEmpty();
			}
			if (empty) {
				installDefaults();
			}
			Files.writeString(marker, "Old built-in nextbots were cleaned up. Delete this file to run the cleanup again.");
		} catch (IOException e) {
			NextbotChase.LOGGER.warn("Could not clean up old built-in nextbots", e);
		}
	}

	private static String sha256(Path file) {
		try {
			byte[] hash = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file));
			return HexFormat.of().formatHex(hash);
		} catch (Exception e) {
			return "";
		}
	}

	private static void copyResource(String resource, Path target) throws IOException {
		try (InputStream in = BotLibrary.class.getResourceAsStream(resource)) {
			if (in == null) {
				throw new IOException("Missing resource " + resource);
			}
			Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	@Nullable
	public static byte[] readFile(BotDefinition def, @Nullable String fileName) {
		if (fileName == null) {
			return null;
		}
		try {
			return Files.readAllBytes(folder(def).resolve(fileName));
		} catch (IOException e) {
			NextbotChase.LOGGER.warn("Could not read {} of nextbot {}", fileName, def.id, e);
			return null;
		}
	}

	// ---------------------------------------------------------------- checks / names

	public static boolean isImageFile(Path file) {
		String ext = extension(file);
		return ext.equals(".png") || ext.equals(".gif");
	}

	public static boolean isSoundFile(Path file) {
		return extension(file).equals(".ogg");
	}

	private static void checkImage(Path file) throws IOException {
		if (!isImageFile(file)) {
			throw new IOException("Pictures must be .png or .gif");
		}
		if (Files.size(file) > MAX_IMAGE_BYTES) {
			throw new IOException("Picture is too big (max 8 MB)");
		}
	}

	private static void checkSound(Path file) throws IOException {
		if (!isSoundFile(file)) {
			throw new IOException("Sounds must be .ogg files");
		}
		if (Files.size(file) > MAX_SOUND_BYTES) {
			throw new IOException("Sound is too big (max 4 MB)");
		}
	}

	/** The name itself if it's a plain file name (no folders, no ".."), otherwise null. */
	@Nullable
	private static String plainFileName(@Nullable String name) {
		if (name == null || name.isBlank() || name.contains("/") || name.contains("\\") || name.contains("..")
				|| name.contains(":")) {
			return null;
		}
		return name;
	}

	public static boolean isValidId(String id) {
		return id.matches("[a-z0-9_-]{1,64}");
	}

	private static String uniqueId(String base) {
		String id = base;
		int n = 2;
		while (Files.exists(botsDir().resolve(id))) {
			id = base + "_" + n++;
		}
		return id;
	}

	private static String slug(String name) {
		String s = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]+", "_").replaceAll("^_+|_+$", "");
		if (s.length() > 40) {
			s = s.substring(0, 40);
		}
		return s.isEmpty() ? "nextbot" : s;
	}

	private static String extension(Path file) {
		String name = file.getFileName().toString();
		int dot = name.lastIndexOf('.');
		return dot < 0 ? "" : name.substring(dot).toLowerCase(Locale.ROOT);
	}

	private static String stripExtension(String name) {
		int dot = name.lastIndexOf('.');
		return dot < 0 ? name : name.substring(0, dot);
	}
}
