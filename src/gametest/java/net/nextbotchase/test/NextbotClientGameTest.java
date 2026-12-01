package net.nextbotchase.test;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.nextbotchase.NextbotChase;
import net.nextbotchase.bots.BotDefinition;
import net.nextbotchase.bots.BotLibrary;
import net.nextbotchase.client.ClientState;
import net.nextbotchase.client.bots.ClientBots;
import net.nextbotchase.client.bots.GifDecoder;
import net.nextbotchase.client.config.BotEditScreen;
import net.nextbotchase.client.config.BotListScreen;
import net.nextbotchase.client.config.NextbotSettingsScreen;
import net.nextbotchase.client.NextbotChaseClient;
import net.nextbotchase.client.ragdoll.DeathCam;
import net.nextbotchase.client.ragdoll.Ragdolls;
import net.nextbotchase.entity.RagdollEntity;
import net.nextbotchase.network.CaughtPayload;
import net.nextbotchase.world.MegastructureGenerator;
import net.nextbotchase.world.ModWorldgen;
import net.nextbotchase.game.MovementMode;
import net.nextbotchase.client.movement.SourceMovement;
import net.nextbotchase.client.worldcreation.NextbotGameModeButton;
import net.nextbotchase.client.worldcreation.NextbotWorldCreation;
import net.nextbotchase.client.sound.BotAudio;
import net.nextbotchase.client.sound.BotSounds;
import net.nextbotchase.config.NextbotConfig;
import net.nextbotchase.network.SettingsPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.nextbotchase.entity.NextbotEntity;
import net.nextbotchase.game.ModeRules;
import net.nextbotchase.game.RoundPhase;

/**
 * Plays through the mod like a player would and checks the important rules.
 * Screenshots end up in build/run/clientGameTest/screenshots.
 */
public class NextbotClientGameTest implements FabricClientGameTest {
	private String gifBotId;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (ShowcaseGameTest.ENABLED) {
			return; // recording the showcase instead
		}
		createWorldScreen(context);
		addGifNextbot();
		settingsScreens(context);

		// Create the world the way the Create World screen does with "Nextbot" picked.
		try (TestSingleplayerContext singleplayer = context.worldBuilder()
				.adjustSettings(ui -> ((NextbotWorldCreation) ui).nextbotchase$setNextbot(true))
				.create()) {
			inWorld(context, singleplayer);
		}
		check(!ModeRules.isServerEnabled(), "Nextbot mode should reset after leaving");

		// The Megastructure: a dimension of any Nextbot world, reached with /nextbot map.
		try (TestSingleplayerContext mega = context.worldBuilder()
				.adjustSettings(ui -> ((NextbotWorldCreation) ui).nextbotchase$setNextbot(true))
				.create()) {
			megastructure(context, mega);
			escapeRound(context, mega);
		}

