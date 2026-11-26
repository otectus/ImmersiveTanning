package com.otectus.immersivetanning.client.compat.diegesis;

import com.mojang.serialization.JsonOps;
import com.otectus.immersivetanning.ImmersiveTanning;
import com.otectus.immersivetanning.client.station.LibraryView;
import com.otectus.immersivetanning.client.station.StationShots;
import com.otectus.immersivetanning.client.station.ViewHosts;
import com.otectus.immersivetanning.compat.diegesis.DiegesisSupport;
import com.otectus.immersivetanning.compat.diegesis.HostedStation;
import com.otectus.immersivetanning.config.ClientConfig;
import com.otectus.immersivetanning.station.StationFrame;
import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.client.DiegesisClient;
import com.pockyl.diegesis.api.client.StationBehavior;
import com.pockyl.diegesis.api.client.StationView;
import com.pockyl.diegesis.api.scene.SceneDefinition;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Diegesis as the host of a focused view ({@link ViewHosts}): a session, its camera and what comes with them (people and
 * animals in the way dissolving, camera and zoom mods giving way). Only public {@code com.pockyl.diegesis.api} types.
 *
 * <p>The library begins a session from the client's use of a block: the last listener of Forge's client block-use event, for
 * a station whose open condition holds. {@link #begin} posts that event, for a condition that holds for that one station
 * ({@link #gate}) while it does. Only the event is posted: no use is sent to the server for it, so nothing in hand is used
 * and no block is used twice whatever another mod makes of the event. The server lets the session in on the ticket the
 * client asked for just before.</p>
 *
 * <p>{@code FocusScreen} stands over the session as its child screen, so the library's own screen, input and interface are
 * never used. The library hides the HUD when a session begins; it is put back every frame, unless the player had hidden it.</p>
 */
public final class DiegesisView implements LibraryView {
    private static final long GATE_MS = 1000L;

    /** The station whose session is being begun, and until when. */
    @Nullable
    private BlockPos expected;
    private long expectedUntil;
    /** The session the server let this player in to. */
    @Nullable
    private StationView view;
    private boolean hudWasShown;
    /** Which shot the scene each shown station is bound to opens with; the views are the library's own objects. */
    private final Map<StationView, String> framing = new WeakHashMap<>();
    private final Map<HostedStation, String> registered = new EnumMap<>(HostedStation.class);

    /** From client setup. */
    public DiegesisView() {
        DiegesisSupport.setClientGate(this::gate);
        for (HostedStation station : HostedStation.values()) {
            DiegesisClient.registerBehavior(station.id(), shown -> new Behavior(station));
        }
        DiegesisClient.registerChildScreen(this::child);
        refresh();
    }

    // ------------------------------------------------------------------ sessions

    private boolean gate(BlockPos pos) {
        return pos.equals(expected) && Util.getMillis() < expectedUntil;
    }

    @Override
    public boolean begin(HostedStation station, BlockPos pos, StationShots.Task task, StationShots.Shot shot) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.player.isSpectator()) return false;
        BlockState state = mc.level.getBlockState(pos);
        if (Diegesis.stationFor(state).filter(type -> type.id().equals(station.id())).isEmpty()) return false;
        if (!register(station, task, shot)) return false;
        boolean shown = !mc.options.hideGui;
        expected = pos.immutable();
        expectedUntil = Util.getMillis() + GATE_MS;
        try {
            ForgeHooks.onRightClickBlock(mc.player, InteractionHand.MAIN_HAND, pos,
                    new BlockHitResult(Vec3.atCenterOf(pos), StationFrame.facing(state), pos, false));
        } finally {
            expected = null;
        }
        if (!at(pos)) return false;
        hudWasShown = shown;
        return true;
    }

    @Override
    public boolean busy() {
        return DiegesisClient.isFocused();
    }

    @Override
    public boolean at(BlockPos pos) {
        return DiegesisClient.isFocused() && DiegesisClient.focusedStation().map(station -> station.pos().equals(pos)).orElse(false);
    }

    @Override
    public boolean elsewhere() {
        return DiegesisClient.isFocused() && DiegesisClient.focusedStation().map(station -> !ours(station)).orElse(false);
    }

    @Override
    public boolean confirmed(BlockPos pos) {
        return view != null && view.pos().equals(pos) && view.isFocused();
    }

    @Override
    public float arrival() {
        return DiegesisClient.arrival();
    }

    @Override
    public void reset() {
        expected = null;
        view = null;
        hudWasShown = false;
    }

    private static boolean ours(StationView station) {
        return HostedStation.of(station.type().id()) != null;
    }

    // ------------------------------------------------------------------ screens and the HUD

    private boolean child(@Nullable Screen screen) {
        return DiegesisClient.focusedStation().map(station -> ours(station) && ViewHosts.child(station.pos(), screen)).orElse(false);
    }

    @Override
    public boolean ownScreen(@Nullable Screen screen) {
        return screen != null && DiegesisClient.isStationScreen(screen);
    }

    @Override
    public void frame() {
        if (!hudWasShown) return;
        if (!DiegesisClient.isFocused()) hudWasShown = false;
        else if (DiegesisClient.focusedStation().map(DiegesisView::ours).orElse(false)) Minecraft.getInstance().options.hideGui = false;
    }

    // ------------------------------------------------------------------ scenes

    @Override
    public void refresh() {
        for (HostedStation station : HostedStation.values()) {
            StationShots.Task task = HostedScenes.tasks(station).get(0);
            register(station, task, StationShots.shots(task).get(0));
        }
    }

    /** The scene of stations that appear from now on. False when it could not be made (the built-in camera is used then). */
    private boolean register(HostedStation station, StationShots.Task task, StationShots.Shot shot) {
        var parsed = SceneDefinition.CODEC.parse(JsonOps.INSTANCE, HostedScenes.json(station, shot, ClientConfig.get(ClientConfig.FOCUS_FOV)));
        SceneDefinition scene = parsed.result().orElse(null);
        if (scene == null) {
            ImmersiveTanning.LOGGER.error("Immersive Tanning: the Diegesis scene of {} is refused ({})", station.id(),
                    parsed.error().map(error -> error.message()).orElse("no reason given"));
            return false;
        }
        DiegesisClient.registerScene(station.id(), scene);
        registered.put(station, StationShots.id(task, shot));
        return true;
    }

    @Override
    public void aim(StationShots.Task task, StationShots.Shot shot) {
        if (view == null) return;
        String id = StationShots.id(task, shot);
        if (id.equals(framing.get(view))) view.glanceBack();
        else view.glance(id); // a resource pack's own scene of the station has no such glance: it frames the work itself
    }

    /** The client's side of a session: when it begins and ends, and the idle sway of its camera. */
    private final class Behavior implements StationBehavior {
        private final HostedStation station;

        Behavior(HostedStation station) {
            this.station = station;
        }

        @Override
        public void onSceneReady(StationView shown) {
            framing.put(shown, registered.get(station));
            if (shown == view) ViewHosts.opened(shown.pos()); // reloaded (F3+T) in the middle of a view
        }

        @Override
        public void onOpen(StationView shown) {
            view = shown;
            ViewHosts.opened(shown.pos());
        }

        @Override
        public void onClose(StationView shown) {
            if (view == shown) view = null;
            ViewHosts.closed(shown.pos());
        }

        @Override
        public void frame(StationView shown, float deltaSeconds) {
            if (shown != view) return;
            Vec3 sway = ViewHosts.swayFor(shown.pos()).scale(16.0);
            shown.moveCamera((float) sway.x, (float) sway.y, (float) sway.z);
        }
    }
}
