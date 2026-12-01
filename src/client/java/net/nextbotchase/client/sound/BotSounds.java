package net.nextbotchase.client.sound;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.ConstantFloat;
import net.minecraft.world.entity.Entity;
import net.nextbotchase.client.bots.ClientBots;
import net.nextbotchase.entity.NextbotEntity;

/**
 * Plays each nextbot's own sounds. There are no built-in sounds: a nextbot without a chase or caught
 * sound is silent.
 */
public final class BotSounds {
	private static final int ATTENUATION = 48;
	/** How far away a chase sound can be heard at all. */
	private static final double CHASE_RANGE = 72.0;
	/** Running chase loops by entity id. */
	private static final Map<Integer, ChaseLoop> LOOPS = new HashMap<>();
	private static long ticks;

	private BotSounds() {
	}

	/**
	 * Called every client tick: starts a chase loop for every nextbot that has a chase sound, and restarts it
	 * if the nextbot or its sound changed. (Waiting for a tick matters: when a nextbot first appears, the client
	 * doesn't know yet which nextbot it is.)
	 */
	public static void tick(Minecraft mc) {
		if (mc.level == null) {
			stopAll();
			return;
		}
		SoundManager sounds = mc.getSoundManager();
		ticks++;
		for (Entity entity : mc.level.entitiesForRendering()) {
			if (!(entity instanceof NextbotEntity bot) || bot.tickCount < 2) {
				continue;
			}
			Identifier wanted = chaseLocation(bot.getBotId());
			ChaseLoop current = LOOPS.get(bot.getId());
			boolean sameSound = current != null && current.bot == bot && current.location.equals(wanted);
			// Keep a running loop. Restart it if the sound engine dropped it (changed sound device or settings,
			// F3+T), but not more than once every 2 seconds.
			if (sameSound && !current.isStopped() && (sounds.isActive(current) || ticks - current.startedAt < 40)) {
				continue;
			}
			if (current != null) {
				sounds.stop(current);
				LOOPS.remove(bot.getId());
			}
			if (wanted != null) {
				ChaseLoop loop = new ChaseLoop(bot, wanted);
				loop.startedAt = ticks;
				LOOPS.put(bot.getId(), loop);
				sounds.play(loop);
			}
		}
		for (Iterator<ChaseLoop> it = LOOPS.values().iterator(); it.hasNext(); ) {
			ChaseLoop loop = it.next();
			if (loop.bot.isRemoved()) {
				sounds.stop(loop);
				it.remove();
			}
		}
	}

	public static void stopAll() {
		SoundManager sounds = Minecraft.getInstance().getSoundManager();
		LOOPS.values().forEach(sounds::stop);
		LOOPS.clear();
	}

	/** For tests: the chase sound currently playing for this nextbot, if any. */
	@Nullable
	public static SoundInstance loopFor(NextbotEntity bot) {
		return LOOPS.get(bot.getId());
	}

	@Nullable
	private static Identifier chaseLocation(String botId) {
		ClientBots.Bot bot = ClientBots.get(botId);
		return bot != null && bot.chaseSound != null ? ClientBots.soundLocation(botId, true) : null;
	}

	public static void playCaught(String botId, double x, double y, double z, boolean inYourFace) {
		ClientBots.Bot bot = ClientBots.get(botId);
		if (bot == null || bot.caughtSound == null) {
			return; // no caught sound for this nextbot
		}
		Minecraft.getInstance().getSoundManager().play(
				new CustomSound(ClientBots.soundLocation(botId, false), x, y, z, inYourFace));
	}

	private static Sound fileSound(Identifier location) {
		return new Sound(location, ConstantFloat.of(1.0f), ConstantFloat.of(1.0f), 1, Sound.Type.FILE, false, false, ATTENUATION);
	}

	/** One-shot custom sound, positional or right in your ears. */
	private static final class CustomSound extends SimpleSoundInstance {
		CustomSound(Identifier location, double x, double y, double z, boolean inYourFace) {
			super(location, inYourFace ? SoundSource.MASTER : SoundSource.HOSTILE, inYourFace ? 1.0f : 1.5f, 1.0f,
					RandomSource.create(), false, 0, inYourFace ? Attenuation.NONE : Attenuation.LINEAR,
					x, y, z, inYourFace);
		}

		@Override
		public WeighedSoundEvents resolve(SoundManager soundManager) {
			this.sound = fileSound(this.identifier);
			return new WeighedSoundEvents(this.identifier, null);
		}
	}

	/**
	 * How loud a chase sound is at this distance. Falls off steeply (cubed), because ears judge loudness in steps,
	 * not linearly: barely there far away, clearly growing as it closes in, full volume when it's on top of you.
	 */
	public static float chaseVolume(double distance) {
		double t = 1.0 - Math.min(distance, CHASE_RANGE) / CHASE_RANGE;
		return (float) (t * t * t);
	}

	/** Looping chase sound attached to a nextbot; stops when the nextbot is gone. */
	private static final class ChaseLoop extends AbstractTickableSoundInstance {
		private final NextbotEntity bot;
		private final Identifier location;
		long startedAt;

		ChaseLoop(NextbotEntity bot, Identifier location) {
			super(SoundEvent.createVariableRangeEvent(location), SoundSource.HOSTILE, RandomSource.create());
			this.bot = bot;
			this.location = location;
			this.looping = true;
			this.delay = 0;
			// We set the volume from the distance ourselves (see chaseVolume); the sound still comes from the
			// nextbot's direction.
			this.attenuation = Attenuation.NONE;
			this.volume = 0.0f;
			this.x = bot.getX();
			this.y = bot.getY();
			this.z = bot.getZ();
		}

		@Override
		public WeighedSoundEvents resolve(SoundManager soundManager) {
			this.sound = fileSound(this.location);
			return new WeighedSoundEvents(this.location, null);
		}

		@Override
		public void tick() {
			if (this.bot.isRemoved()) {
				this.stop();
				return;
			}
			this.x = this.bot.getX();
			this.y = this.bot.getY() + this.bot.getBbHeight() * 0.5;
			this.z = this.bot.getZ();
			Entity listener = Minecraft.getInstance().getCameraEntity();
			this.volume = listener == null ? 0.0f : chaseVolume(listener.getEyePosition().distanceTo(new net.minecraft.world.phys.Vec3(this.x, this.y, this.z)));
		}

		@Override
		public boolean canStartSilent() {
			return true;
		}
	}
}
