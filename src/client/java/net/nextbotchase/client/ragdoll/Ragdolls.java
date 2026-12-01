package net.nextbotchase.client.ragdoll;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.nextbotchase.client.ClientState;
import net.nextbotchase.entity.RagdollEntity;
import net.nextbotchase.game.RoundPhase;
import net.nextbotchase.network.CaughtPayload;
import net.nextbotchase.registry.ModEntities;

/**
 * The flung bodies of caught players on this client. Bodies from a round stay until it ends; bodies from a test
 * nextbot outside a round vanish after a while.
 */
public final class Ragdolls {
	private static final int MAX_BODIES = 32;
	private static final int LOBBY_LIFETIME = 20 * 20;
	private static final List<RagdollEntity> BODIES = new ArrayList<>();

	private Ragdolls() {
	}

	@Nullable
	public static RagdollEntity spawn(CaughtPayload payload) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) {
			return null;
		}
		BODIES.removeIf(Entity::isRemoved);
		while (BODIES.size() >= MAX_BODIES) {
			BODIES.remove(0).discard();
		}
		boolean inRound = ClientState.phase != RoundPhase.LOBBY;
		RagdollEntity body = new RagdollEntity(ModEntities.RAGDOLL, mc.level);
		body.launch(payload.player(), payload.pos(), payload.yaw(), payload.fling(), inRound ? -1 : LOBBY_LIFETIME);
		mc.level.addEntity(body);
		BODIES.add(body);
		return body;
	}

	/** Round over (or left the world): clear the bodies away. */
	public static void clear() {
		for (RagdollEntity body : BODIES) {
			body.discard();
		}
		BODIES.clear();
	}

	/** For tests. */
	public static List<RagdollEntity> bodies() {
		BODIES.removeIf(Entity::isRemoved);
		return List.copyOf(BODIES);
	}
}
