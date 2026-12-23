package com.otectus.immersivetanning.network;

import com.otectus.immersivetanning.network.packet.BenchOffersPacket;
import com.otectus.immersivetanning.network.packet.OperatorPosePacket;
import com.otectus.immersivetanning.network.packet.StationAckPacket;
import com.otectus.immersivetanning.network.packet.StationCommandPacket;
import com.otectus.immersivetanning.network.packet.StationEffectPacket;
import com.otectus.immersivetanning.network.packet.StationFocusPacket;
import com.otectus.immersivetanning.network.packet.StationNoticePacket;
import com.otectus.immersivetanning.network.packet.StationStrokePacket;
import com.otectus.immersivetanning.network.packet.WorkResultPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

/**
 * Small, purpose-specific payloads. Clients report intents only (one validated {@link StationCommandPacket} envelope);
 * the server owns every outcome. Protocol 3 (1.3 / 1.4) uses station commands, focus leases, acknowledgements and
 * relays for watchers; a client and server of different protocols are refused at login.
 */
public final class ModNetwork {
    public static final String VERSION = "3";

    @Nullable
    private static volatile ClientPayloadHandler clientHandler;

    public static void registerClientHandler(ClientPayloadHandler handler) {
        clientHandler = handler;
    }

    public static void toServer(CustomPacketPayload packet) {
        PacketDistributor.sendToServer(packet);
    }

    public static void toPlayer(ServerPlayer player, CustomPacketPayload packet) {
        if (!(player instanceof FakePlayer) && player.connection != null) {
            PacketDistributor.sendToPlayer(player, packet);
        }
    }

    public static void toTrackingChunk(ServerLevel level, BlockPos pos, CustomPacketPayload packet) {
        PacketDistributor.sendToPlayersTrackingChunk(level, new ChunkPos(pos), packet);
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(VERSION);
        // Server -> client
        registrar.playToClient(StationFocusPacket.TYPE, StationFocusPacket.STREAM_CODEC,
                (pkt, ctx) -> handleClient(ctx, h -> h.focus(pkt)));
        registrar.playToClient(StationAckPacket.TYPE, StationAckPacket.STREAM_CODEC,
                (pkt, ctx) -> handleClient(ctx, h -> h.ack(pkt)));
        registrar.playToClient(StationStrokePacket.TYPE, StationStrokePacket.STREAM_CODEC,
                (pkt, ctx) -> handleClient(ctx, h -> h.stroke(pkt)));
        registrar.playToClient(BenchOffersPacket.TYPE, BenchOffersPacket.STREAM_CODEC,
                (pkt, ctx) -> handleClient(ctx, h -> h.offers(pkt)));
        registrar.playToClient(WorkResultPacket.TYPE, WorkResultPacket.STREAM_CODEC,
                (pkt, ctx) -> handleClient(ctx, h -> h.result(pkt)));
        registrar.playToClient(StationEffectPacket.TYPE, StationEffectPacket.STREAM_CODEC,
                (pkt, ctx) -> handleClient(ctx, h -> h.stationEffect(pkt)));
        registrar.playToClient(StationNoticePacket.TYPE, StationNoticePacket.STREAM_CODEC,
                (pkt, ctx) -> handleClient(ctx, h -> h.stationNotice(pkt)));
        // Client -> server
        registrar.playToServer(StationCommandPacket.TYPE, StationCommandPacket.STREAM_CODEC,
                StationCommandPacket::handleServer);
        // Bidirectional: operator's tool pose -> server -> watchers.
        registrar.playBidirectional(OperatorPosePacket.TYPE, OperatorPosePacket.STREAM_CODEC,
                (pkt, ctx) -> {
                    if (ctx.flow().isServerbound()) {
                        OperatorPosePacket.handleServer(pkt, ctx);
                    } else {
                        handleClient(ctx, h -> h.pose(pkt));
                    }
                });
    }

    private static void handleClient(IPayloadContext context, Consumer<ClientPayloadHandler> call) {
        if (!FMLEnvironment.dist.isClient()) return;
        context.enqueueWork(() -> {
            ClientPayloadHandler handler = clientHandler;
            if (handler != null) call.accept(handler);
        });
    }

    private ModNetwork() {}
}
