package net.nextbotchase.test;

import java.util.Properties;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.nextbotchase.NextbotChase;
import net.nextbotchase.client.ClientState;
import net.nextbotchase.client.bots.ClientBots;
import net.nextbotchase.client.movement.SourceMovement;
import net.nextbotchase.client.ragdoll.DeathCam;
import net.nextbotchase.client.ragdoll.Ragdolls;
import net.nextbotchase.config.NextbotConfig;
import net.nextbotchase.game.RoundPhase;
import net.nextbotchase.world.ModWorldgen;

/**
 * Plays on a real dedicated server (started in the test, with nextbot-mode=true in server.properties): what a player
 * on a server gets, permissions, movement without rubber-banding, a round with ragdolls, and /nextbot map.
 */
public class DedicatedServerGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (ShowcaseGameTest.ENABLED) {
			return;
		}
		Properties properties = new Properties();
		properties.setProperty("nextbot-mode", "true");
		properties.setProperty("server-port", "25577"); // leave 25565 free for a real server running alongside
		try (TestDedicatedServerContext server = context.worldBuilder().createServer(properties);
				TestServerConnection connection = server.connect()) {
			connection.getClientWorld().waitForChunksRender();
			context.waitFor(mc -> ClientState.modeEnabled, 200);
			log("joined a dedicated Nextbot server");

			// Everything a player needs comes from the server.
			context.waitFor(mc -> {
				ClientBots.Bot bot = ClientBots.get("test");
				return bot != null && bot.textures != null;
			}, 200);
			check(context.computeOnClient(mc -> mc.gameMode.getPlayerMode() == GameType.ADVENTURE), "players should be in Adventure");
			check(context.computeOnClient(mc -> ClientState.settings.botSpeed()) == NextbotConfig.get().botSpeed,
					"the server's settings should arrive");
			log("settings and nextbot pictures arrived");

			// Only operators may change the settings.
			check(!ClientState.canEditSettings, "a normal player should not be allowed to change settings");
			String name = context.computeOnClient(mc -> mc.player.getGameProfile().name());
			server.runCommand("op " + name); // while online: the menu must unlock without rejoining or reloading
			context.waitFor(mc -> ClientState.canEditSettings, 100);
			log("operator " + name + " may change the settings");
			server.runCommand("deop " + name);
			context.waitFor(mc -> !ClientState.canEditSettings, 100);
			server.runCommand("op " + name);
			context.waitFor(mc -> ClientState.canEditSettings, 100);
			log("op / deop while online reach the player right away");

			// Bunny hopping on a server: no rubber-banding (the server agrees where we are).
			context.runOnClient(mc -> mc.player.setYRot(0));
			context.getInput().holdKey(o -> o.keyUp);
			context.getInput().holdKey(o -> o.keySprint);
			context.getInput().holdKey(o -> o.keyJump);
			double peak = 0;
			for (int i = 0; i < 60; i++) {
				context.waitTick();
				peak = Math.max(peak, context.computeOnClient(mc -> SourceMovement.horizontalSpeed(mc.player)));
			}
			context.getInput().releaseKey(o -> o.keyJump);
			context.getInput().releaseKey(o -> o.keyUp);
			context.getInput().releaseKey(o -> o.keySprint);
			context.waitTicks(30);
			double[] client = context.computeOnClient(mc -> new double[] {mc.player.getX(), mc.player.getY(), mc.player.getZ()});
			double[] onServer = server.computeOnServer(srv -> {
				ServerPlayer p = srv.getPlayerList().getPlayers().get(0);
				return new double[] {p.getX(), p.getY(), p.getZ()};
			});
			double drift = Math.sqrt(Math.pow(client[0] - onServer[0], 2) + Math.pow(client[1] - onServer[1], 2)
					+ Math.pow(client[2] - onServer[2], 2));
			log("bunny hopping peaked at " + fmt(peak) + " b/s; client and server positions differ by " + fmt(drift));
			check(peak > 5.0, "bunny hopping should work on a server, peak " + fmt(peak));
			check(drift < 0.5, "the server should accept our movement (no rubber-banding), off by " + fmt(drift));

			// A round: caught, flung, death cam, and back on the shared spawn.
			NextbotConfig.get().headStartSeconds = 1;
			int before = DeathCam.startedCount;
			server.runCommand("nextbot start survive 60 1");
			context.waitFor(mc -> ClientState.phase == RoundPhase.RUNNING, 20 * 10);
			context.waitFor(mc -> DeathCam.startedCount > before, 20 * 60);
			check(!context.computeOnClient(mc -> Ragdolls.bodies().isEmpty()), "the caught player's body should be flung");
			log("caught by a nextbot on the server, ragdoll and death cam work");
			context.waitFor(mc -> ClientState.phase == RoundPhase.LOBBY, 20 * 15);
			context.waitTicks(20);
			double[] spawn = server.computeOnServer(srv -> {
				var pos = srv.getRespawnData().globalPos().pos();
				return new double[] {pos.getX() + 0.5, pos.getZ() + 0.5};
			});
			double[] after = context.computeOnClient(mc -> new double[] {mc.player.getX(), mc.player.getZ()});
			check(Math.abs(after[0] - spawn[0]) < 1 && Math.abs(after[1] - spawn[1]) < 1, "after the round we should be on the shared spawn");
			check(context.computeOnClient(mc -> mc.gameMode.getPlayerMode() == GameType.ADVENTURE), "back to Adventure after the round");
			log("back on the shared spawn after the round");

			// /nextbot map on a server.
			server.runCommand("nextbot map megastructure");
			context.waitFor(mc -> mc.level != null && mc.level.dimension() == ModWorldgen.MEGASTRUCTURE, 200);
			context.waitTicks(40);
			context.takeScreenshot("nb-server-megastructure");
			server.runCommand("nextbot map overworld");
			context.waitFor(mc -> mc.level != null && mc.level.dimension() == Level.OVERWORLD, 200);
			log("/nextbot map works on the server");

			// An Escape round on the server: keys, the exit and escaping all reach the player.
			context.waitTicks(40);
			NextbotConfig config = NextbotConfig.get();
			double speed = config.botSpeed;
			config.botSpeed = 2.0;
			config.escapeKeys = 2;
			server.runCommand("nextbot start escape 120 1");
			context.waitFor(mc -> ClientState.phase == RoundPhase.RUNNING && ClientState.keysTotal == 2, 20 * 10);
			for (double[] k : server.computeOnServer(srv -> NextbotClientGameTest.escapeMarkers(srv, "item_display"))) {
				server.runCommand(String.format(java.util.Locale.ROOT, "tp @a %.2f %.2f %.2f", k[0], k[1] - 0.7, k[2]));
				context.waitTicks(10);
			}
			context.waitFor(mc -> ClientState.keysFound == 2 && ClientState.exit != null, 60);
			var exit = context.computeOnClient(mc -> ClientState.exit);
			server.runCommand(String.format(java.util.Locale.ROOT, "tp @a %.2f %.2f %.2f", exit.x, exit.y, exit.z));
			context.waitFor(mc -> ClientState.escaped, 60);
			context.waitFor(mc -> ClientState.phase == RoundPhase.LOBBY, 20 * 15);
			config.botSpeed = speed;
			log("escape round on the server: keys found, exit opened, escaped");
		}
	}

	private static void log(String message) {
		NextbotChase.LOGGER.info("[server-test] {}", message);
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
