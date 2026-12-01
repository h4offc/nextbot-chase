package net.nextbotchase.client;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.nextbotchase.config.NextbotConfig;
import net.nextbotchase.game.ChaseMode;
import net.nextbotchase.network.SettingsPayload;
import net.nextbotchase.game.ModeRules;
import net.nextbotchase.game.RoundPhase;
import net.nextbotchase.network.StatePayload;
import net.nextbotchase.client.ragdoll.Ragdolls;

/** What the client currently knows about the Nextbot world, from the server's state packets. */
public final class ClientState {
	public static boolean modeEnabled;
	public static RoundPhase phase = RoundPhase.LOBBY;
	public static ChaseMode mode;
	public static int ticksLeft;
	public static int alive;
	public static int total;
	public static int bots;
	public static boolean caught;
	/** Escape: whether we got out, keys found / to find, and where the exit is once it's open. */
	public static boolean escaped;
	public static int keysFound;
	public static int keysTotal;
	@Nullable
	public static Vec3 exit;
	/** Escape: the key closest to us, while keys are left. */
	@Nullable
	public static Vec3 nearestKey;
	/** The server's settings (everyone on the server uses these) and whether we may change them. */
	public static NextbotConfig.Values settings = new NextbotConfig().values();
	public static boolean canEditSettings;

	private ClientState() {
	}

	public static void update(StatePayload p) {
		if (p.modeEnabled() && !modeEnabled) {
			// Hide any pop-ups that appeared while joining.
			Minecraft.getInstance().getToastManager().clear();
		}
		modeEnabled = p.modeEnabled();
		ModeRules.clientEnabled = p.modeEnabled();
		RoundPhase[] phases = RoundPhase.values();
		RoundPhase previous = phase;
		phase = p.phase() >= 0 && p.phase() < phases.length ? phases[p.phase()] : RoundPhase.LOBBY;
		if (previous != RoundPhase.LOBBY && phase == RoundPhase.LOBBY) {
			Ragdolls.clear(); // round over: clear the bodies away
		}
		mode = ChaseMode.byId(p.mode());
		ticksLeft = p.ticksLeft();
		alive = p.alive();
		total = p.total();
		bots = p.bots();
		caught = p.caught();
		escaped = p.escaped();
		keysFound = p.keysFound();
		keysTotal = p.keysTotal();
		exit = p.exit().orElse(null);
		nearestKey = p.nearestKey().orElse(null);
	}

	public static void updateSettings(SettingsPayload p) {
		settings = p.values();
		canEditSettings = p.canEdit();
	}

	public static void reset() {
		settings = new NextbotConfig().values();
		canEditSettings = false;
		modeEnabled = false;
		ModeRules.clientEnabled = false;
		phase = RoundPhase.LOBBY;
		mode = null;
		ticksLeft = 0;
		alive = 0;
		total = 0;
		bots = 0;
		caught = false;
		escaped = false;
		keysFound = 0;
		keysTotal = 0;
		exit = null;
		nearestKey = null;
	}
}
