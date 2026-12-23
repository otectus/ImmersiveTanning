package com.otectus.immersivetanning.network.packet;

import com.otectus.immersivetanning.ImmersiveTanning;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** A station message for one player, shown in the persistent notice stack (or action bar when notices are off). */
public record StationNoticePacket(Component message, boolean failure) implements CustomPacketPayload {
    public static final Type<StationNoticePacket> TYPE = new Type<>(ImmersiveTanning.id("station_notice"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StationNoticePacket> STREAM_CODEC =
            StreamCodec.of((buf, pkt) -> pkt.encode(buf), StationNoticePacket::decode);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, message);
        buf.writeBoolean(failure);
    }

    public static StationNoticePacket decode(RegistryFriendlyByteBuf buf) {
        return new StationNoticePacket(ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf), buf.readBoolean());
    }
}