		// A normal world must not be a Nextbot world, and /nextbot must not exist there.
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			singleplayer.getClientWorld().waitForChunksRender();
			context.waitTicks(20);
			check(!ClientState.modeEnabled && !ModeRules.isServerEnabled(), "a normal world must not be a Nextbot world");
			boolean hasCommand = context.computeOnClient(mc ->
					mc.player.connection.getCommands().getRoot().getChild("nextbot") != null);
			check(!hasCommand, "/nextbot must not be available outside Nextbot worlds");
		}
	}

	private void createWorldScreen(ClientGameTestContext context) {
		context.runOnClient(mc -> CreateWorldScreen.openFresh(mc, () -> mc.setScreen(new TitleScreen())));
		context.waitForScreen(CreateWorldScreen.class);
		context.waitTicks(5);
		for (int i = 0; i < 3; i++) {
			context.clickScreenButton("selectWorld.gameMode");
		}
		context.waitTicks(2);
		check(context.computeOnClient(mc -> NextbotGameModeButton.isNextbot(((CreateWorldScreen) mc.screen).getUiState())),
				"Nextbot should be picked after cycling the game mode 3 times");
		context.runOnClient(mc -> ((CreateWorldScreen) mc.screen).getUiState().setName("Nextbot Test World"));
		context.waitTicks(2);
		check(context.computeOnClient(mc -> NextbotGameModeButton.isNextbot(((CreateWorldScreen) mc.screen).getUiState())),
				"Nextbot should stay picked when other settings change");
		context.takeScreenshot("nb-01-create-world");
		context.clickScreenButton("gui.cancel");
		context.waitForScreen(TitleScreen.class);
	}

	/** An animated GIF nextbot with a stereo chase sound, added the same way the menu does it. */
	private void addGifNextbot() {
		try (InputStream in = NextbotClientGameTest.class.getResourceAsStream("/testbots/pulse.gif");
				InputStream sound = NextbotClientGameTest.class.getResourceAsStream("/testbots/stereo_chase.ogg")) {
			Path dir = Files.createTempDirectory("nextbot-test");
			Path gif = dir.resolve("pulse.gif");
			Files.copy(in, gif, StandardCopyOption.REPLACE_EXISTING);
			Path ogg = dir.resolve("stereo_chase.ogg");
			Files.copy(sound, ogg, StandardCopyOption.REPLACE_EXISTING);
			List<BotDefinition> defaults = BotLibrary.loadAll(); // installs the default nextbot first
			check(defaults.size() == 1 && defaults.get(0).id.equals("test") && defaults.get(0).chaseSound == null,
					"the only default nextbot should be 'test', without sounds");
			BotDefinition def = BotLibrary.create(gif);
			BotLibrary.setSound(def, BotLibrary.SoundKind.CHASE, ogg);
			// Picking the file that's already there must not delete it.
			BotLibrary.setSound(def, BotLibrary.SoundKind.CHASE, BotLibrary.folder(def).resolve("chase.ogg"));
			check(Files.size(BotLibrary.folder(def).resolve("chase.ogg")) == Files.size(ogg), "re-picking the same sound should keep it");

			// Big GIFs are shrunk and thinned out while decoding instead of afterwards.
			byte[] gifBytes = Files.readAllBytes(gif);
			GifDecoder.Result thinned = GifDecoder.decode(gifBytes, 3, 512, Long.MAX_VALUE);
			GifDecoder.Result full = GifDecoder.decode(gifBytes, 120, 512, Long.MAX_VALUE);
			int fullMs = full.frames().stream().mapToInt(GifDecoder.Frame::delayMs).sum();
			int thinnedMs = thinned.frames().stream().mapToInt(GifDecoder.Frame::delayMs).sum();
			check(thinned.frames().size() == 3 && thinnedMs == fullMs, "a GIF thinned to 3 frames should keep its length");
			GifDecoder.Result small = GifDecoder.decode(gifBytes, 120, 8, Long.MAX_VALUE);
			check(small.width() <= 8 && small.height() <= 8 && small.frames().get(0).argb().length == small.width() * small.height(),
					"a GIF should be scaled down to the size limit");
			this.gifBotId = def.id;
			NextbotChase.LOGGER.info("[test] added GIF nextbot {}", def.id);
		} catch (Exception e) {
			throw new AssertionError("could not add the GIF nextbot", e);
		}
	}

	private void settingsScreens(ClientGameTestContext context) {
		context.setScreen(() -> new NextbotSettingsScreen(null));
		context.waitTicks(5);
		context.takeScreenshot("nb-02-settings");
		context.clickScreenButton("nextbotchase.settings.manage_bots");
		context.waitForScreen(BotListScreen.class);
		context.waitTicks(10);
		context.takeScreenshot("nb-03-bot-list");
		context.runOnClient(mc -> {
			List<BotDefinition> bots = BotLibrary.loadAll();
			check(bots.size() == 2, "expected the 'test' nextbot + the GIF one, got " + bots.size());
			BotDefinition gif = bots.stream().filter(BotDefinition::isGif).findFirst().orElseThrow();
			mc.setScreen(new BotEditScreen((BotListScreen) mc.screen, gif));
		});
		context.waitTicks(10);
		context.takeScreenshot("nb-04-bot-edit");
		context.runOnClient(mc -> mc.screen.onClose()); // back to the list
		context.runOnClient(mc -> mc.screen.onClose()); // back to settings
		context.runOnClient(mc -> mc.screen.onClose()); // close
		context.waitTicks(2);
	}

	private void inWorld(ClientGameTestContext context, TestSingleplayerContext singleplayer) {
		singleplayer.getClientWorld().waitForChunksRender();
		singleplayer.getServer().runCommand("time set day");
		context.waitFor(mc -> ClientState.modeEnabled, 200);
		check(ModeRules.isServerEnabled(), "a world created with Nextbot picked should be a Nextbot world");
		check(context.computeOnClient(mc -> mc.gameMode.getPlayerMode() == GameType.ADVENTURE), "players should be in Adventure");

		// Portals would be a free escape from the nextbots.
		check(!context.computeOnClient(mc -> mc.player.canUsePortal(false)), "players shouldn't be able to use portals");

		// 1-block step-up without jumping.
		double step = context.computeOnClient(mc -> mc.player.getAttributeValue(Attributes.STEP_HEIGHT));
		check(step >= 1.0, "step height should be at least 1, was " + step);

		// No mobs at all.
		context.waitTicks(40);
		long mobs = context.computeOnClient(NextbotClientGameTest::countMobs);
		check(mobs == 0, "there should be no mobs, found " + mobs);

		// The GIF nextbot arrived from the server with all its frames.
		context.waitFor(mc -> {
			ClientBots.Bot gif = ClientBots.get(this.gifBotId);
			return gif != null && gif.textures != null;
		}, 100);
		int frames = context.computeOnClient(mc -> ClientBots.get(this.gifBotId).textures.frameCount());
		check(frames == 6, "GIF nextbot should have 6 frames, had " + frames);

		frozenTime(context);
		settingsSync(context);
		movement(context);
		ledgeStep(context, singleplayer);
		midAirLedge(context, singleplayer);
		movementModes(context, singleplayer);
		botSpeed(context, singleplayer);
		customChaseSound(context, singleplayer);
		ragdollPhysics(context);
		walledPit(context, singleplayer);
		waterRound(context, singleplayer);
		escapeReachable(context, singleplayer);
	}

	/** Source-style movement: bhop keeps speed, air strafing adds speed. */
	private void movement(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.player.setYRot(0));
		context.getInput().holdKey(o -> o.keyUp);
		context.getInput().holdKey(o -> o.keySprint);
		context.waitTicks(30);
		double runSpeed = context.computeOnClient(mc -> SourceMovement.horizontalSpeed(mc.player));
		context.getInput().holdKey(o -> o.keyJump);
		context.waitTicks(60);
		double hopSpeed = context.computeOnClient(mc -> SourceMovement.horizontalSpeed(mc.player));

		// Strafe: hold D only and keep turning right while hopping.
		context.getInput().releaseKey(o -> o.keyUp);
		context.getInput().holdKey(o -> o.keyRight);
		double peak = hopSpeed;
		for (int i = 0; i < 60; i++) {
			context.runOnClient(mc -> mc.player.setYRot(mc.player.getYRot() + 3.0f));
			context.waitTick();
			peak = Math.max(peak, context.computeOnClient(mc -> SourceMovement.horizontalSpeed(mc.player)));
		}
		context.getInput().releaseKey(o -> o.keyRight);
		context.getInput().releaseKey(o -> o.keyJump);
		context.getInput().releaseKey(o -> o.keySprint);
		context.waitTicks(30);
		NextbotChase.LOGGER.info("[test] run {} b/s, bhop {} b/s, strafe peak {} b/s", fmt(runSpeed), fmt(hopSpeed), fmt(peak));
		check(runSpeed > 5.0 && runSpeed < 6.2, "sprint speed should be about 5.6, was " + fmt(runSpeed));
		check(hopSpeed > runSpeed - 0.6, "bunny hopping should keep speed: run " + fmt(runSpeed) + ", hop " + fmt(hopSpeed));
		check(peak > hopSpeed + 0.5, "air strafing should build speed: hop " + fmt(hopSpeed) + ", peak " + fmt(peak));
	}

	/** Time doesn't move in a Nextbot world. */
	private void frozenTime(ClientGameTestContext context) {
		long before = context.computeOnClient(mc -> mc.level.getDayTime());
		context.waitTicks(100);
		long after = context.computeOnClient(mc -> mc.level.getDayTime());
		check(before == after, "time should stand still, went from " + before + " to " + after);
	}

	/** The world owner changes a setting in the menu: the server saves it and sends it back to everyone. */
	private void settingsSync(ClientGameTestContext context) {
		check(ClientState.canEditSettings, "the world owner should be allowed to change settings");
		NextbotConfig.Values changed = new NextbotConfig.Values(7.5, 120, 2, 1, 4, 20, true, MovementMode.FULL, net.nextbotchase.game.ChaseMode.SURVIVE, 6);
		context.runOnClient(mc -> ClientPlayNetworking.send(new SettingsPayload(changed, true)));
		context.waitFor(mc -> ClientState.settings.botSpeed() == 7.5, 40);
		check(NextbotConfig.get().botSpeed == 7.5, "the server should have saved the new speed");
		NextbotConfig.Values restore = new NextbotConfig.Values(6.8, 180, 2, 1, 6, 30, true, MovementMode.FULL, net.nextbotchase.game.ChaseMode.SURVIVE, 6);
		context.runOnClient(mc -> ClientPlayNetworking.send(new SettingsPayload(restore, true)));
		context.waitFor(mc -> ClientState.settings.botSpeed() == 6.8, 40);
	}

	/** Bunny hopping onto a 1-block-high platform keeps your speed. */
	private void ledgeStep(ClientGameTestContext context, TestSingleplayerContext singleplayer) {
		context.runOnClient(mc -> mc.player.setYRot(0)); // facing +Z
		singleplayer.getServer().runCommand("execute as @a at @s run fill ~-3 ~ ~12 ~3 ~ ~60 minecraft:stone");
		context.waitTicks(10);
		double startY = context.computeOnClient(mc -> mc.player.getY());
		// Run up, then bunny hop into the platform.
		context.getInput().holdKey(o -> o.keyUp);
		context.getInput().holdKey(o -> o.keySprint);
		context.waitTicks(8);
		context.getInput().holdKey(o -> o.keyJump);
		double minSpeed = Double.MAX_VALUE;
		boolean onTop = false;
		int ticksOnTop = 0;
		for (int t = 0; t < 80 && ticksOnTop < 15; t++) {
			context.waitTick();
			double speed = context.computeOnClient(mc -> SourceMovement.horizontalSpeed(mc.player));
			double y = context.computeOnClient(mc -> mc.player.getY());
			if (t >= 2) {
				minSpeed = Math.min(minSpeed, speed);
			}
			if (onTop || (y > startY + 0.95 && context.computeOnClient(mc -> mc.player.onGround()))) {
				onTop = true;
				ticksOnTop++;
			}
		}
		context.getInput().releaseKey(o -> o.keyUp);
		context.getInput().releaseKey(o -> o.keyJump);
		context.getInput().releaseKey(o -> o.keySprint);
		context.waitTicks(20);
		NextbotChase.LOGGER.info("[test] ledge: got on top {}, slowest speed while crossing {} b/s", onTop, fmt(minSpeed));
		check(onTop, "should have hopped up onto the platform");
		check(minSpeed > 4.0, "speed should not reset when hopping up a block, dropped to " + fmt(minSpeed));
	}

	/** Hitting a ledge in mid-air (below its top) lifts you onto it instead of stopping you. */
	private void midAirLedge(ClientGameTestContext context, TestSingleplayerContext singleplayer) {
		singleplayer.getServer().runCommand("execute as @a at @s run fill ~-2 ~ ~2 ~2 ~ ~2 minecraft:stone");
		singleplayer.getServer().runCommand("execute as @a at @s align xyz run tp @s ~0.5 ~0.5 ~1.5 0 0");
		context.waitTicks(3);
		double groundY = context.computeOnClient(mc -> Math.floor(mc.player.getY()));
		context.getInput().holdKey(o -> o.keyUp);
		context.getInput().holdKey(o -> o.keySprint);
		context.runOnClient(mc -> mc.player.setDeltaMovement(0, 0, 0.3));
		double minSpeed = Double.MAX_VALUE;
		double maxY = -Double.MAX_VALUE;
		for (int t = 0; t < 6; t++) {
			context.waitTick();
			double speed = context.computeOnClient(mc -> SourceMovement.horizontalSpeed(mc.player));
			minSpeed = Math.min(minSpeed, speed);
			maxY = Math.max(maxY, context.computeOnClient(mc -> mc.player.getY()));
		}
		context.getInput().releaseKey(o -> o.keyUp);
		context.getInput().releaseKey(o -> o.keySprint);
		context.waitTicks(20);
		check(maxY >= groundY + 0.99, "should have been lifted onto the ledge, y " + fmt(maxY) + " ground " + fmt(groundY));
		check(minSpeed > 4.0, "speed should be kept when stepping onto a ledge in mid-air, dropped to " + fmt(minSpeed));
	}

	/** A nextbot's own chase sound plays (and stereo files are turned into mono). */
	private void customChaseSound(ClientGameTestContext context, TestSingleplayerContext singleplayer) {
		int decodedBefore = BotAudio.decodedCount;
		singleplayer.getServer().runCommand("execute as @a at @s run nextbot spawn " + this.gifBotId);
		context.waitTicks(10);
		String info = context.computeOnClient(mc -> {
			NextbotEntity bot = nearestBot(mc);
			ClientBots.Bot cb = ClientBots.get(bot.getBotId());
			SoundInstance loop = BotSounds.loopFor(bot);
			return "bot=" + bot.getBotId() + " ticks=" + bot.tickCount + " known=" + (cb != null)
					+ " chaseBytes=" + (cb != null && cb.chaseSound != null ? cb.chaseSound.length : -1)
					+ " loop=" + (loop != null) + " active=" + (loop != null && mc.getSoundManager().isActive(loop));
		});
		NextbotChase.LOGGER.info("[test] chase sound: {}", info);
		boolean playing = context.computeOnClient(mc -> {
			NextbotEntity bot = nearestBot(mc);
			SoundInstance loop = BotSounds.loopFor(bot);
			return bot.getBotId().equals(this.gifBotId) && loop != null && mc.getSoundManager().isActive(loop);
		});
		check(playing, "the GIF nextbot's own chase sound should be playing");
		float volume = context.computeOnClient(mc -> BotSounds.loopFor(nearestBot(mc)).getVolume());
		NextbotChase.LOGGER.info("[test] chase volume at spawn distance: {}; at 4/16/32/64 blocks: {} {} {} {}", volume,
				BotSounds.chaseVolume(4), BotSounds.chaseVolume(16), BotSounds.chaseVolume(32), BotSounds.chaseVolume(64));
		check(volume > 0.05f && volume < 1.0f, "the chase sound's volume should depend on the distance, was " + volume);
		check(BotSounds.chaseVolume(4) > BotSounds.chaseVolume(16) && BotSounds.chaseVolume(16) > 2 * BotSounds.chaseVolume(32)
				&& BotSounds.chaseVolume(32) > 4 * BotSounds.chaseVolume(64), "the chase sound should get clearly louder up close");
		context.waitFor(mc -> BotAudio.decodedCount > decodedBefore, 60);
		check(BotAudio.lastOriginalChannels == 2, "the test sound is stereo, decoder saw " + BotAudio.lastOriginalChannels);
		singleplayer.getServer().runCommand("kill @e[type=nextbotchase:nextbot]");
		context.waitTicks(5);
	}

	/** A spawned nextbot moves at the configured speed (faster than sprinting). */
	private void botSpeed(ClientGameTestContext context, TestSingleplayerContext singleplayer) {
		// Spawns 12-20 blocks away; measure while it's still on its way.
		singleplayer.getServer().runCommand("execute as @a at @s run nextbot spawn test");
		context.waitTicks(6);
		Vec3 a = context.computeOnClient(mc -> nearestBot(mc).position());
		context.waitTicks(10);
		Vec3 b = context.computeOnClient(mc -> nearestBot(mc).position());
		double speed = Math.sqrt(Math.pow(b.x - a.x, 2) + Math.pow(b.z - a.z, 2)) * 2.0; // 10 ticks = 0.5 s
		NextbotChase.LOGGER.info("[test] nextbot speed {} b/s (setting {})", fmt(speed), NextbotConfig.get().botSpeed);
		check(speed > 6.0, "nextbots should be faster than sprinting (5.6), was " + fmt(speed));
		faceNearestBot(context);
		context.waitTicks(2);
		context.takeScreenshot("nb-05-nextbot");
		singleplayer.getServer().runCommand("kill @e[type=nextbotchase:nextbot]");
		context.waitTicks(5);
	}

	private void setMovement(ClientGameTestContext context, MovementMode mode) {
		NextbotConfig.Values v = NextbotConfig.get().values();
		NextbotConfig.Values changed = new NextbotConfig.Values(v.botSpeed(), v.roundSeconds(), v.headStartSeconds(),
				v.startBots(), v.maxBots(), v.botIntervalSeconds(), v.proximityEffects(), mode, v.mode(), v.escapeKeys());
		context.runOnClient(mc -> ClientPlayNetworking.send(new SettingsPayload(changed, true)));
		context.waitFor(mc -> ClientState.settings.movement() == mode, 40);
		context.waitTicks(5);
	}

	private double speed(ClientGameTestContext context) {
		return context.computeOnClient(mc -> SourceMovement.horizontalSpeed(mc.player));
	}

	/** Easy bhop builds speed by just holding keys; Minecraft mode is vanilla. */
	private void movementModes(ClientGameTestContext context, TestSingleplayerContext singleplayer) {
		var server = singleplayer.getServer();
		var input = context.getInput();
		// A clean runway behind the player (facing -Z).
		server.runCommand("execute as @a at @s run fill ~-4 ~ ~-60 ~4 ~4 ~-1 minecraft:air");
		server.runCommand("execute as @a at @s run fill ~-4 ~-1 ~-60 ~4 ~-1 ~-1 minecraft:stone");
		context.runOnClient(mc -> {
			mc.player.setYRot(180);
			mc.player.setXRot(0);
		});
		String start = context.computeOnClient(mc -> mc.player.getX() + " " + mc.player.getY() + " " + mc.player.getZ());

		// Easy bhop: hold W + jump.
		setMovement(context, MovementMode.LITE);
		input.holdKey(o -> o.keyUp);
		input.holdKey(o -> o.keySprint);
		input.holdKey(o -> o.keyJump);
		double litePeak = 0;
		for (int i = 0; i < 70; i++) {
			context.waitTick();
			litePeak = Math.max(litePeak, speed(context));
		}
		input.releaseKey(o -> o.keyJump);
		input.releaseKey(o -> o.keyUp);
		input.releaseKey(o -> o.keySprint);
		context.waitTicks(30);

		// Minecraft movement: plain vanilla, no 1-block step-up.
		setMovement(context, MovementMode.OFF);
		double vanillaStep = context.computeOnClient(mc -> mc.player.getAttributeValue(Attributes.STEP_HEIGHT));
		setMovement(context, MovementMode.FULL);
		double fullStep = context.computeOnClient(mc -> mc.player.getAttributeValue(Attributes.STEP_HEIGHT));

		NextbotChase.LOGGER.info("[test] easy bhop peak {} b/s; step height off {} / bhop {}", fmt(litePeak),
				fmt(vanillaStep), fmt(fullStep));
		check(litePeak > 7.5, "easy bhop should build speed by holding keys, peak " + fmt(litePeak));
		check(vanillaStep < 0.7, "Minecraft movement should have the vanilla step height, was " + fmt(vanillaStep));
		check(fullStep >= 1.0, "bhop movement should step up 1 block again, was " + fmt(fullStep));
		server.runCommand("execute as @a at @s run tp @s ~ ~ ~6");
	}

	/**
	 * /nextbot map megastructure takes everyone into the Megastructure (and the shared spawn with them): you stand on
	 * the lit floor, the catwalk railings are joined up, nextbots find you, and after the round everyone is back on
	 * the one spawn. /nextbot map overworld goes back.
	 */
	private void megastructure(ClientGameTestContext context, TestSingleplayerContext world) {
		var server = world.getServer();
		context.waitFor(mc -> ClientState.modeEnabled, 200);
		world.getClientWorld().waitForChunksRender();
		server.runCommand("nextbot map megastructure");
		context.waitFor(mc -> mc.level != null && mc.level.dimension() == ModWorldgen.MEGASTRUCTURE, 200);
		context.waitTicks(60);
		var info = context.computeOnClient(mc -> new Object[] {mc.player.getX(), mc.player.getY(), mc.player.getZ(),
				mc.player.onGround(), mc.level.getMaxLocalRawBrightness(mc.player.blockPosition())});
		NextbotChase.LOGGER.info("[test] megastructure: at {} {} {}, on ground {}, light {}",
				fmt((double) info[0]), fmt((double) info[1]), fmt((double) info[2]), info[3], info[4]);
		check(Math.abs((double) info[1] - MegastructureGenerator.FLOOR) < 0.01, "you should stand on the Megastructure floor");
		check((boolean) info[3], "you should be standing on the floor");
		check((int) info[4] >= 6, "the halls should be lit, light level " + info[4]);

		// The catwalk across a pit: railings joined up, a border block under them, a post at each end.
		BlockPos pit = MegastructureGenerator.findPitHall(8);
		check(pit != null, "there should be a hall with a pit nearby");
		String railing = server.computeOnServer(srv -> {
			var level = srv.getLevel(ModWorldgen.MEGASTRUCTURE);
			BlockPos bar = pit.offset(10, 0, 10);
			level.getChunk(bar);
			var state = level.getBlockState(bar);
			return state.getBlock() + " east=" + state.getValue(net.minecraft.world.level.block.IronBarsBlock.EAST)
					+ " west=" + state.getValue(net.minecraft.world.level.block.IronBarsBlock.WEST)
					+ " under=" + level.getBlockState(bar.below()).getBlock()
					+ " post=" + level.getBlockState(pit.offset(3, 0, 10)).getBlock();
		});
		NextbotChase.LOGGER.info("[test] megastructure railing: {}", railing);
		check(railing.contains("iron_bars") && railing.contains("east=true") && railing.contains("west=true")
				&& railing.contains("under=Block{minecraft:iron_block}") && railing.contains("post=Block{minecraft:polished_andesite}"),
				"the catwalk railing should be joined up, on a border, with posts: " + railing);
		context.runOnClient(mc -> mc.options.hideGui = true);
		server.runCommand("tp @a " + (pit.getX() + 1) + ".5 " + MegastructureGenerator.FLOOR + " " + (pit.getZ() + 11) + " -90 25");
		context.waitTicks(60);
		context.takeScreenshot("nb-mega-catwalk");
		server.runCommand("tp @a 12.5 " + MegastructureGenerator.FLOOR + " 12.5 0 -8");
		context.waitTicks(40);
		context.takeScreenshot("nb-mega-spawn");
		context.runOnClient(mc -> mc.options.hideGui = false);

		// A round: the nextbot finds its own way to you through the halls. Then everyone is back on the spawn.
		server.runCommand("tp @a " + (pit.getX() + 12) + ".5 " + MegastructureGenerator.FLOOR + " " + (pit.getZ() + 2) + ".5");
		NextbotConfig.get().headStartSeconds = 1;
		int before = DeathCam.startedCount;
		server.runCommand("nextbot start survive 90 1");
		context.waitFor(mc -> DeathCam.startedCount > before, 20 * 60);
		NextbotChase.LOGGER.info("[test] megastructure: caught by a nextbot");
		context.waitTicks(10);
		context.takeScreenshot("nb-mega-caught");
		context.waitFor(mc -> ClientState.phase == RoundPhase.LOBBY, 20 * 15);
		context.waitTicks(20);
		var after = context.computeOnClient(mc -> new double[] {mc.player.getX(), mc.player.getY(), mc.player.getZ()});
		NextbotChase.LOGGER.info("[test] megastructure: after the round at {} {} {}", fmt(after[0]), fmt(after[1]), fmt(after[2]));
		check(Math.abs(after[0] - 12.5) < 0.6 && Math.abs(after[2] - 12.5) < 0.6 && Math.abs(after[1] - MegastructureGenerator.FLOOR) < 0.6,
				"after the round everyone should be back on the shared spawn");

	}

	/** Puts the player on open floor a few blocks from a spot, looking at it. */
	private static void lookAt(net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server,
			double x, double y, double z, double distance, double eyeTarget) {
		double[][] sides = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
		double[] side = server.computeOnServer(srv -> {
			var level = srv.getPlayerList().getPlayers().get(0).level();
			for (double[] d : sides) {
				boolean clear = true;
				for (int step = 1; step <= distance && clear; step++) {
					var pos = net.minecraft.core.BlockPos.containing(x + d[0] * step, y, z + d[1] * step);
					clear = level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir()
							&& !level.getBlockState(pos.below()).isAir();
				}
				if (clear) {
					return d;
				}
			}
			return sides[0];
		});
		server.runCommand(String.format(java.util.Locale.ROOT, "tp @a %.2f %.2f %.2f facing %.2f %.2f %.2f",
				x + side[0] * distance, y, z + side[1] * distance, x, y + eyeTarget, z));
	}

	/**
	 * Escape never puts a key or the exit where you can't get: in a sealed room high in the sky, with a floating
	 * platform too high to jump onto, every key and the exit end up on the room's floor. Also checks the HUD's
	 * pointer to the nearest key.
	 */
	private void escapeReachable(ClientGameTestContext context, TestSingleplayerContext singleplayer) {
		var server = singleplayer.getServer();
		server.runCommand("kill @e[type=nextbotchase:nextbot]");
		int[] c = server.computeOnServer(srv -> {
			var p = srv.getPlayerList().getPlayers().get(0);
			return new int[] {p.getBlockX() + 400, 100, p.getBlockZ()};
		});
		int x0 = c[0] - 35, x1 = c[0] + 35, z0 = c[2] - 35, z1 = c[2] + 35, floor = c[1], roof = c[1] + 10;
		server.runCommand("forceload add " + x0 + " " + z0 + " " + x1 + " " + z1);
		server.runCommand(String.format("fill %d %d %d %d %d %d minecraft:stone", x0, floor, z0, x1, floor, z1));
		server.runCommand(String.format("fill %d %d %d %d %d %d minecraft:stone", x0, roof, z0, x1, roof, z1));
		server.runCommand(String.format("fill %d %d %d %d %d %d minecraft:stone", x0, floor, z0, x1, roof, z0));
		server.runCommand(String.format("fill %d %d %d %d %d %d minecraft:stone", x0, floor, z1, x1, roof, z1));
		server.runCommand(String.format("fill %d %d %d %d %d %d minecraft:stone", x0, floor, z0, x0, roof, z1));
		server.runCommand(String.format("fill %d %d %d %d %d %d minecraft:stone", x1, floor, z0, x1, roof, z1));
		// The floating platform: its top is 4 blocks above the floor.
		int px = c[0] + 22;
		server.runCommand(String.format("fill %d %d %d %d %d %d minecraft:stone", px - 6, floor + 4, c[2] - 6, px + 6, floor + 4, c[2] + 6));
		server.runCommand(String.format("tp @a %d.5 %d %d.5", c[0], floor + 1, c[2]));
		singleplayer.getClientWorld().waitForChunksRender();
		context.waitTicks(20);

		NextbotConfig config = NextbotConfig.get();
		double speed = config.botSpeed;
		config.botSpeed = 2.0;
		config.escapeKeys = 8;
		config.headStartSeconds = 1;
		server.runCommand("nextbot start escape 120 1");
		context.waitFor(mc -> ClientState.phase == RoundPhase.RUNNING && ClientState.keysTotal > 0, 20 * 10);
		context.waitFor(mc -> ClientState.nearestKey != null, 40);
		List<double[]> keys = server.computeOnServer(srv -> escapeMarkers(srv, "item_display"));
		StringBuilder where = new StringBuilder();
		double spread = Double.MAX_VALUE;
		for (int i = 0; i < keys.size(); i++) {
			double[] k = keys.get(i);
			where.append(String.format(" (%.0f %.0f %.0f)", k[0] - c[0], k[1] - 0.7 - (floor + 1), k[2] - c[2]));
			for (int j = 0; j < i; j++) {
				spread = Math.min(spread, Math.hypot(k[0] - keys.get(j)[0], k[2] - keys.get(j)[2]));
			}
		}
		NextbotChase.LOGGER.info("[test] escape reachability: {} keys at (x, height above floor, z):{}; closest pair {} apart",
				keys.size(), where, fmt(spread));
		check(keys.size() == 8, "8 keys should fit in the room, got " + keys.size());
		for (double[] k : keys) {
			check(Math.abs(k[1] - 0.7 - (floor + 1)) < 0.01 && k[0] > x0 && k[0] < x1 && k[2] > z0 && k[2] < z1,
					"every key should be on the room's floor (not on the platform or outside): " + where);
		}
		check(spread >= 12, "the keys should be spread out, closest two were " + fmt(spread) + " apart");
		// The HUD points at the nearest key.
		double[] nearest = context.computeOnClient(mc -> new double[] {ClientState.nearestKey.x, ClientState.nearestKey.z,
				mc.player.getX(), mc.player.getZ()});
		double best = Double.MAX_VALUE;
		for (double[] k : keys) {
			best = Math.min(best, Math.hypot(k[0] - nearest[2], k[2] - nearest[3]));
		}
		check(Math.abs(Math.hypot(nearest[0] - nearest[2], nearest[1] - nearest[3]) - best) < 0.5, "the HUD should point at the nearest key");
		context.takeScreenshot("nb-escape-room");

		// Pick them all up; the exit must be on the floor too.
		for (double[] k : keys) {
			server.runCommand(String.format(java.util.Locale.ROOT, "tp @a %.2f %.2f %.2f", k[0], k[1] - 0.7, k[2]));
			context.waitTicks(3);
		}
		context.waitFor(mc -> ClientState.exit != null, 60);
		var exit = context.computeOnClient(mc -> ClientState.exit);
		NextbotChase.LOGGER.info("[test] escape reachability: exit at {} {} {}", fmt(exit.x - c[0]), fmt(exit.y - (floor + 1)), fmt(exit.z - c[2]));
		check(Math.abs(exit.y - (floor + 1)) < 0.01 && exit.x > x0 && exit.x < x1 && exit.z > z0 && exit.z < z1,
				"the exit should be on the room's floor");
		server.runCommand("nextbot stop");
		context.waitFor(mc -> ClientState.phase == RoundPhase.LOBBY, 100);
		config.botSpeed = speed;
		server.runCommand("forceload remove " + x0 + " " + z0 + " " + x1 + " " + z1);
	}

	/** Where the Escape keys (or the exit) are right now, read from their display entities. */
	static List<double[]> escapeMarkers(net.minecraft.server.MinecraftServer srv, String type) {
		List<double[]> found = new ArrayList<>();
		for (var level : srv.getAllLevels()) {
			for (var e : level.getAllEntities()) {
				if (e.getTags().contains("nextbotchase_escape") && e.getType().toString().contains(type)) {
					found.add(new double[] {e.getX(), e.getY(), e.getZ()});
				}
			}
		}
		return found;
	}

	/**
	 * Escape in the Megastructure: keys appear, picking them all up opens an exit (with an extra nextbot), walking into
	 * the exit escapes and wins, and everything is cleaned up afterwards. Finally back to the Overworld.
	 */
	private void escapeRound(ClientGameTestContext context, TestSingleplayerContext world) {
		var server = world.getServer();
		NextbotConfig config = NextbotConfig.get();
		double speed = config.botSpeed;
		config.botSpeed = 2.0; // slow nextbots: this is about the keys, not the chase
		config.escapeKeys = 3;
		config.headStartSeconds = 1;
		server.runCommand("nextbot start escape 120 1");
		context.waitFor(mc -> ClientState.phase == RoundPhase.RUNNING && ClientState.keysTotal > 0, 20 * 10);
		int total = context.computeOnClient(mc -> ClientState.keysTotal);
		List<double[]> keys = server.computeOnServer(srv -> escapeMarkers(srv, "item_display"));
		NextbotChase.LOGGER.info("[test] escape: {} keys placed", keys.size());
		check(total == 3 && keys.size() == 3, "3 keys should be placed, HUD says " + total + ", found " + keys.size());
		int bots = context.computeOnClient(mc -> ClientState.bots);

		// A look at a key, then pick them up one by one.
		lookAt(server, keys.get(0)[0], keys.get(0)[1] - 0.7, keys.get(0)[2], 4, 0.7);
		context.waitTicks(30);
		context.takeScreenshot("nb-escape-key");
		for (int i = 0; i < keys.size(); i++) {
			double[] k = keys.get(i);
			server.runCommand(String.format(java.util.Locale.ROOT, "tp @a %.2f %.2f %.2f", k[0], k[1] - 0.7, k[2]));
			int want = i + 1;
			context.waitFor(mc -> ClientState.keysFound >= want || ClientState.exit != null, 60);
		}
		context.waitFor(mc -> ClientState.exit != null, 40);
		check(server.computeOnServer(srv -> escapeMarkers(srv, "item_display")).isEmpty(), "picked-up keys should be gone");
		context.waitFor(mc -> ClientState.bots > bots, 40);
		var exit = context.computeOnClient(mc -> ClientState.exit);
		NextbotChase.LOGGER.info("[test] escape: all keys found, the exit opened at {} {} {} (nextbots {} -> {})",
				fmt(exit.x), fmt(exit.y), fmt(exit.z), bots, context.computeOnClient(mc -> ClientState.bots));

		// A look at the exit from a few blocks away, then walk into it.
		lookAt(server, exit.x, exit.y, exit.z, 7, 2.0);
		context.waitTicks(40);
		context.takeScreenshot("nb-escape-exit");
		server.runCommand(String.format(java.util.Locale.ROOT, "tp @a %.2f %.2f %.2f", exit.x, exit.y, exit.z));
		context.waitFor(mc -> ClientState.phase == RoundPhase.ENDING, 60);
		check(context.computeOnClient(mc -> mc.gameMode.getPlayerMode() == GameType.SPECTATOR), "an escaped player watches");
		NextbotChase.LOGGER.info("[test] escape: escaped through the exit, round over");
		context.waitFor(mc -> ClientState.phase == RoundPhase.LOBBY, 20 * 15);
		context.waitTicks(5);
		check(server.computeOnServer(srv -> escapeMarkers(srv, "display")).isEmpty(), "the exit should be cleaned up");
		check(context.computeOnClient(mc -> mc.gameMode.getPlayerMode() == GameType.ADVENTURE), "back to Adventure after the round");
		config.botSpeed = speed;

		// And back.
		server.runCommand("nextbot map overworld");
		context.waitFor(mc -> mc.level != null && mc.level.dimension() == net.minecraft.world.level.Level.OVERWORLD, 200);
		NextbotChase.LOGGER.info("[test] megastructure: back in the Overworld");
	}

	/** A flung body flies, lands on the ground without falling through, and stays in one piece. */
	private void ragdollPhysics(ClientGameTestContext context) {
		double[] start = context.computeOnClient(mc -> new double[] {mc.player.getX(), mc.player.getY(), mc.player.getZ()});
		context.runOnClient(mc -> Ragdolls.spawn(new CaughtPayload("test", mc.player.getUUID(), mc.player.position().add(0, 0, 2),
				0, new Vec3(0, 0.45, 0.5), false)));
		context.waitTicks(80);
		RagdollEntity body = context.computeOnClient(mc -> Ragdolls.bodies().get(Ragdolls.bodies().size() - 1));
		double flown = context.computeOnClient(mc -> Math.hypot(body.getX() - start[0], body.getZ() - start[2]));
		double lowest = context.computeOnClient(mc -> body.lowestY());
		double spine = context.computeOnClient(mc -> body.joint(RagdollEntity.HEAD, 1).distanceTo(body.joint(RagdollEntity.PELVIS, 1)));
		boolean resting = context.computeOnClient(mc -> body.isResting());
		NextbotChase.LOGGER.info("[test] ragdoll: flew {} blocks, lowest point {} (ground {}), head-pelvis {}, resting {}",
				fmt(flown), fmt(lowest), fmt(start[1]), fmt(spine), resting);
		check(flown > 3, "the body should be flung away, it moved " + fmt(flown));
		check(lowest > start[1] - 0.3, "the body should lie on the ground, not sink into it (lowest " + fmt(lowest) + ")");
		check(Math.abs(spine - 1.25) < 0.25, "the body should stay in one piece (head to pelvis " + fmt(spine) + ")");
		// And it comes to rest instead of jittering forever.
		int restTicks = context.waitFor(mc -> body.isResting(), 20 * 10);
		NextbotChase.LOGGER.info("[test] ragdoll came to rest {} ticks later", restTicks);
		context.runOnClient(mc -> Ragdolls.clear());

		// A close look: a gentle toss right in front of the camera.
		context.runOnClient(mc -> {
			mc.player.setYRot(0);
			mc.player.setXRot(35);
			Ragdolls.spawn(new CaughtPayload("test", mc.player.getUUID(), mc.player.position().add(0, 0, 2.5), 90,
					new Vec3(0.05, 0.3, 0.08), false));
		});
		context.waitTicks(8);
		context.takeScreenshot("nb-06-ragdoll-flying");
		context.waitTicks(50);
		context.takeScreenshot("nb-06-ragdoll-landed");
		context.runOnClient(mc -> Ragdolls.clear());
	}

	/**
	 * Hiding in a water pit behind a 2-block wall doesn't save you either: the nextbot jumps the wall and swims in.
	 */
	private void walledPit(ClientGameTestContext context, TestSingleplayerContext singleplayer) {
		// Fresh, flat ground away from the other tests' blocks (superflat: you stand at y -60).
		singleplayer.getServer().runCommand("execute as @a at @s run tp @s ~60 -60 ~");
		context.waitTicks(20);
		int[] p = context.computeOnClient(mc -> new int[] {mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ()});
		String c = p[0] + " " + p[1] + " " + p[2];
		java.util.function.BiFunction<int[], int[], String> box = (a, b) -> (p[0] + a[0]) + " " + (p[1] + a[1]) + " " + (p[2] + a[2])
				+ " " + (p[0] + b[0]) + " " + (p[1] + b[1]) + " " + (p[2] + b[2]);
		var server = singleplayer.getServer();
		server.runCommand("fill " + box.apply(new int[] {-3, 0, -3}, new int[] {3, 1, 3}) + " minecraft:stone");
		server.runCommand("fill " + box.apply(new int[] {-2, 0, -2}, new int[] {2, 3, 2}) + " minecraft:air");
		server.runCommand("fill " + box.apply(new int[] {-1, -3, -1}, new int[] {1, -1, 1}) + " minecraft:water");
		server.runCommand("tp @a " + p[0] + ".5 " + (p[1] - 2.5) + " " + p[2] + ".5");
		context.waitTicks(10);
		int before = DeathCam.startedCount;
		server.runCommand("execute as @a at @s run nextbot spawn");
		for (int i = 0; i < 12 && DeathCam.startedCount == before; i++) {
			String where = context.computeOnClient(mc -> {
				NextbotEntity bot = null;
				for (Entity e : mc.level.entitiesForRendering()) {
					if (e instanceof NextbotEntity n) {
						bot = n;
					}
				}
				return bot == null ? "no bot" : String.format("bot %.1f %.1f %.1f player %.1f %.1f %.1f", bot.getX(), bot.getY(),
						bot.getZ(), mc.player.getX(), mc.player.getY(), mc.player.getZ());
			});
			NextbotChase.LOGGER.info("[test] pit: {}", where);
			context.waitTicks(40);
		}
		context.waitFor(mc -> DeathCam.startedCount > before, 20 * 5);
		NextbotChase.LOGGER.info("[test] walled pit: caught");
		server.runCommand("kill @e[type=nextbotchase:nextbot]");
		server.runCommand("fill " + box.apply(new int[] {-3, -3, -3}, new int[] {3, 1, 3}) + " minecraft:air");
		server.runCommand("fill " + box.apply(new int[] {-3, -3, -3}, new int[] {3, -1, 3}) + " minecraft:stone");
		server.runCommand("tp @a " + c);
		context.runOnClient(mc -> Ragdolls.clear());
		context.waitTicks(70); // let the death cam finish
	}

	/** Standing in a pond doesn't save you anymore. */
	private void waterRound(ClientGameTestContext context, TestSingleplayerContext singleplayer) {
		NextbotConfig.get().headStartSeconds = 2;
		singleplayer.getServer().runCommand("execute as @a at @s run fill ~-4 ~-2 ~-4 ~4 ~-1 ~4 minecraft:water");
		singleplayer.getServer().runCommand("execute as @a at @s run tp @s ~ ~-1.5 ~");
		context.waitTicks(20);
		check(context.computeOnClient(mc -> mc.player.isInWater()), "player should be in the pond");
		context.takeScreenshot("nb-07-in-water");

		int deathCamsBefore = DeathCam.startedCount;
		singleplayer.getServer().runCommand("nextbot start survive 60 1");
		context.waitFor(mc -> ClientState.phase == RoundPhase.RUNNING, 20 * 10);
		context.waitTicks(30);
		faceNearestBot(context);
		context.waitTicks(2);
		context.takeScreenshot("nb-08-hunting");

		// Nextbots walk, they don't teleport: when the player is suddenly far away (well beyond the simulation
		// distance), the nextbot keeps the ground under it running and keeps walking after them.
		String home = context.computeOnClient(mc -> mc.player.getX() + " " + mc.player.getY() + " " + mc.player.getZ());
		double[] before = singleplayer.getServer().computeOnServer(server -> {
			NextbotEntity bot = server.overworld().getEntities(net.nextbotchase.registry.ModEntities.NEXTBOT, b -> true).get(0);
			return new double[] {bot.getX(), bot.getZ()};
		});
		singleplayer.getServer().runCommand("execute as @a at @s run tp @s ~200 ~ ~");
		for (int i = 0; i < 4; i++) {
			context.waitTicks(20);
			String state = singleplayer.getServer().computeOnServer(server -> {
				var bots = server.overworld().getEntities(net.nextbotchase.registry.ModEntities.NEXTBOT, b -> true);
				ServerPlayer p = server.getPlayerList().getPlayers().get(0);
				StringBuilder b = new StringBuilder("phase=" + net.nextbotchase.game.ChaseGame.get().phase() + " player="
						+ fmt(p.getX()) + "," + fmt(p.getZ()) + " spectator=" + p.isSpectator() + " bots=" + bots.size());
				for (NextbotEntity bot : bots) {
					b.append(" [").append(fmt(bot.getX())).append(",").append(fmt(bot.getZ())).append(" removed=")
							.append(bot.getRemovalReason()).append("]");
				}
				return b.toString();
			});
			NextbotChase.LOGGER.info("[test] far: {}", state);
		}
		double walked = singleplayer.getServer().computeOnServer(server -> {
			var bots = server.overworld().getEntities(net.nextbotchase.registry.ModEntities.NEXTBOT, b -> true);
			return bots.isEmpty() ? -1 : Math.hypot(bots.get(0).getX() - before[0], bots.get(0).getZ() - before[1]);
		});
		NextbotChase.LOGGER.info("[test] with the player 200 blocks away, the nextbot walked {} blocks in 4 s", fmt(walked));
		check(walked > 15, "a nextbot far from every player should keep walking (not freeze), it moved " + fmt(walked));
		singleplayer.getServer().runCommand("tp @a " + home);
		context.waitTicks(20);

		for (int i = 0; i < 20 && !context.computeOnClient(mc -> ClientState.caught); i++) {
			String where = context.computeOnClient(mc -> {
				NextbotEntity bot = nearestBot(mc);
				return bot == null ? "no bot" : String.format("bot %.1f %.1f %.1f player %.1f %.1f %.1f water=%s",
						bot.getX(), bot.getY(), bot.getZ(), mc.player.getX(), mc.player.getY(), mc.player.getZ(), bot.isInWater());
			});
			NextbotChase.LOGGER.info("[test] chasing: {}", where);
			context.waitTicks(40);
		}
		context.waitFor(mc -> ClientState.caught, 20);
		int lasted = context.computeOnClient(mc -> ClientState.ticksLeft);
		NextbotChase.LOGGER.info("[test] caught in the pond, {} ticks left", lasted);
		context.waitTicks(1);
		check(DeathCam.startedCount > deathCamsBefore, "the death cam should start when caught");
		check(!context.computeOnClient(mc -> Ragdolls.bodies().isEmpty()), "the caught player's body should be flung");
		context.waitTicks(12);
		check(context.computeOnClient(mc -> DeathCam.isActive()), "the death cam should follow the body");
		context.takeScreenshot("nb-10-death-cam");
		context.waitTicks(40);
		check(context.computeOnClient(mc -> ClientState.phase == RoundPhase.LOBBY || DeathCam.isActive()),
				"the death cam should stay on the body until the round ends");
		context.waitFor(mc -> ClientState.phase == RoundPhase.LOBBY, 20 * 15);
		context.waitTicks(10);
		check(context.computeOnClient(mc -> mc.gameMode.getPlayerMode() == GameType.ADVENTURE), "back to Adventure after the round");
		check(context.computeOnClient(mc -> Ragdolls.bodies().isEmpty()), "bodies should be cleared when the round ends");
		check(!context.computeOnClient(mc -> DeathCam.isActive()), "the death cam should end with the round");
		context.takeScreenshot("nb-11-lobby");
	}

	private static long countMobs(Minecraft mc) {
		long count = 0;
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e instanceof Mob && !(e instanceof NextbotEntity)) {
				count++;
			}
		}
		return count;
	}

	private static NextbotEntity nearestBot(Minecraft mc) {
		NextbotEntity nearest = null;
		for (Entity entity : mc.level.entitiesForRendering()) {
			if (entity instanceof NextbotEntity bot
					&& (nearest == null || bot.distanceToSqr(mc.player) < nearest.distanceToSqr(mc.player))) {
				nearest = bot;
			}
		}
		if (nearest == null) {
			throw new AssertionError("no nextbot found");
		}
		return nearest;
	}

	private static void faceNearestBot(ClientGameTestContext context) {
		context.runOnClient(mc -> {
			NextbotEntity bot = nearestBot(mc);
			mc.player.lookAt(EntityAnchorArgument.Anchor.EYES, bot.position().add(0, bot.getBotSize() / 2, 0));
		});
	}

	private static String fmt(double v) {
		return String.format("%.2f", v);
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
