package com.otectus.immersivetanning.compat.diegesis;

import com.otectus.immersivetanning.ImmersiveTanning;
import com.otectus.immersivetanning.blockentity.StationBlockEntity;
import com.otectus.immersivetanning.work.StationLease;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.ModList;
import org.apache.maven.artifact.versioning.InvalidVersionSpecificationException;
import org.apache.maven.artifact.versioning.VersionRange;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import java.util.function.Predicate;

/**
 * Diegesis (mod id {@code diegesis}), an optional library that can present the cinematic view at the stations: whether
 * it can be used, and the server's half of using it. Nothing here names one of its types; what does is
 * {@link HostedSessions} and {@code client/compat/diegesis}, reached only while {@link #available()}.
 *
 * <p>Without it, with a release outside the supported range ({@code diegesis_version_range} in gradle.properties, through
 * mods.toml), or after it failed, the stations work exactly as they do with the built-in camera: a library that is missing
 * or broken never keeps anyone from working. See docs/compat/diegesis.md.</p>
 */
public final class DiegesisSupport {
    public static final String MOD_ID = "diegesis";

    /** What became of the library in this game. */
    public enum State { ABSENT, UNSUPPORTED, READY, FAILED }

    /** Read and changed by the client and the integrated server alike. */
    private static volatile State state = State.ABSENT;

    /** From the mod constructor, on both sides: registers the stations when a supported release is installed. */
    public static void init() {
        ModContainer library = ModList.get().getModContainerById(MOD_ID).orElse(null);
        if (library == null) return;
        if (!supported(library)) {
            state = State.UNSUPPORTED;
            ImmersiveTanning.LOGGER.warn("Immersive Tanning: {}", summary());
            return;
        }
        state = State.READY;
        guard("register the stations", () -> HostedSessions.register());
        if (available()) ImmersiveTanning.LOGGER.info("Immersive Tanning: {}", summary());
    }

    private static boolean supported(ModContainer library) {
        String range = property("diegesisRange");
        try {
            return range != null && VersionRange.createFromVersionSpec(range).containsVersion(library.getModInfo().getVersion());
        } catch (InvalidVersionSpecificationException e) {
            ImmersiveTanning.LOGGER.error("Immersive Tanning: mods.toml names an invalid Diegesis range {}", range, e);
            return false;
        }
    }

    @Nullable
    private static String property(String name) {
        return ModList.get().getModContainerById(ImmersiveTanning.MOD_ID)
                .map(mod -> mod.getModInfo().getModProperties().get(name)).map(String::valueOf).orElse(null);
    }

    public static State state() {
        return state;
    }

    /** Whether the library can present views on this side. */
    public static boolean available() {
        return state == State.READY;
    }

    /** The installed version, or null when Diegesis is not installed. */
    @Nullable
    public static String version() {
        return ModList.get().getModContainerById(MOD_ID).map(mod -> mod.getModInfo().getVersion().toString()).orElse(null);
    }

    /** One line for {@code /immersive_tanning report} and the log. */
    public static String summary() {
        return switch (state) {
            case ABSENT -> "Diegesis: not installed; the built-in camera shows the stations";
            case UNSUPPORTED -> "Diegesis " + version() + ": not a supported release (" + property("diegesisRange")
                    + "); the built-in camera shows the stations";
            case READY -> "Diegesis " + version() + (version().equals(property("diegesisTested")) ? " (the tested release)"
                    : " (tested with " + property("diegesisTested") + ")") + ": presents the cinematic view at the stations";
            case FAILED -> "Diegesis " + version() + ": failed (see the log); the built-in camera shows the stations until the game restarts";
        };
    }

    // ------------------------------------------------------------------ the server's half

    /** A lease holder asked to be shown the view in the library: issues the ticket. False when that can not be. */
    public static boolean request(ServerPlayer player, StationBlockEntity station, StationLease lease) {
        if (!available() || player instanceof FakePlayer || HostedStation.of(station.getBlockState()) == null) return false;
        return guard("issue a ticket", () -> HostedSessions.issue(player, station, lease));
    }

    /** The holder's client shows the view with the built-in camera (again): the lease goes on without a session. */
    public static void handOver(ServerPlayer player, StationBlockEntity station, StationLease lease) {
        lease.setHosted(false);
        if (!available()) return;
        guard("withdraw a ticket", () -> HostedSessions.withdraw(player.getUUID()));
        close(player.serverLevel(), station.getBlockPos(), player.getUUID());
    }

    /** A lease ended: so do its ticket and its session. The lease is no longer the station's, so this can not come back. */
    public static void leaseEnded(StationBlockEntity station, StationLease lease) {
        if (!available() || !(station.getLevel() instanceof ServerLevel level)) return;
        guard("withdraw a ticket", () -> HostedSessions.withdraw(lease.player));
        if (!lease.hosted()) return;
        lease.setHosted(false);
        close(level, station.getBlockPos(), lease.player);
    }

    /** Ends a player's session at a station, if there is one. */
    static void close(ServerLevel level, BlockPos pos, UUID player) {
        if (available()) guard("close a session", () -> HostedSessions.close(level, pos, player));
    }

    public static void serverStopping() {
        if (available()) guard("forget the tickets", () -> HostedSessions.clear());
    }

    // ------------------------------------------------------------------ for the client host and the tests

    /** The client host's say in the library's open condition on this client. */
    public static void setClientGate(Predicate<BlockPos> gate) {
        HostedSessions.setClientGate(gate);
    }

    /** Whether a player holds an unused ticket. */
    public static boolean hasTicket(UUID player) {
        return available() && HostedSessions.hasTicket(player);
    }

    /**
     * Runs something that touches the library; a failure turns it off for the rest of the game and is logged once. Give it
     * lambdas, not method references: those are resolved, and can fail, before they are run.
     */
    private static boolean guard(String what, Runnable use) {
        try {
            use.run();
            return true;
        } catch (RuntimeException | LinkageError e) {
            if (state != State.FAILED) {
                state = State.FAILED;
                ImmersiveTanning.LOGGER.error("Immersive Tanning: could not {} with Diegesis {}; the built-in camera shows the stations until"
                        + " the game restarts", what, version(), e);
            }
            return false;
        }
    }

    private DiegesisSupport() {}
}
