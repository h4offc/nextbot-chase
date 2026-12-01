package net.nextbotchase.client.sound;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;

import javax.sound.sampled.AudioFormat;

import com.mojang.blaze3d.audio.SoundBuffer;

import net.minecraft.client.sounds.JOrbisAudioStream;

/**
 * Decodes a nextbot's .ogg file and mixes stereo down to mono, so every custom sound gets quieter
 * with distance like a real in-world sound (OpenAL only does that for mono sounds).
 */
public final class BotAudio {
	/** For tests: how many sounds were decoded, and the channel count of the last original file. */
	public static volatile int decodedCount;
	public static volatile int lastOriginalChannels;

	private BotAudio() {
	}

	public static SoundBuffer decodeMono(byte[] ogg) throws IOException {
		try (JOrbisAudioStream stream = new JOrbisAudioStream(new ByteArrayInputStream(ogg))) {
			ByteBuffer pcm = stream.readAll();
			AudioFormat format = stream.getFormat();
			lastOriginalChannels = format.getChannels();
			decodedCount++;
			if (format.getChannels() <= 1 || format.getSampleSizeInBits() != 16) {
				return new SoundBuffer(pcm, format);
			}

			int channels = format.getChannels();
			int frames = pcm.remaining() / (2 * channels);
			ByteBuffer mono = ByteBuffer.allocateDirect(frames * 2).order(pcm.order());
			for (int f = 0; f < frames; f++) {
				int sum = 0;
				for (int c = 0; c < channels; c++) {
					sum += pcm.getShort(pcm.position() + (f * channels + c) * 2);
				}
				mono.putShort((short) (sum / channels));
			}
			mono.flip();
			AudioFormat monoFormat = new AudioFormat(format.getSampleRate(), 16, 1, true, format.isBigEndian());
			return new SoundBuffer(mono, monoFormat);
		}
	}
}
