package net.nextbotchase.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.nextbotchase.NextbotChase;

/**
 * Server -> client: someone got caught at (x, y, z) by the nextbot {@code botId}.
 * {@code you} is true for the player who was caught (they get the jumpscare).
 */
public record CaughtPayload(String botId, double x, double y, double z, boolean you) implements CustomPacketPayload {
	public static final Type<CaughtPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(NextbotChase.MOD_ID, "caught"));

	public static final StreamCodec<FriendlyByteBuf, CaughtPayload> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeUtf(p.botId, 64);
				buf.writeDouble(p.x);
				buf.writeDouble(p.y);
				buf.writeDouble(p.z);
				buf.writeBoolean(p.you);
			},
			buf -> new CaughtPayload(buf.readUtf(64), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readBoolean()));

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
