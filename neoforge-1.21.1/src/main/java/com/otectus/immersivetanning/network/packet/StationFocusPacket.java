package com.otectus.immersivetanning.network.packet;

import com.otectus.immersivetanning.ImmersiveTanning;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * The server granted a lease at a station (the client leans in to work or watch), or ended one (the client lets go,
 * showing the reason when there is one). Only the server opens focus, after a real use of the block within reach.
 */
public record StationFocusPacket(boolean open, BlockPos pos, long instance, int lease, boolean operator, boolean assisted, Component reason)
        implements CustomPacketPayload {
    public static final Type<StationFocusPacket> TYPE = new Type<>(ImmersiveTanning.id("station_focus"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StationFocusPacket> STREAM_CODEC =
            StreamCodec.of((buf, pkt) -> pkt.encode(buf), StationFocusPacket::decode);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static StationFocusPacket open(BlockPos pos, long instance, int lease, boolean operator, boolean assisted) {
        return new StationFocusPacket(true, pos, instance, lease, operator, assisted, Component.empty());
    }

    public static StationFocusPacket close(BlockPos pos, Component reason) {
        return new StationFocusPacket(false, pos, 0L, 0, false, false, reason);
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeBoolean(open);
        buf.writeBlockPos(pos);
        buf.writeLong(instance);
        buf.writeVarInt(lease);
        buf.writeBoolean(operator);
        buf.writeBoolean(assisted);
        ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, reason);
    }

    public static StationFocusPacket decode(RegistryFriendlyByteBuf buf) {
        return new StationFocusPacket(buf.readBoolean(), buf.readBlockPos(), buf.readLong(), buf.readVarInt(), buf.readBoolean(),
                buf.readBoolean(), ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf));
    }
}
