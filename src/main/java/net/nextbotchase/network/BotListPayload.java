package net.nextbotchase.network;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.nextbotchase.NextbotChase;

/** Server -> client: the nextbots this server uses. Their files follow as {@link BotAssetPayload}s. */
public record BotListPayload(int version, List<Entry> bots) implements CustomPacketPayload {
	public record Entry(String id, String name, float size, boolean gif, boolean hasChaseSound, boolean hasCaughtSound) {
	}

	public static final Type<BotListPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(NextbotChase.MOD_ID, "bot_list"));

	public static final StreamCodec<FriendlyByteBuf, BotListPayload> CODEC = StreamCodec.of(
			(buf, p) -> {
				buf.writeVarInt(p.version);
				buf.writeVarInt(p.bots.size());
				for (Entry e : p.bots) {
					buf.writeUtf(e.id, 64);
					buf.writeUtf(e.name, 128);
					buf.writeFloat(e.size);
					buf.writeBoolean(e.gif);
					buf.writeBoolean(e.hasChaseSound);
					buf.writeBoolean(e.hasCaughtSound);
				}
			},
			buf -> {
				int version = buf.readVarInt();
				int count = Math.min(buf.readVarInt(), 512);
				List<Entry> list = new ArrayList<>(count);
				for (int i = 0; i < count; i++) {
					list.add(new Entry(buf.readUtf(64), buf.readUtf(128), buf.readFloat(), buf.readBoolean(),
							buf.readBoolean(), buf.readBoolean()));
				}
				return new BotListPayload(version, list);
			});

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
