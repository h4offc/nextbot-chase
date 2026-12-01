package net.nextbotchase.client.bots;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Small animated GIF decoder: LZW, global/local color tables, transparency, interlacing,
 * frame delays and disposal methods. Produces fully composited ARGB frames.
 */
public final class GifDecoder {
	public record Frame(int[] argb, int delayMs) {
	}

	public record Result(int width, int height, List<Frame> frames) {
	}

	private final byte[] data;
	private int pos;

	private GifDecoder(byte[] data) {
		this.data = data;
	}

	public static boolean isGif(byte[] data) {
		return data.length > 6 && data[0] == 'G' && data[1] == 'I' && data[2] == 'F';
	}

	/**
	 * Decodes a GIF without ever holding more than {@code maxFrames} frames, each scaled down so that no side is longer
	 * than {@code maxSide} and all frames together have at most {@code pixelBudget} pixels. (Big GIFs used to be kept
	 * at full size until the end, which could run the game out of memory.)
	 * Frames beyond {@code maxFrames} are merged: their delays are added to the kept frames.
	 */
	public static Result decode(byte[] data, int maxFrames, int maxSide, long pixelBudget) throws IOException {
		try {
			return new GifDecoder(data).run(maxFrames, maxSide, pixelBudget);
		} catch (ArrayIndexOutOfBoundsException | NegativeArraySizeException e) {
			throw new IOException("Broken GIF file", e);
		}
	}

	private Result run(int maxFrames, int maxSide, long pixelBudget) throws IOException {
		if (!isGif(data)) {
			throw new IOException("Not a GIF file");
		}
		pos = 6;
		int width = u16();
		int height = u16();
		if (width <= 0 || height <= 0 || width > 4096 || height > 4096) {
			throw new IOException("GIF size not supported: " + width + "x" + height);
		}
		int flags = u8();
		int bgIndex = u8();
		u8(); // aspect
		int[] globalTable = (flags & 0x80) != 0 ? readTable(1 << ((flags & 7) + 1)) : null;

		int total = Math.max(1, countFrames());
		int kept = Math.min(total, Math.max(1, maxFrames));
		int scale = Math.max(1, (int) Math.ceil(Math.max(width, height) / (double) maxSide));
		while ((long) (width / scale) * (height / scale) * kept > pixelBudget && scale < Math.max(width, height)) {
			scale++;
		}
		int outW = Math.max(1, width / scale);
		int outH = Math.max(1, height / scale);

		int[] canvas = new int[width * height];
		int[] previous = null;
		List<int[]> keptPixels = new ArrayList<>();
		List<Integer> keptDelays = new ArrayList<>();
		int frameIndex = 0;
		int lastGroup = -1;

		int delay = 100;
		int transparent = -1;
		int disposal = 0;

		while (pos < data.length) {
			int block = u8();
			if (block == 0x3B) { // trailer
				break;
			} else if (block == 0x21) { // extension
				int label = u8();
				if (label == 0xF9) { // graphic control
					int size = u8();
					int start = pos;
					int packed = u8();
					delay = u16() * 10;
					int t = u8();
					disposal = (packed >> 2) & 7;
					transparent = (packed & 1) != 0 ? t : -1;
					pos = start + size;
					skipSubBlocks();
				} else {
					skipSubBlocks();
				}
			} else if (block == 0x2C) { // image
				int fx = u16();
				int fy = u16();
				int fw = u16();
				int fh = u16();
				int fflags = u8();
				int[] table = (fflags & 0x80) != 0 ? readTable(1 << ((fflags & 7) + 1)) : globalTable;
				boolean interlaced = (fflags & 0x40) != 0;
				if (table == null) {
					throw new IOException("GIF frame without colors");
				}
				if ((long) fw * fh > 4096L * 4096L) {
					throw new IOException("GIF frame too big");
				}
				int minCodeSize = u8();
				byte[] pixels = lzw(readSubBlocks(), minCodeSize, fw * fh);

				if (disposal == 3) {
					previous = canvas.clone();
				}
				drawFrame(canvas, width, height, pixels, table, transparent, fx, fy, fw, fh, interlaced);
				int frameDelay = delay < 20 ? 100 : delay;
				int group = (int) Math.min(kept - 1, (long) frameIndex * kept / total);
				if (group != lastGroup) {
					keptPixels.add(downscale(canvas, width, height, scale, outW, outH));
					keptDelays.add(frameDelay);
					lastGroup = group;
				} else {
					keptDelays.set(keptDelays.size() - 1, keptDelays.get(keptDelays.size() - 1) + frameDelay);
				}
				frameIndex++;

				// Prepare the canvas for the next frame.
				if (disposal == 2) {
					for (int y = Math.max(0, fy); y < Math.min(height, fy + fh); y++) {
						Arrays.fill(canvas, y * width + Math.max(0, fx), y * width + Math.min(width, fx + fw), 0);
					}
				} else if (disposal == 3 && previous != null) {
					canvas = previous;
				}
				transparent = -1;
				disposal = 0;
				delay = 100;
			} else {
				break; // unknown block, stop here
			}
		}
		if (keptPixels.isEmpty()) {
			throw new IOException("GIF has no frames");
		}
		List<Frame> frames = new ArrayList<>(keptPixels.size());
		for (int i = 0; i < keptPixels.size(); i++) {
			frames.add(new Frame(keptPixels.get(i), keptDelays.get(i)));
		}
		return new Result(outW, outH, frames);
	}

