package net.nextbotchase.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.nextbotchase.NextbotChase;
import net.nextbotchase.config.NextbotConfig;
import net.nextbotchase.game.MovementMode;

/**
 * Settings in both directions:
 * server -> client: the server's settings (everyone uses these), and whether this player may change them;
 * client -> server: an operator's changed settings.
 */
public record SettingsPayload(NextbotConfig.Values values, boolean canEdit) implements CustomPacketPayload {
	public static final Type<SettingsPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(NextbotChase.MOD_ID, "settings"));

	public static final StreamCodec<FriendlyByteBuf, SettingsPayload> CODEC = StreamCodec.of(
			(buf, p) -> {
				NextbotConfig.Values v = p.values;
				buf.writeDouble(v.botSpeed());
				buf.writeVarInt(v.roundSeconds());
				buf.writeVarInt(v.headStartSeconds());
				buf.writeVarInt(v.startBots());
				buf.writeVarInt(v.maxBots());
				buf.writeVarInt(v.botIntervalSeconds());
				buf.writeBoolean(v.proximityEffects());
				buf.writeVarInt(v.movement().ordinal());
				buf.writeBoolean(p.canEdit);
			},
			buf -> new SettingsPayload(new NextbotConfig.Values(buf.readDouble(), buf.readVarInt(), buf.readVarInt(),
					buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean(),
						MovementMode.byOrdinal(buf.readVarInt())).clamped(),
					buf.readBoolean()));

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
