package net.nextbotchase;

import net.fabricmc.api.ModInitializer;
import net.nextbotchase.command.NextbotCommand;
import net.nextbotchase.game.ChaseGame;
import net.nextbotchase.game.ModeRules;
import net.nextbotchase.game.SettingsSync;
import net.nextbotchase.network.ModNetworking;
import net.nextbotchase.registry.ModEntities;
import net.nextbotchase.world.ModWorldgen;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class NextbotChase implements ModInitializer {
	public static final String MOD_ID = "nextbotchase";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		ModEntities.register();
		ModWorldgen.register();
		ModNetworking.register();
		ModeRules.register();
		ChaseGame.register();
		SettingsSync.register();
		NextbotCommand.register();
		LOGGER.info("Nextbot Chase loaded. Run!");
	}
}
