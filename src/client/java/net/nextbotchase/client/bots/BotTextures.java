package net.nextbotchase.client.bots;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

/**
 * A nextbot picture uploaded to the GPU: one texture for a PNG, one per frame for a GIF.
 * {@link #decode} can run on any thread; {@link Decoded#upload} and {@link #close} must run on the render thread.
 */
public final class BotTextures implements AutoCloseable {
	public static final String NAMESPACE = "nextbotchase_custom";
	/** The mod's built-in "test" picture, shown until a nextbot's own picture is ready. */
	public static final Identifier PLACEHOLDER =
			Identifier.fromNamespaceAndPath("nextbotchase", "textures/entity/nextbot/test.png");
	private static final int MAX_FRAMES = 120;
	/** Longest side of a PNG picture; bigger ones are scaled down. */
	private static final int MAX_PNG_SIDE = 1024;
	/** Longest side of a GIF frame. */
	private static final int MAX_GIF_SIDE = 512;
	/** All frames of one GIF together (about 64 MB of texture memory). */
	private static final long GIF_PIXEL_BUDGET = 16L * 1024 * 1024;

	private final List<Identifier> frames = new ArrayList<>();
	private final int[] frameEnds; // cumulative end time of each frame in ms
	private final int totalMs;
	private final int width;
	private final int height;

	private BotTextures(List<Identifier> frames, int[] delays, int width, int height) {
		this.frames.addAll(frames);
		this.frameEnds = new int[delays.length];
		int t = 0;
		for (int i = 0; i < delays.length; i++) {
			t += Math.max(20, delays[i]);
			this.frameEnds[i] = t;
		}
		this.totalMs = Math.max(1, t);
		this.width = width;
		this.height = height;
	}

	/** A decoded picture that isn't on the GPU yet. */
	public static final class Decoded implements AutoCloseable {
		private final List<NativeImage> images;
		private final int[] delays;

		private Decoded(List<NativeImage> images, int[] delays) {
			this.images = images;
			this.delays = delays;
		}

		/**
		 * Puts the frames on the GPU. Render thread only. The images belong to the textures afterwards.
		 *
		 * @param pathPrefix unique texture path, e.g. "bot/grin/g3"
		 */
		public BotTextures upload(String pathPrefix) {
			List<Identifier> ids = new ArrayList<>();
			int width = this.images.get(0).getWidth();
			int height = this.images.get(0).getHeight();
			for (int i = 0; i < this.images.size(); i++) {
				Identifier id = Identifier.fromNamespaceAndPath(NAMESPACE, pathPrefix + "/frame_" + i);
				Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(id::toString, this.images.get(i)));
				ids.add(id);
			}
			this.images.clear();
			return new BotTextures(ids, this.delays, width, height);
		}

		/** Frees the images if they were never uploaded. */
		@Override
		public void close() {
			this.images.forEach(NativeImage::close);
			this.images.clear();
		}
	}

	/** Reads a PNG or GIF into images, scaled down if needed. Safe to call off the render thread. */
	public static Decoded decode(byte[] imageBytes) throws IOException {
		List<NativeImage> images = new ArrayList<>();
		int[] delays;
		try {
			if (GifDecoder.isGif(imageBytes)) {
				GifDecoder.Result gif = GifDecoder.decode(imageBytes, MAX_FRAMES, MAX_GIF_SIDE, GIF_PIXEL_BUDGET);
				int w = gif.width();
				int h = gif.height();
				delays = new int[gif.frames().size()];
				for (int f = 0; f < gif.frames().size(); f++) {
					GifDecoder.Frame frame = gif.frames().get(f);
					NativeImage image = new NativeImage(w, h, false);
					images.add(image);
					int[] argb = frame.argb();
					for (int y = 0; y < h; y++) {
						for (int x = 0; x < w; x++) {
							image.setPixel(x, y, argb[y * w + x]);
						}
					}
					delays[f] = frame.delayMs();
				}
			} else {
				NativeImage image = NativeImage.read(imageBytes);
				int longest = Math.max(image.getWidth(), image.getHeight());
				if (longest > MAX_PNG_SIDE) {
					double scale = MAX_PNG_SIDE / (double) longest;
					NativeImage scaled = new NativeImage(Math.max(1, (int) (image.getWidth() * scale)),
							Math.max(1, (int) (image.getHeight() * scale)), false);
					image.resizeSubRectTo(0, 0, image.getWidth(), image.getHeight(), scaled);
					image.close();
					image = scaled;
				}
				images.add(image);
				delays = new int[] {1000};
			}
		} catch (IOException | RuntimeException e) {
			images.forEach(NativeImage::close);
			throw e;
		}
		return new Decoded(images, delays);
	}

	/** Decode and upload in one go (render thread). */
	public static BotTextures upload(byte[] imageBytes, String pathPrefix) throws IOException {
		return decode(imageBytes).upload(pathPrefix);
	}

	/** The frame to show right now. */
	public Identifier current() {
		if (this.frames.isEmpty()) {
			return PLACEHOLDER; // already closed
		}
		if (this.frames.size() == 1) {
			return this.frames.get(0);
		}
		int t = (int) (Util.getMillis() % this.totalMs);
		for (int i = 0; i < this.frameEnds.length; i++) {
			if (t < this.frameEnds[i]) {
				return this.frames.get(i);
			}
		}
		return this.frames.get(this.frames.size() - 1);
	}

	public int frameCount() {
		return this.frames.size();
	}

	public int width() {
		return this.width;
	}

	public int height() {
		return this.height;
	}

	/** Width / height. */
	public float aspect() {
		return this.width / (float) Math.max(1, this.height);
	}

	@Override
	public void close() {
		for (Identifier id : this.frames) {
			Minecraft.getInstance().getTextureManager().release(id);
		}
		this.frames.clear();
	}
}
