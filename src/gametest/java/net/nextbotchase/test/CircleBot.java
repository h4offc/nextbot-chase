package net.nextbotchase.test;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.nextbotchase.NextbotChase;

/**
 * A dev-only test player for playtesting on a server: started by {@code gradlew runCircleBot}, it joins localhost
 * and bunny hops in circles forever, so you can watch how nextbots chase someone. Does nothing in normal runs.
 */
public class CircleBot implements ClientModInitializer {
	/** Degrees turned per tick: a circle of a few blocks at bunny hopping speed. */
	private static final float TURN = 6.0f;

	@Override
	public void onInitializeClient() {
		if (!Boolean.getBoolean("nextbotchase.circlebot")) {
			return;
		}
		NextbotChase.LOGGER.info("[circle bot] on: joining and hopping in circles");
		ClientTickEvents.END_CLIENT_TICK.register(CircleBot::tick);
	}

	private static void tick(Minecraft mc) {
		mc.options.pauseOnLostFocus = false; // keep playing while the window isn't focused
		if (mc.player == null) {
			return;
		}
		if (mc.screen instanceof PauseScreen) {
			mc.setScreen(null);
		}
		boolean hop = !mc.player.isSpectator() && mc.screen == null;
		mc.options.keyUp.setDown(hop);
		mc.options.keySprint.setDown(hop);
		mc.options.keyJump.setDown(hop);
		if (hop) {
			mc.player.setYRot(mc.player.getYRot() + TURN);
		}
	}
}
