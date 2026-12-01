package net.nextbotchase.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.nextbotchase.NextbotChase;

/** Server -> client: one piece of a nextbot's picture or sound file. */
public record BotAssetPayload(int version, String id, int kind, int part, int totalParts, byte[] data)
		implements CustomPacketPayload {
	public static final int IMAGE = 0;
	public static final int CHASE_SOUND = 1;
	public static final int CAUGHT_SOUND = 2;

	private static final int MAX_PART = 300 * 1024;

	public static final Type<BotAssetPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(NextbotChase.MOD_ID, "bot_asset"));

	public static final StreamCodec<FriendlyByteBuf, BotAssetPayload> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeVarInt(p.version);
				buf.writeUtf(p.id, 64);
				buf.writeByte(p.kind);
				buf.writeVarInt(p.part);
				buf.writeVarInt(p.totalParts);
				buf.writeByteArray(p.data);
			},
			buf -> new BotAssetPayload(buf.readVarInt(), buf.readUtf(64), buf.readByte(), buf.readVarInt(),
					buf.readVarInt(), buf.readByteArray(MAX_PART)));

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
