package net.nextbotchase.network;

import java.util.Optional;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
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
 * @param escaped     Escape: whether the receiving player got out
 * @param keysFound   Escape: keys found so far
 * @param keysTotal   Escape: keys to find (0 outside Escape rounds)
 * @param exit        Escape: where the exit is, once it's open
 * @param nearestKey  Escape: the key closest to the receiving player, while there are keys left
 */
public record StatePayload(boolean modeEnabled, int phase, String mode, int ticksLeft, int alive, int total, int bots,
		boolean caught, boolean escaped, int keysFound, int keysTotal, Optional<Vec3> exit,
		Optional<Vec3> nearestKey) implements CustomPacketPayload {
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
				buf.writeBoolean(p.escaped);
				buf.writeVarInt(p.keysFound);
				buf.writeVarInt(p.keysTotal);
				writePos(buf, p.exit);
				writePos(buf, p.nearestKey);
			},
			buf -> new StatePayload(buf.readBoolean(), buf.readVarInt(), buf.readUtf(), buf.readVarInt(),
					buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), buf.readBoolean(),
					buf.readVarInt(), buf.readVarInt(),
					readPos(buf), readPos(buf)));

	private static void writePos(FriendlyByteBuf buf, Optional<Vec3> pos) {
		buf.writeBoolean(pos.isPresent());
		pos.ifPresent(p -> {
			buf.writeDouble(p.x);
			buf.writeDouble(p.y);
			buf.writeDouble(p.z);
		});
	}

	private static Optional<Vec3> readPos(FriendlyByteBuf buf) {
		return buf.readBoolean() ? Optional.of(new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble())) : Optional.empty();
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
