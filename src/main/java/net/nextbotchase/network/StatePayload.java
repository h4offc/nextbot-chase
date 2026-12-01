package net.nextbotchase.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.nextbotchase.NextbotChase;

/**
 * Server -> client: everything the HUD needs to know about the Nextbot world and the current round.
 *
 * @param modeEnabled whether this world is in the Nextbot game mode (hides health/hunger bars)
 * @param phase       {@link net.nextbotchase.game.RoundPhase} ordinal
 * @param mode        {@link net.nextbotchase.game.ChaseMode} id, empty in the lobby
 * @param ticksLeft   time left in the current phase
 * @param alive       runners still alive
 * @param total       runners at round start
 * @param bots        nextbots currently hunting
 * @param caught      whether the receiving player has been caught this round
 */
public record StatePayload(boolean modeEnabled, int phase, String mode, int ticksLeft, int alive, int total, int bots,
		boolean caught) implements CustomPacketPayload {
	public static final Type<StatePayload> TYPE =
			new Type<>(Identifier.fromNamespaceAndPath(NextbotChase.MOD_ID, "state"));

	public static final StreamCodec<FriendlyByteBuf, StatePayload> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeBoolean(p.modeEnabled);
				buf.writeVarInt(p.phase);
				buf.writeUtf(p.mode);
				buf.writeVarInt(p.ticksLeft);
				buf.writeVarInt(p.alive);
				buf.writeVarInt(p.total);
				buf.writeVarInt(p.bots);
				buf.writeBoolean(p.caught);
			},
			buf -> new StatePayload(buf.readBoolean(), buf.readVarInt(), buf.readUtf(), buf.readVarInt(),
					buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean()));

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
