package com.otectus.immersivetanning.compat.diegesis;

import com.otectus.immersivetanning.blockentity.StationBlockEntity;
import com.otectus.immersivetanning.work.StationLease;
import com.otectus.immersivetanning.work.StationLeases;
import com.otectus.immersivetanning.work.WorkRules;
import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.state.SlotRef;
import com.pockyl.diegesis.api.state.StationSchema;
import com.pockyl.diegesis.api.state.TankContents;
import com.pockyl.diegesis.api.station.StationContext;
import com.pockyl.diegesis.api.station.StationLogic;
import com.pockyl.diegesis.api.station.StationType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * The three stations as Diegesis stations: presentation sessions and nothing else. A player's lease stays the only
 * permission to work, and every command, tool, material and result goes through Immersive Tanning's own packets.
 * <ul>
 *     <li><b>Empty schema.</b> No slots, tanks, controls, outputs, seats or actions of the library's; the {@link Rules}
 *     refuse whatever a client sends through it anyway.</li>
 *     <li><b>Shared, never exclusive.</b> Who operates and who watches is the lease's business, so a watcher's session
 *     must not be refused by the library.</li>
 *     <li><b>One ticket, one session.</b> The {@linkplain #admits open condition} is false on the server but for a ticket
 *     {@linkplain #issue issued} to a lease holder who asked to be shown the view ({@code WorkAction.PRESENT}, checked
 *     like any command). It is for that player, station and lease, is used up by the first request whatever comes of it,
 *     and runs out after a few seconds. On the client it is false but for the moment the client host begins the session
 *     of its own view, so using a station's block always reaches the station itself.</li>
 *     <li><b>Reach.</b> More than any configured {@code maxStationDistance}: the lease's own checks decide.</li>
 * </ul>
 * Only public {@code com.pockyl.diegesis.api} types. Reached only through {@link DiegesisSupport}, with the library there.
 */
final class HostedSessions {
    /** Blocks: the largest {@code maxStationDistance} (32) and the height of the eyes over the feet it is measured from. */
    static final double REACH = 36.0;
    /** How long an unused ticket stays valid, in server ticks. */
    static final int TICKET_TICKS = 100;

    private record Ticket(ResourceKey<Level> dimension, BlockPos pos, int lease, long expires) {}

    private static final Map<HostedStation, StationType> TYPES = new EnumMap<>(HostedStation.class);
    /** Server thread only. */
    private static final Map<UUID, Ticket> TICKETS = new HashMap<>();
    private static volatile Predicate<BlockPos> clientGate = pos -> false;

    /** Registers the stations with the library; from the mod constructor, the same on both sides. */
    static void register() {
        for (HostedStation station : HostedStation.values()) {
            TYPES.put(station, Diegesis.station(station.id())
                    .block(station.block())
                    .schema(StationSchema.EMPTY)
                    // Authored facing north and turned by the block's facing, as StationFrame turns everything else.
                    .orientation(StationType.Orientation.BLOCK)
                    .reach(REACH)
                    .openWhen(HostedSessions::admits)
                    .logic(context -> new Rules())
                    .register());
        }
    }

    static StationType type(HostedStation station) {
        return TYPES.get(station);
    }

    static void setClientGate(Predicate<BlockPos> gate) {
        clientGate = gate;
    }

    // ------------------------------------------------------------------ admission

    /** The library's open condition, on both sides. */
    private static boolean admits(Player player, BlockPos pos, BlockState state) {
        if (player.level().isClientSide()) return clientGate.test(pos);
        if (!(player instanceof ServerPlayer sp)) return false;
        Ticket ticket = TICKETS.remove(sp.getUUID());
        if (ticket == null || !ticket.pos().equals(pos) || ticket.dimension() != sp.level().dimension()
                || sp.server.getTickCount() > ticket.expires()) {
            return false;
        }
        StationBlockEntity station = station(sp.level(), pos);
        StationLease lease = station == null ? null : station.lease(sp.getUUID());
        return lease != null && lease.id == ticket.lease() && WorkRules.canWork(sp, station);
    }

    /** Lets this player's client begin one session for the view of this lease. */
    static void issue(ServerPlayer player, StationBlockEntity station, StationLease lease) {
        TICKETS.put(player.getUUID(), new Ticket(player.level().dimension(), station.getBlockPos().immutable(), lease.id,
                player.server.getTickCount() + (long) TICKET_TICKS));
    }

    static void withdraw(UUID player) {
        TICKETS.remove(player);
    }

    static boolean hasTicket(UUID player) {
        return TICKETS.containsKey(player);
    }

    static void clear() {
        TICKETS.clear();
    }

    // ------------------------------------------------------------------ endings

    /** Ends a player's session at a station, if they have one there. */
    static void close(ServerLevel level, BlockPos pos, UUID player) {
        ServerPlayer user = user(level, pos, player);
        if (user != null) Diegesis.close(user);
    }

    @Nullable
    static ServerPlayer user(ServerLevel level, BlockPos pos, UUID player) {
        StationContext station = Diegesis.activeStation(level, pos).orElse(null);
        if (station == null) return null;
        for (Player user : station.users()) if (user.getUUID().equals(player) && user instanceof ServerPlayer sp) return sp;
        return null;
    }

    /** The library ended a session: the view it presented ends with it, unless it was handed to the built-in camera first. */
    private static void ended(ServerPlayer player, BlockPos pos) {
        StationBlockEntity station = station(player.level(), pos);
        StationLease lease = station == null ? null : station.lease(player.getUUID());
        if (lease == null || !lease.hosted()) return;
        lease.setHosted(false);
        StationLeases.end(player, null);
    }

    @Nullable
    private static StationBlockEntity station(Level level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockEntity(pos) instanceof StationBlockEntity station ? station : null;
    }

    /**
     * What the library may do at a station: show it. Opening marks the lease as hosted, closing ends the view, and every
     * request to move, pour, turn or press something is refused. There is no {@code tick}: the block entities keep their
     * own time, with or without anyone watching.
     */
    private static final class Rules implements StationLogic {
        @Override
        public void onOpen(StationContext context, Player player) {
            StationBlockEntity station = station(context.level(), context.pos());
            StationLease lease = station == null ? null : station.lease(player.getUUID());
            if (lease != null) lease.setHosted(true); // there is one, or it would not have been admitted
        }

        @Override
        public void onClose(StationContext context, Player player) {
            if (player instanceof ServerPlayer sp) ended(sp, context.pos());
        }

        @Override
        public boolean mayPlace(StationContext context, Player player, SlotRef slot, ItemStack stack) {
            return false;
        }

        @Override
        public boolean mayTake(StationContext context, Player player, SlotRef slot) {
            return false;
        }

        @Override
        public ItemStack takeOutput(StationContext context, Player player, String output) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean mayPour(StationContext context, Player player, String from, String to, TankContents liquid) {
            return false;
        }
    }

    private HostedSessions() {}
}
