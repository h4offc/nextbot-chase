package net.nextbotchase.network;

import java.util.UUID;

import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import net.nextbotchase.NextbotChase;

/**
 * Server -> client: a player got caught by the nextbot {@code botId}. Every client nearby flings that player's
 * body (a ragdoll) from {@code pos} with {@code fling} (blocks per tick). {@code you} is true for the player who was
 * caught (their camera follows the body).
 */
public record CaughtPayload(String botId, UUID player, Vec3 pos, float yaw, Vec3 fling, boolean you)
		implements CustomPacketPayload {
	public static final Type<CaughtPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(NextbotChase.MOD_ID, "caught"));

	public static final StreamCodec<FriendlyByteBuf, CaughtPayload> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeUtf(p.botId, 64);
				UUIDUtil.STREAM_CODEC.encode(buf, p.player);
				buf.writeVec3(p.pos);
				buf.writeFloat(p.yaw);
				buf.writeVec3(p.fling);
				buf.writeBoolean(p.you);
			},
			buf -> new CaughtPayload(buf.readUtf(64), UUIDUtil.STREAM_CODEC.decode(buf), buf.readVec3(), buf.readFloat(),
					limit(buf.readVec3()), buf.readBoolean()));

	/** A broken or hostile packet must not fling a body to the moon. */
	private static Vec3 limit(Vec3 v) {
		double len = v.length();
		return len > 3 || Double.isNaN(len) ? Vec3.ZERO : v;
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
