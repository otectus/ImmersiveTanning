package com.otectus.immersivetanning.client.station;

import com.mojang.blaze3d.vertex.PoseStack;
import com.otectus.immersivetanning.ImmersiveTanning;
import com.otectus.immersivetanning.client.render.WorkHands;
import com.otectus.immersivetanning.config.ClientConfig;
import com.otectus.immersivetanning.station.StationFrame;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.joml.Matrix4f;

/**
 * The client hooks of station focus: its tick, the pointer matrices, field of view and camera angles (applied last,
 * so focus is the one owner), no vanilla first-person hands, crosshair or block outline while working, a subtle
 * outline on the part under the cursor, and a clean slate whenever the level changes or the player disconnects.
 */
@EventBusSubscriber(modid = ImmersiveTanning.MOD_ID, value = Dist.CLIENT)
public final class FocusEvents {

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        StationFocus.tick();
        WorkSounds.tick();
        ClientWork.sweep();
    }

    @SubscribeEvent
    public static void onRenderStage(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            WorkHands.beginFrame();
            PointerRay.capture(event.getProjectionMatrix(), new Matrix4f(event.getModelViewMatrix()), event.getCamera().getPosition());
            StationFocus.verifyCamera(event.getCamera().getPosition());
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            outline(event.getPoseStack(), event.getCamera().getPosition());
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            WorkHands.endFrame();
        }
    }

    /** A subtle outline on the hovered part (stronger with high contrast or large targets). */
    private static void outline(PoseStack pose, Vec3 camera) {
        if (FocusCoordinatorBridge.hasOtherOwner(StationFocus.OWNER_ID)) return;
        StationFocus.Session s = StationFocus.session();
        if (s == null || s.behavior().gestureActive()) return;
        StationBehavior.Target t = s.behavior().hovered();
        if (t == null || !t.enabled()) return;
        AABB box = t.box();
        BlockPos pos = s.pos;
        Vec3 a = StationFrame.pxToWorld(pos, s.behavior().facing(), box.minX, box.minY, box.minZ);
        Vec3 b = StationFrame.pxToWorld(pos, s.behavior().facing(), box.maxX, box.maxY, box.maxZ);
        AABB world = new AABB(a, b).move(-camera.x, -camera.y, -camera.z);
        boolean strong = ClientConfig.get(ClientConfig.HIGH_CONTRAST_MINIGAMES) || ClientConfig.get(ClientConfig.LARGE_TARGETS);
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        LevelRenderer.renderLineBox(pose, buffers.getBuffer(RenderType.lines()), world, 1F, 0.95F, 0.75F, strong ? 0.9F : 0.45F);
        buffers.endBatch(RenderType.lines());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFov(ViewportEvent.ComputeFov event) {
        if (FocusCoordinatorBridge.hasOtherOwner(StationFocus.OWNER_ID)) return;
        if (!event.usedConfiguredFov()) return;
        double fov = StationFocus.fov(event.getFOV());
        if (fov != event.getFOV()) event.setFOV(fov);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onAngles(ViewportEvent.ComputeCameraAngles event) {
        if (FocusCoordinatorBridge.hasOtherOwner(StationFocus.OWNER_ID) || !StationFocus.ownsCamera()) return;
        event.setYaw(event.getCamera().getYRot());
        event.setPitch(event.getCamera().getXRot());
        event.setRoll(0F);
    }

    @SubscribeEvent
    public static void onHand(RenderHandEvent event) {
        if (!FocusCoordinatorBridge.hasOtherOwner(StationFocus.OWNER_ID) && StationFocus.active()) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onOverlay(RenderGuiLayerEvent.Pre event) {
        if (!FocusCoordinatorBridge.hasOtherOwner(StationFocus.OWNER_ID) && StationFocus.active()
                && event.getName().equals(VanillaGuiLayers.CROSSHAIR)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onHighlight(RenderHighlightEvent.Block event) {
        if (!FocusCoordinatorBridge.hasOtherOwner(StationFocus.OWNER_ID) && StationFocus.active()) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            StationFocus.reset();
            ClientWork.clear();
        }
    }

    @SubscribeEvent
    public static void onPlayerClone(ClientPlayerNetworkEvent.Clone event) {
        StationFocus.reset();
        ClientWork.clear();
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        StationFocus.reset();
        ClientWork.clear();
    }

    private FocusEvents() {}
}
