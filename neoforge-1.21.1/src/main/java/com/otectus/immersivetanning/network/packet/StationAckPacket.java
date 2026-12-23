package com.otectus.immersivetanning.network.packet;

import com.otectus.immersivetanning.ImmersiveTanning;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * The server's answer to one command, to its sender only: the sequence it answers, whether it was accepted, why not,
 * and the station's work revision afterwards, so the client can settle its prediction on the authoritative state.
 */
public record StationAckPacket(BlockPos pos, int sequence, boolean accepted, int code, int revision) implements CustomPacketPayload {
    public static final Type<StationAckPacket> TYPE = new Type<>(ImmersiveTanning.id("station_ack"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StationAckPacket> STREAM_CODEC =
            StreamCodec.of((buf, pkt) -> pkt.encode(buf), StationAckPacket::decode);

    public static final int OK = 0;
    public static final int STALE = 1;
    public static final int REFUSED = 2;
    public static final int NO_TOOL = 3;
    public static final int NOT_OWNER = 4;
    public static final int WRONG_STAGE = 5;
    public static final int OUT_OF_PLACE = 6;
    public static final int NO_MATERIAL = 7;
    public static final int OUT_OF_ORDER = 8;

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public void encode(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeVarInt(sequence);
        buf.writeBoolean(accepted);
        buf.writeVarInt(code);
        buf.writeVarInt(revision);
    }

    public static StationAckPacket decode(RegistryFriendlyByteBuf buf) {
        return new StationAckPacket(buf.readBlockPos(), buf.readVarInt(), buf.readBoolean(), buf.readVarInt(), buf.readVarInt());
    }
}
