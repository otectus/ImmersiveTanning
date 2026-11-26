package com.otectus.immersivetanning.smoketest;

import com.otectus.immersivetanning.ImmersiveTanning;
import com.otectus.immersivetanning.blockentity.TannersRackBlockEntity;
import com.otectus.immersivetanning.client.station.StationFocus;
import com.otectus.immersivetanning.client.station.ViewHosts;
import com.otectus.immersivetanning.work.StationLease;
import com.otectus.immersivetanning.work.StationLeases;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.Map;
import java.util.UUID;

/**
 * The host's half of the two-client check ({@code -PhostLan=port}): opens its fresh world to a second client
 * ({@link ServerJoinCheck}), waits for it to lean in at a rack, leans in beside it as the watcher, sees its stroke arrive
 * and leaves before it. Either game may be without Diegesis, or have another release of it: each says who must show its own
 * view.
 */
final class LanHost {
    /** The port the world is opened on, or null in every other run. */
    @Nullable
    static final Integer PORT = Integer.getInteger("immersive_tanning.smoketest.lan");
    /** Ticks: the second client has to start. */
    private static final int GUEST_STARTS = 8000;

    private static int phase;
    private static int ticks;
    private static float coverageBefore;

    // from the server's thread
    @Nullable
    private static volatile UUID guest;
    @Nullable
    private static volatile BlockPos rack;
    private static volatile boolean guestWorks;
    private static volatile String sessions = "";
    private static volatile boolean nothingLeft;

    /** One client tick in the opened world; true once the check is over (passed or not). */
    static boolean tick(Minecraft mc, Map<String, Object> checks) {
        ticks++;
        FocusDriver.tick();
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null) {
            checks.put("lan_server", false);
            return true;
        }
        server.execute(() -> look(server));
        switch (phase) {
            case 0 -> {
                server.setUsesAuthentication(false); // development players have no accounts
                boolean open = server.publishServer(GameType.CREATIVE, true, PORT);
                checks.put("lan_opened", open);
                ImmersiveTanning.LOGGER.info("SMOKETEST the world is open on port {}", PORT);
                if (!open) return true;
                next();
            }
            case 1 -> {
                if (guestWorks) {
                    checks.put("lan_guest_works_at_a_rack", true);
                    BlockPos at = rack;
                    server.execute(() -> server.getPlayerList().getPlayer(mc.player.getUUID())
                            .teleportTo(server.overworld(), at.getX() + 2.2, at.getY(), at.getZ() + 1.4, 120F, 30F));
                    next();
                } else if (ticks > GUEST_STARTS) {
                    checks.put("lan_guest_works_at_a_rack", false);
                    return true;
                }
            }
            case 2 -> {
                if (ticks == 30) {
                    mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                            new BlockHitResult(Vec3.atCenterOf(rack).add(0, 0.5, 0), Direction.UP, rack, false));
                }
                StationFocus.Session s = StationFocus.session();
                if (ticks > 60 && s != null && FocusDriver.focusedAt(rack) && !s.operator && ServerJoinCheck.settled(rack, HostTour.LIBRARY)) {
                    checks.put("lan_watching_the_guest", true);
                    checks.put("lan_watcher_shown_by", ViewHosts.presenter() + ", " + ViewHosts.fallback());
                    checks.put("lan_sessions", sessions);
                    coverageBefore = coverage(mc);
                    ClientSmokeTest.shot(mc, "smoketest_lan_watching");
                    next();
                } else if (ticks > 240) {
                    checks.put("lan_watching_the_guest", false);
                    checks.put("lan_watcher_shown_by", ViewHosts.presenter() + ", " + ViewHosts.fallback() + ", operator " + (s == null ? "-" : s.operator));
                    return true;
                }
            }
            case 3 -> {
                if (coverage(mc) > coverageBefore) {
                    checks.put("lan_watcher_sees_the_stroke", true);
                    FocusDriver.wait(20);
                    FocusDriver.key(GLFW.GLFW_KEY_ESCAPE);
                    next();
                } else if (ticks > 1200) {
                    checks.put("lan_watcher_sees_the_stroke", false);
                    return true;
                }
            }
            case 4 -> {
                if (ticks > 40 && !StationFocus.active() && mc.screen == null) {
                    checks.put("lan_watcher_left", true);
                    checks.put("lan_guest_works_on", guestWorks);
                    next();
                } else if (ticks > 200) {
                    checks.put("lan_watcher_left", false);
                    return true;
                }
            }
            default -> {
                if (guest != null && server.getPlayerCount() == 1 && ticks > 20) {
                    checks.put("lan_nothing_left_behind", nothingLeft);
                    return true;
                }
                if (ticks > 1200) {
                    checks.put("lan_guest_left", false);
                    return true;
                }
            }
        }
        return false;
    }

    /** What the server knows of the guest (server thread). */
    private static void look(IntegratedServer server) {
        ServerPlayer host = server.getPlayerList().getPlayers().get(0);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) if (player != host) guest = player.getUUID();
        if (guest == null) return;
        GlobalPos at = StationLeases.of(guest);
        TannersRackBlockEntity station = at != null && StationLeases.at(server, at) instanceof TannersRackBlockEntity found ? found : null;
        if (station != null) rack = at.pos();
        StationLease lease = station == null ? null : station.lease(guest);
        guestWorks = lease != null && lease.operating();
        if (rack == null) return;
        ServerPlayer visitor = server.getPlayerList().getPlayer(guest);
        sessions = "guest " + session(visitor, lease) + "; host " + session(host, station == null ? null : station.lease(host.getUUID()));
        nothingLeft = StationLeases.of(guest) == null && StationLeases.of(host.getUUID()) == null
                && server.overworld().getBlockEntity(rack) instanceof TannersRackBlockEntity left && left.operator() == null && left.leases().isEmpty();
    }

    private static String session(@Nullable ServerPlayer player, @Nullable StationLease lease) {
        boolean open = player != null && net.minecraftforge.fml.ModList.get().isLoaded("diegesis") && HostProbe.inSession(player, rack);
        return "hosted " + (lease != null && lease.hosted()) + ", in a session " + open;
    }

    private static float coverage(Minecraft mc) {
        return mc.level.getBlockEntity(rack) instanceof TannersRackBlockEntity be && be.work() != null ? be.work().surface().coverage() : -1F;
    }

    private static void next() {
        phase++;
        ticks = 0;
    }

    private LanHost() {}
}
