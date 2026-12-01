package net.nextbotchase.client.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;

import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import net.minecraft.client.Minecraft;
import net.nextbotchase.NextbotChase;

/** Opens the operating system's "Open file" dialog without freezing the game. */
public final class FilePicker {
	private static volatile boolean open;

	private FilePicker() {
	}

	public static void pickImage(Consumer<Path> onPicked) {
		pick("Choose a nextbot picture", new String[] {"*.png", "*.gif"}, "Pictures (*.png, *.gif)", onPicked);
	}

	public static void pickSound(Consumer<Path> onPicked) {
		pick("Choose a sound", new String[] {"*.ogg"}, "Ogg Vorbis sounds (*.ogg)", onPicked);
	}

	private static void pick(String title, String[] patterns, String description, Consumer<Path> onPicked) {
		if (open) {
			return;
		}
		open = true;
		Thread thread = new Thread(() -> {
			String result = null;
			try (MemoryStack stack = MemoryStack.stackPush()) {
				PointerBuffer filters = stack.mallocPointer(patterns.length);
				for (String pattern : patterns) {
					filters.put(stack.UTF8(pattern));
				}
				filters.flip();
				result = TinyFileDialogs.tinyfd_openFileDialog(title, null, filters, description, false);
			} catch (Throwable t) {
				NextbotChase.LOGGER.error("File dialog failed", t);
			} finally {
				open = false;
			}
			if (result != null) {
				Path path = Path.of(result);
				if (Files.isRegularFile(path)) {
					Minecraft.getInstance().execute(() -> onPicked.accept(path));
				}
			}
		}, "Nextbot file picker");
		thread.setDaemon(true);
		thread.start();
	}
}
