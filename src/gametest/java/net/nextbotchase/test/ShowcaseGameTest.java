package net.nextbotchase.test;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.nextbotchase.NextbotChase;
import net.nextbotchase.bots.BotDefinition;
import net.nextbotchase.bots.BotLibrary;
import net.nextbotchase.client.ClientState;
import net.nextbotchase.client.bots.ClientBots;
import net.nextbotchase.client.config.BotEditScreen;
import net.nextbotchase.client.config.BotListScreen;
import net.nextbotchase.client.config.NextbotSettingsScreen;
import net.nextbotchase.client.ragdoll.DeathCam;
import net.nextbotchase.client.worldcreation.NextbotWorldCreation;
import net.nextbotchase.config.NextbotConfig;
import net.nextbotchase.entity.NextbotEntity;
import net.nextbotchase.game.ChaseGame;
import net.nextbotchase.game.RoundPhase;
import net.nextbotchase.registry.ModEntities;
import net.nextbotchase.world.MegastructureGenerator;
import net.nextbotchase.world.ModWorldgen;

/**
 * Not a test: records the screenshots and the chase clip for the Modrinth page.
 * Only runs with {@code gradlew runClientGameTest -Pshowcase}; output goes to build/run/clientGameTest/showcase.
 */
public class ShowcaseGameTest implements FabricClientGameTest {
	public static final boolean ENABLED = Boolean.getBoolean("nextbotchase.showcase");
	private static final String SEED = "nextbot";

