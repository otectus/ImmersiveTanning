package com.otectus.immersivetanning.client;

import com.otectus.immersivetanning.ImmersiveTanning;
import com.otectus.immersivetanning.client.renderer.LeatherworkersBenchRenderer;
import com.otectus.immersivetanning.client.renderer.TannersRackRenderer;
import com.otectus.immersivetanning.client.renderer.TannersVatRenderer;
import com.otectus.immersivetanning.client.station.FocusKeys;
import com.otectus.immersivetanning.client.station.StationShots;
import com.otectus.immersivetanning.client.station.WorkArmPose;
import com.otectus.immersivetanning.item.ProcessedHideItem;
import com.otectus.immersivetanning.network.ClientPayloadHandler;
import com.otectus.immersivetanning.network.ModNetwork;
import com.otectus.immersivetanning.network.packet.BenchOffersPacket;
import com.otectus.immersivetanning.network.packet.OperatorPosePacket;
import com.otectus.immersivetanning.network.packet.StationAckPacket;
import com.otectus.immersivetanning.network.packet.StationEffectPacket;
import com.otectus.immersivetanning.network.packet.StationFocusPacket;
import com.otectus.immersivetanning.network.packet.StationNoticePacket;
import com.otectus.immersivetanning.network.packet.StationStrokePacket;
import com.otectus.immersivetanning.network.packet.WorkResultPacket;
import com.otectus.immersivetanning.registry.ModBlockEntities;
import com.otectus.immersivetanning.registry.ModItems;
import net.minecraft.client.renderer.item.ItemProperties;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/** Client-only entrypoint and mod-bus registration. Loaded only on the client distribution. */
@Mod(value = ImmersiveTanning.MOD_ID, dist = Dist.CLIENT)
public final class ClientSetup {

    public ClientSetup(IEventBus modBus) {
        ModNetwork.registerClientHandler(new ClientPayloadHandler() {
            @Override public void focus(StationFocusPacket packet) { ClientPacketHandler.focus(packet); }
            @Override public void ack(StationAckPacket packet) { ClientPacketHandler.ack(packet); }
            @Override public void stroke(StationStrokePacket packet) { ClientPacketHandler.stroke(packet); }
            @Override public void offers(BenchOffersPacket packet) { ClientPacketHandler.offers(packet); }
            @Override public void result(WorkResultPacket packet) { ClientPacketHandler.result(packet); }
            @Override public void stationEffect(StationEffectPacket packet) { ClientPacketHandler.stationEffect(packet); }
            @Override public void stationNotice(StationNoticePacket packet) { ClientPacketHandler.stationNotice(packet); }
            @Override public void pose(OperatorPosePacket packet) { ClientPacketHandler.pose(packet); }
        });
        modBus.addListener(ClientSetup::onClientSetup);
        modBus.addListener(ClientSetup::onRegisterRenderers);
        modBus.addListener(ClientSetup::onRegisterClientExtensions);
        modBus.addListener(StationNotices::register);
        modBus.addListener(FocusKeys::register);
        modBus.addListener(ClientSetup::onReloadListeners);
    }

    private static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            for (ProcessedHideItem item : new ProcessedHideItem[]{ModItems.SCRAPED_HIDE.get(), ModItems.WET_TANNED_HIDE.get()}) {
                ItemProperties.register(item, ImmersiveTanning.id("size"),
                        (stack, level, entity, seed) -> ProcessedHideItem.data(stack).size().ordinal() / 2F);
            }
        });
    }

    private static void onReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(new StationShots());
    }

    private static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModBlockEntities.TANNERS_RACK.get(), TannersRackRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.TANNERS_VAT.get(), TannersVatRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.LEATHERWORKERS_BENCH.get(), LeatherworkersBenchRenderer::new);
    }

    private static void onRegisterClientExtensions(RegisterClientExtensionsEvent event) {
        event.registerItem(WorkArmPose.TOOL, ModItems.TANNERS_KNIFE.get(), ModItems.AWL.get());
    }
}