	/** Counts the frames without decoding them, so we know up front which ones to keep. */
	private int countFrames() {
		int start = pos;
		int count = 0;
		try {
			while (pos < data.length) {
				int block = u8();
				if (block == 0x3B) {
					break;
				} else if (block == 0x21) {
					u8();
					skipSubBlocks();
				} else if (block == 0x2C) {
					pos += 8;
					int fflags = u8();
					if ((fflags & 0x80) != 0) {
						pos += 3 * (1 << ((fflags & 7) + 1));
					}
					u8(); // LZW code size
					skipSubBlocks();
					count++;
				} else {
					break;
				}
			}
		} catch (ArrayIndexOutOfBoundsException e) {
			// truncated file: count what's there
		}
		pos = start;
		return count;
	}

	private static int[] downscale(int[] canvas, int width, int height, int scale, int outW, int outH) {
		if (scale == 1) {
			return canvas.clone();
		}
		int[] out = new int[outW * outH];
		for (int y = 0; y < outH; y++) {
			int srcRow = Math.min(height - 1, y * scale) * width;
			for (int x = 0; x < outW; x++) {
				out[y * outW + x] = canvas[srcRow + Math.min(width - 1, x * scale)];
			}
		}
		return out;
	}

	private static void drawFrame(int[] canvas, int width, int height, byte[] pixels, int[] table, int transparent,
			int fx, int fy, int fw, int fh, boolean interlaced) {
		int[] rows = new int[fh];
		if (interlaced) {
			int r = 0;
			int[][] passes = {{0, 8}, {4, 8}, {2, 4}, {1, 2}};
			for (int[] pass : passes) {
				for (int y = pass[0]; y < fh; y += pass[1]) {
					rows[r++] = y;
				}
			}
		} else {
			for (int i = 0; i < fh; i++) {
				rows[i] = i;
			}
		}
		for (int i = 0; i < fh; i++) {
			int y = fy + rows[i];
			if (y < 0 || y >= height) {
				continue;
			}
			for (int x = 0; x < fw; x++) {
				int cx = fx + x;
				if (cx < 0 || cx >= width) {
					continue;
				}
				int index = pixels[i * fw + x] & 0xFF;
				if (index == transparent || index >= table.length) {
					continue;
				}
				canvas[y * width + cx] = table[index];
			}
		}
	}

	private static byte[] lzw(byte[] block, int minCodeSize, int pixelCount) throws IOException {
		if (minCodeSize < 2 || minCodeSize > 8) {
			throw new IOException("Bad GIF code size");
		}
		byte[] out = new byte[pixelCount];
		int clear = 1 << minCodeSize;
		int end = clear + 1;
		int[] prefix = new int[4096];
		byte[] suffix = new byte[4096];
		byte[] stack = new byte[4097];

		int codeSize = minCodeSize + 1;
		int next = clear + 2;
		int old = -1;
		byte first = 0;
		int outPos = 0;
		int bits = 0;
		int bitCount = 0;
		int bytePos = 0;

		for (int i = 0; i < clear; i++) {
			prefix[i] = -1;
			suffix[i] = (byte) i;
		}

		while (outPos < pixelCount) {
			while (bitCount < codeSize) {
				if (bytePos >= block.length) {
					return out; // data ended early; keep what we have
				}
				bits |= (block[bytePos++] & 0xFF) << bitCount;
				bitCount += 8;
			}
			int code = bits & ((1 << codeSize) - 1);
			bits >>>= codeSize;
			bitCount -= codeSize;

			if (code == clear) {
				codeSize = minCodeSize + 1;
				next = clear + 2;
				old = -1;
				continue;
			}
			if (code == end) {
				break;
			}

			int sp = 0;
			int in = code;
			if (old == -1) {
				if (code >= clear) {
					throw new IOException("Bad GIF data");
				}
				out[outPos++] = (byte) code;
				old = code;
				first = (byte) code;
				continue;
			}
			if (code >= next) {
				stack[sp++] = first;
				in = old;
			}
			while (in >= clear) {
				if (in >= 4096 || sp >= 4096) {
					throw new IOException("Bad GIF data");
				}
				stack[sp++] = suffix[in];
				in = prefix[in];
			}
			first = suffix[in];
			stack[sp++] = first;

			if (next < 4096) {
				prefix[next] = old;
				suffix[next] = first;
				next++;
				if (next == (1 << codeSize) && codeSize < 12) {
					codeSize++;
				}
			}
			old = code;
			while (sp > 0 && outPos < pixelCount) {
				out[outPos++] = stack[--sp];
			}
		}
		return out;
	}

	private int[] readTable(int size) {
		int[] table = new int[size];
		for (int i = 0; i < size; i++) {
			int r = u8();
			int g = u8();
			int b = u8();
			table[i] = 0xFF000000 | (r << 16) | (g << 8) | b;
		}
		return table;
	}

	private byte[] readSubBlocks() {
		java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
		int size;
		while ((size = u8()) > 0) {
			out.write(data, pos, Math.min(size, data.length - pos));
			pos += size;
		}
		return out.toByteArray();
	}

	private void skipSubBlocks() {
		int size;
		while (pos < data.length && (size = u8()) > 0) {
			pos += size;
		}
	}

	private int u8() {
		return data[pos++] & 0xFF;
	}

	private int u16() {
		int v = (data[pos] & 0xFF) | ((data[pos + 1] & 0xFF) << 8);
		pos += 2;
		return v;
	}
}