	private Path out;
	private Path frames;
	private final StringBuilder timings = new StringBuilder();
	private int frame;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!ENABLED) {
			return;
		}
		this.out = FabricLoader.getInstance().getGameDir().resolve("showcase");
		this.frames = this.out.resolve("frames");
		try {
			Files.createDirectories(this.frames);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		context.getInput().resizeWindow(1600, 900);
		context.runOnClient(mc -> mc.options.renderDistance().set(8));
		context.waitTicks(5);

		installBots();
		menus(context);

		try (TestSingleplayerContext world = context.worldBuilder()
				.setUseConsistentSettings(false)
				.adjustSettings(ui -> {
					ui.setSeed(SEED);
					ui.setName("Nextbot World");
					((NextbotWorldCreation) ui).nextbotchase$setNextbot(true);
				})
				.create()) {
			context.waitTicks(20 * 10); // let the terrain load and render
			context.waitFor(mc -> ClientState.modeEnabled, 200);
			context.waitFor(mc -> {
				for (String id : List.of("toothy", "watcher", "gloom")) {
					ClientBots.Bot bot = ClientBots.get(id);
					if (bot == null || bot.textures == null) {
						return false;
					}
				}
				return true;
			}, 200);
			outdoors(context, world);
			chase(context, world);
			context.waitFor(mc -> ClientState.phase == RoundPhase.LOBBY, 20 * 20);
			context.waitTicks(20);
			megastructure(context, world);
			escape(context, world);
		}
		try {
			Files.writeString(this.frames.resolve("timings.txt"), this.timings);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		NextbotChase.LOGGER.info("[showcase] done: {} frames in {}", this.frame, this.out);
	}

	/** Three original nextbots (drawn for the showcase) instead of the plain "test" one. */
	private void installBots() {
		try {
			for (BotDefinition def : BotLibrary.loadAll()) {
				if (!def.id.equals("test")) {
					BotLibrary.delete(def);
				}
			}
			Path dir = Files.createTempDirectory("nextbot-showcase");
			add(dir, "toothy.png", "Toothy", 2.4);
			add(dir, "watcher.png", "Watcher", 2.2);
			add(dir, "gloom.gif", "Gloom", 2.2);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static void add(Path dir, String file, String name, double size) throws IOException {
		Path copy = dir.resolve(file);
		try (InputStream in = ShowcaseGameTest.class.getResourceAsStream("/showcase/" + file)) {
			Files.copy(in, copy, StandardCopyOption.REPLACE_EXISTING);
		}
		BotDefinition def = BotLibrary.create(copy);
		def.name = name;
		def.size = size;
		BotLibrary.save(def);
	}

	private void menus(ClientGameTestContext context) {
		context.runOnClient(mc -> CreateWorldScreen.openFresh(mc, () -> mc.setScreen(new TitleScreen())));
		context.waitForScreen(CreateWorldScreen.class);
		context.waitTicks(5);
		for (int i = 0; i < 3; i++) {
			context.clickScreenButton("selectWorld.gameMode");
		}
		context.runOnClient(mc -> ((CreateWorldScreen) mc.screen).getUiState().setName("Nextbot World"));
		context.waitTicks(5);
		shot(context, "create-world");
		context.clickScreenButton("gui.cancel");
		context.waitForScreen(TitleScreen.class);

		context.setScreen(() -> new NextbotSettingsScreen(null));
		context.waitTicks(5);
		shot(context, "settings");
		context.clickScreenButton("nextbotchase.settings.manage_bots");
		context.waitForScreen(BotListScreen.class);
		context.waitTicks(10);
		shot(context, "nextbots");
		context.runOnClient(mc -> {
			BotDefinition toothy = BotLibrary.loadAll().stream().filter(b -> b.id.equals("toothy")).findFirst().orElseThrow();
			mc.setScreen(new BotEditScreen((BotListScreen) mc.screen, toothy));
		});
		context.waitTicks(10);
		shot(context, "edit-nextbot");
		context.runOnClient(mc -> mc.screen.onClose());
		context.runOnClient(mc -> mc.screen.onClose());
		context.runOnClient(mc -> mc.screen.onClose());
		context.waitTicks(2);
	}

	/** The nextbots standing in a normal landscape. */
	private void outdoors(ClientGameTestContext context, TestSingleplayerContext world) {
		world.getServer().runCommand("gamemode creative @a"); // creative players aren't hunted: the nextbots hold still
		// Open grassland reads better than the forest the world starts in.
		BlockPos plains = world.getServer().computeOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			var found = server.overworld().findClosestBiome3d(b -> b.is(Biomes.PLAINS), player.blockPosition(), 4000, 32, 64);
			return found == null ? null : found.getFirst();
		});
		if (plains != null) {
			world.getServer().runCommand("tp @p " + plains.getX() + " 140 " + plains.getZ());
			context.waitTicks(20 * 12);
		}
		// Find a dry, flat patch of land with room in front, and put the player and the nextbots there.
		String spot = world.getServer().computeOnServer(server -> {
			ServerLevel level = server.overworld();
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			int px = player.getBlockX();
			int pz = player.getBlockZ();
			int bestX = px;
			int bestZ = pz;
			int bestScore = Integer.MAX_VALUE;
			for (int cx = px - 64; cx <= px + 64; cx += 4) {
				for (int cz = pz - 64; cz <= pz + 64; cz += 4) {
					int min = Integer.MAX_VALUE;
					int max = Integer.MIN_VALUE;
					boolean wet = false;
					for (int dx = -10; dx <= 10 && !wet; dx += 2) {
						for (int dz = 0; dz <= 24; dz += 2) {
							int h = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx + dx, cz + dz);
							boolean tree = level.getHeight(Heightmap.Types.MOTION_BLOCKING, cx + dx, cz + dz) != h;
							if (tree || !level.getFluidState(new BlockPos(cx + dx, h - 1, cz + dz)).isEmpty()) {
								wet = true;
								break;
							}
							min = Math.min(min, h);
							max = Math.max(max, h);
						}
					}
					if (!wet && max - min < bestScore) {
						bestScore = max - min;
						bestX = cx;
						bestZ = cz;
					}
				}
			}
			int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bestX, bestZ);
			return bestX + " " + y + " " + bestZ;
		});
		world.getServer().runCommand("tp @p " + spot + " 0 0");
		context.waitTicks(40);
		// Clear the tall grass in front and hover a little, for a clear view.
		for (String plant : List.of("short_grass", "tall_grass", "fern", "large_fern")) {
			world.getServer().runCommand("execute at @p run fill ~-10 ~-1 ~-1 ~10 ~3 ~26 minecraft:air replace minecraft:" + plant);
		}
		context.runOnClient(mc -> {
			mc.player.getAbilities().flying = true;
			mc.player.onUpdateAbilities();
		});
		world.getServer().runCommand("execute at @p run tp @p ~ ~1.2 ~");
		context.waitTicks(10);
		context.runOnClient(mc -> {
			mc.player.setYRot(0);
			mc.player.setXRot(10);
			mc.options.hideGui = true;
		});
		// Facing +Z, so +X is to the left.
		world.getServer().runCommand("execute at @p run summon nextbotchase:nextbot ~-1 ~2 ~9");
		world.getServer().runCommand("execute at @p run summon nextbotchase:nextbot ~4.5 ~2 ~13");
		world.getServer().runCommand("execute at @p run summon nextbotchase:nextbot ~-6 ~2 ~16");
		context.waitTicks(3);
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			List<NextbotEntity> bots = new ArrayList<>(server.overworld().getEntities(ModEntities.NEXTBOT, b -> true));
			bots.sort(Comparator.comparingDouble(b -> b.distanceToSqr(player)));
			String[] ids = {"toothy", "watcher", "gloom"};
			for (int i = 0; i < bots.size() && i < ids.length; i++) {
				bots.get(i).setBot(ids[i]);
			}
		});
		context.waitTicks(60);
		shot(context, "outdoors");
		context.runOnClient(mc -> mc.options.hideGui = false);
		world.getServer().runCommand("kill @e[type=nextbotchase:nextbot]");
		context.waitTicks(5);
	}

	/** A long yellow hall up in the sky, the classic place to be chased by nextbots. */
	private void buildHall(TestSingleplayerContext world) {
		String at = "execute at @p run ";
		world.getServer().runCommand(at + "fill ~-7 198 ~-37 ~7 206 ~37 minecraft:smooth_sandstone");
		world.getServer().runCommand(at + "fill ~-6 200 ~-36 ~6 204 ~36 minecraft:air");
		world.getServer().runCommand(at + "fill ~-6 199 ~-36 ~6 199 ~36 minecraft:yellow_terracotta");
		world.getServer().runCommand(at + "fill ~-6 205 ~-36 ~6 205 ~36 minecraft:smooth_quartz");
		for (int z = -34; z <= 34; z += 5) {
			world.getServer().runCommand(at + "setblock ~-3 205 ~" + z + " minecraft:sea_lantern");
			world.getServer().runCommand(at + "setblock ~3 205 ~" + z + " minecraft:sea_lantern");
		}
		for (int z = -32; z <= 32; z += 10) {
			world.getServer().runCommand(at + "fill ~-6 200 ~" + z + " ~-4 204 ~" + z + " minecraft:smooth_sandstone");
			world.getServer().runCommand(at + "fill ~4 200 ~" + (z + 5) + " ~6 204 ~" + (z + 5) + " minecraft:smooth_sandstone");
		}
		world.getServer().runCommand("execute at @p run tp @p ~-2.5 200 ~-30 0 0");
	}

	/** Run, look back, get caught. Every tick becomes a frame of the GIF. */
	private void chase(ClientGameTestContext context, TestSingleplayerContext world) {
		buildHall(world);
		world.getServer().runCommand("gamemode adventure @a");
		context.waitTicks(10);
		context.waitTicks(40);
		NextbotConfig.get().apply(new NextbotConfig.Values(7.5, 180, 0, 1, 1, 600, true, net.nextbotchase.game.MovementMode.FULL, net.nextbotchase.game.ChaseMode.SURVIVE, 6));
		context.runOnClient(mc -> {
			mc.player.setYRot(0);
			mc.player.setXRot(0);
			mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
		});
		context.getInput().holdKey(o -> o.keyUp);
		context.getInput().holdKey(o -> o.keySprint);
		context.waitTicks(12);
		context.runOnClient(mc -> mc.gui.getChat().clearMessages(false));
		world.getServer().runCommand("nextbot start survive 180 1");

		// Part 1: running, seen from the front, with Toothy right behind.
		boolean placed = false;
		int sincePlaced = 0;
		for (int i = 0; i < 200 && sincePlaced < 28; i++) {
			if (!placed) {
				placed = world.getServer().computeOnServer(server -> {
					if (ChaseGame.get().phase() != RoundPhase.RUNNING) {
						return false;
					}
					ServerPlayer player = server.getPlayerList().getPlayers().get(0);
					List<? extends NextbotEntity> bots = server.overworld().getEntities(ModEntities.NEXTBOT, b -> true);
					if (bots.isEmpty()) {
						return false;
					}
					NextbotEntity bot = bots.get(0);
					bot.setBot("toothy");
					bot.teleportTo(player.getX() + 5.5, player.getY(), player.getZ() - 9); // off to the side, so it isn't hidden behind the player
					return true;
				});
			} else {
				sincePlaced++;
			}
			record(context, "run");
		}

		// Part 2: turn around and back away as it closes in.
		context.getInput().releaseKey(o -> o.keyUp);
		context.getInput().releaseKey(o -> o.keySprint);
		context.runOnClient(mc -> {
			mc.options.setCameraType(CameraType.FIRST_PERSON);
			mc.player.setYRot(180);
			mc.player.setXRot(-8);
		});
		context.getInput().holdKey(o -> o.keyDown);
		for (int i = 0; i < 160 && !context.computeOnClient(mc -> ClientState.caught); i++) {
			context.runOnClient(mc -> {
				// keep looking at it
				NextbotEntity bot = nearest(mc);
				if (bot != null) {
					mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
							bot.position().add(0, bot.getBotSize() * 0.55, 0));
				}
			});
			record(context, "back");
		}
		context.getInput().releaseKey(o -> o.keyDown);

		// Part 3: the death cam follows the flung body. Without the HUD, so the titles don't cover it.
		context.runOnClient(mc -> mc.options.hideGui = true);
		for (int i = 0; i < 60; i++) {
			record(context, context.computeOnClient(mc -> DeathCam.isActive()) ? "deathcam" : "after");
		}
		context.runOnClient(mc -> mc.options.hideGui = false);
	}

	/** A nextbot waiting on a catwalk across one of the Megastructure's pits. */
	private void megastructure(ClientGameTestContext context, TestSingleplayerContext world) {
		var server = world.getServer();
		server.runCommand("nextbot map megastructure");
		context.waitFor(mc -> mc.level != null && mc.level.dimension() == ModWorldgen.MEGASTRUCTURE, 200);
		server.runCommand("gamemode creative @a"); // creative players aren't hunted: the nextbot holds still
		context.waitTicks(20 * 6);
		BlockPos pit = MegastructureGenerator.findPitHall(8);
		int floor = MegastructureGenerator.FLOOR;
		server.runCommand("tp @a " + (pit.getX() + 1) + ".5 " + floor + " " + (pit.getZ() + 11) + ".9 -90 8");
		context.runOnClient(mc -> {
			mc.player.getAbilities().flying = true;
			mc.player.onUpdateAbilities();
		});
		context.waitTicks(20 * 4);
		server.runCommand("execute in nextbotchase:megastructure run summon nextbotchase:nextbot " + (pit.getX() + 13) + ".5 "
				+ floor + " " + (pit.getZ() + 12) + ".0");
		context.waitTicks(3);
		setAllBots(server, "watcher");
		context.runOnClient(mc -> mc.options.hideGui = true);
		context.waitTicks(40);
		shot(context, "megastructure");
		context.runOnClient(mc -> mc.options.hideGui = false);
		server.runCommand("kill @e[type=nextbotchase:nextbot]");
		server.runCommand("gamemode adventure @a");
		context.waitTicks(10);
	}

	/** An Escape round: a glowing key with the HUD pointing at it, then the open exit. */
	private void escape(ClientGameTestContext context, TestSingleplayerContext world) {
		var server = world.getServer();
		NextbotConfig config = NextbotConfig.get();
		config.apply(new NextbotConfig.Values(2.5, 300, 0, 1, 1, 600, true, net.nextbotchase.game.MovementMode.FULL,
				net.nextbotchase.game.ChaseMode.ESCAPE, 6));
		server.runCommand("tp @a 12.5 " + MegastructureGenerator.FLOOR + " 12.5");
		context.waitTicks(20);
		server.runCommand("nextbot start escape 300 1");
		context.waitFor(mc -> ClientState.phase == RoundPhase.RUNNING && ClientState.keysTotal > 0, 20 * 10);
		setAllBots(server, "gloom");
		context.waitTicks(80); // let the "RUN!" title fade
		server.runCommand("gamemode creative @a"); // not hunted for a moment: the nextbot holds still for the picture
		List<double[]> keys = server.computeOnServer(srv -> NextbotClientGameTest.escapeMarkers(srv, "item_display"));
		// Look at the nearest key from a few blocks away, with the nextbot coming up behind it.
		double[] key = keys.get(0);
		double kx = key[0], ky = key[1] - 0.7, kz = key[2];
		double[] view = openSide(server, kx, ky, kz, 5);
		server.runCommand(String.format(java.util.Locale.ROOT, "tp @a %.2f %.2f %.2f facing %.2f %.2f %.2f",
				view[0], ky, view[1], kx, ky + 0.35, kz));
		server.runOnServer(srv -> {
			for (NextbotEntity bot : srv.getLevel(ModWorldgen.MEGASTRUCTURE).getEntities(ModEntities.NEXTBOT, b -> true)) {
				bot.teleportTo(kx + (kx - view[0]) * 1.8, ky, kz + (kz - view[1]) * 1.8);
			}
		});
		context.waitTicks(30);
		context.runOnClient(mc -> mc.gui.getChat().clearMessages(false));
		context.waitTicks(10);
		shot(context, "escape-key");
		server.runCommand("gamemode adventure @a");

		// Collect them all, then look at the exit.
		for (double[] k : keys) {
			server.runCommand(String.format(java.util.Locale.ROOT, "tp @a %.2f %.2f %.2f", k[0], k[1] - 0.7, k[2]));
			context.waitTicks(4);
		}
		context.waitFor(mc -> ClientState.exit != null, 60);
		var exit = context.computeOnClient(mc -> ClientState.exit);
		double[] exitView = openSide(server, exit.x, exit.y, exit.z, 9);
		server.runCommand(String.format(java.util.Locale.ROOT, "tp @a %.2f %.2f %.2f facing %.2f %.2f %.2f",
				exitView[0], exit.y, exitView[1], exit.x, exit.y + 2.2, exit.z));
		server.runCommand("kill @e[type=nextbotchase:nextbot]"); // a quiet moment for the picture
		context.waitTicks(40);
		context.runOnClient(mc -> mc.gui.getChat().clearMessages(false));
		context.waitTicks(10);
		shot(context, "escape-exit");
		server.runCommand("nextbot stop");
		context.waitFor(mc -> ClientState.phase == RoundPhase.LOBBY, 100);
	}

	/** A spot {@code distance} blocks to one side of (x, y, z) with open floor in between. */
	private static double[] openSide(net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server,
			double x, double y, double z, int distance) {
		return server.computeOnServer(srv -> {
			var level = srv.getPlayerList().getPlayers().get(0).level();
			double[][] sides = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
			for (double[] d : sides) {
				boolean clear = true;
				for (int step = 1; step <= distance && clear; step++) {
					BlockPos pos = BlockPos.containing(x + d[0] * step, y, z + d[1] * step);
					clear = level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir()
							&& !level.getBlockState(pos.below()).isAir();
				}
				if (clear) {
					return new double[] {x + d[0] * distance, z + d[1] * distance};
				}
			}
			return new double[] {x + distance, z};
		});
	}

	private static void setAllBots(net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server, String id) {
		server.runOnServer(srv -> {
			for (ServerLevel level : srv.getAllLevels()) {
				for (NextbotEntity bot : level.getEntities(ModEntities.NEXTBOT, b -> true)) {
					bot.setBot(id);
				}
			}
		});
	}

	private static NextbotEntity nearest(net.minecraft.client.Minecraft mc) {
		NextbotEntity nearest = null;
		for (net.minecraft.world.entity.Entity entity : mc.level.entitiesForRendering()) {
			if (entity instanceof NextbotEntity bot
					&& (nearest == null || bot.distanceToSqr(mc.player) < nearest.distanceToSqr(mc.player))) {
				nearest = bot;
			}
		}
		return nearest;
	}

	private void record(ClientGameTestContext context, String part) {
		context.waitTick();
		// Real time of each frame: the jumpscare runs on the clock, not on game ticks.
		long now = System.nanoTime() / 1_000_000;
		context.takeScreenshot(TestScreenshotOptions.of(String.format("f%04d", this.frame))
				.disableCounterPrefix().withDestinationDir(this.frames));
		this.timings.append(this.frame).append(' ').append(part).append(' ').append(now).append('\n');
		this.frame++;
	}

	private void shot(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix().withDestinationDir(this.out));
	}
}
