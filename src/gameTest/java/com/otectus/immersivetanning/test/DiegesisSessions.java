package com.otectus.immersivetanning.test;

import com.otectus.immersivetanning.blockentity.StationBlockEntity;
import com.otectus.immersivetanning.blockentity.TannersRackBlockEntity;
import com.otectus.immersivetanning.compat.diegesis.DiegesisSupport;
import com.otectus.immersivetanning.compat.diegesis.HostedStation;
import com.otectus.immersivetanning.hide.HideData;
import com.otectus.immersivetanning.hide.HideSize;
import com.otectus.immersivetanning.network.packet.StationCommandPacket;
import com.otectus.immersivetanning.registry.ModBlocks;
import com.otectus.immersivetanning.registry.ModItems;
import com.otectus.immersivetanning.work.StationLease;
import com.otectus.immersivetanning.work.StationLeases;
import com.otectus.immersivetanning.work.WorkAction;
import com.otectus.immersivetanning.work.WorkCommandHandler;
import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.state.SlotRef;
import com.pockyl.diegesis.api.state.StationState;
import com.pockyl.diegesis.api.state.TankContents;
import com.pockyl.diegesis.api.station.Authority;
import com.pockyl.diegesis.api.station.StationContext;
import com.pockyl.diegesis.api.station.StationListener;
import com.pockyl.diegesis.api.station.StationLogic;
import com.pockyl.diegesis.api.station.StationType;
import com.pockyl.diegesis.impl.Listeners;
import com.pockyl.diegesis.impl.action.StationAction;
import com.pockyl.diegesis.impl.network.Packets;
import com.pockyl.diegesis.impl.server.StationManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import static com.otectus.immersivetanning.test.TestSupport.STATION;

/**
 * What a Diegesis session at a station is let in for, what ends it, and what can be done through it: nothing but being
 * shown the view. The players have connections but no channel of the library's, so sessions open through its own test seam
 * and a client's message is handed to the library where its channel would deliver it ({@code StationManager}). Library
 * internals are used by test code only. Loaded only with a supported release there ({@link DiegesisGameTests}).
 */
final class DiegesisSessions {
    private static final BlockPos NEXT = STATION.offset(2, 0, 0);

    // ------------------------------------------------------------------ fixtures

    private static TannersRackBlockEntity rack(GameTestHelper h) {
        h.setBlock(STATION, ModBlocks.TANNERS_RACK.get());
        TannersRackBlockEntity rack = (TannersRackBlockEntity) h.getBlockEntity(STATION);
        rack.mountRaw(HideData.raw(HideSize.SMALL, null));
        return rack;
    }

    private static TestSupport.Operator worker(GameTestHelper h, String name) {
        ServerPlayer player = TestSupport.connected(h, name);
        player.getInventory().add(new ItemStack(ModItems.TANNERS_KNIFE.get()));
        return TestSupport.operate(h, player);
    }

    private static boolean open(ServerPlayer player, BlockPos pos) {
        return StationManager.get(player.server).openWithoutChannelCheck(player, pos);
    }

    private static void says(ServerPlayer player, Packets.ClientPacket packet) {
        StationManager.get(player.server).handle(player, packet);
    }

    private static boolean inSession(ServerPlayer player, BlockPos pos) {
        return Diegesis.activeStation(player.serverLevel(), pos).map(station -> station.users().contains(player)).orElse(false);
    }

    /** A view the library shows: a lease, its ticket, its session. */
    private static TestSupport.Operator shown(GameTestHelper h, String name) {
        TestSupport.Operator op = worker(h, name);
        op.act(WorkAction.PRESENT, 1);
        h.assertTrue(open(op.player, op.station.getBlockPos()) && inSession(op.player, op.station.getBlockPos()) && op.lease.hosted(),
                name + " was not let in");
        return op;
    }

    private static void ended(GameTestHelper h, TestSupport.Operator op, String how) {
        h.assertTrue(!inSession(op.player, op.station.getBlockPos()), how + ": the session is still open");
        h.assertTrue(op.station.lease(op.player.getUUID()) == null && StationLeases.of(op.player.getUUID()) == null, how + ": the lease is still held");
        h.assertTrue(!DiegesisSupport.hasTicket(op.player.getUUID()), how + ": a ticket is left");
    }

    // ------------------------------------------------------------------ the tests

    static void stationsAreSharedAndEmpty(GameTestHelper h) {
        for (HostedStation station : HostedStation.values()) {
            StationType type = Diegesis.stationType(station.id()).orElseThrow();
            h.assertTrue(type.matches(station.block().get().defaultBlockState()), station + " is its block's station");
            h.assertTrue(Diegesis.stationFor(station.block().get().defaultBlockState()).orElse(null) == type, station + ": the block opens it");
            h.assertTrue(type.authority() == Authority.SERVER && type.shared() && type.orientation() == StationType.Orientation.BLOCK
                    && type.seats().isEmpty() && !type.hidesBlock() && !type.idleLogic(), station + " is an ordinary shared server station");
            h.assertTrue(type.schema().slotGroups().isEmpty() && type.schema().tanks().isEmpty() && type.schema().controls().isEmpty()
                    && type.schema().outputs().isEmpty(), station + " offers nothing to take, pour, turn or press");
            h.assertTrue(type.reach() >= 32 + 2, station + ": the library never ends a view maxStationDistance allows");
        }
        h.succeed();
    }

    static void aSessionOpensOnceOnItsTicket(GameTestHelper h) {
        TannersRackBlockEntity rack = rack(h);
        BlockPos pos = rack.getBlockPos();
        ServerPlayer stranger = TestSupport.connected(h, "Stranger");
        h.assertTrue(!open(stranger, pos) && !Diegesis.open(stranger, pos), "Nobody is let in without a lease");
        TestSupport.Operator op = worker(h, "Ticketed");
        h.assertTrue(!open(op.player, pos) && !op.lease.hosted(), "nor with a lease alone");
        op.act(WorkAction.PRESENT, 1);
        h.assertTrue(DiegesisSupport.hasTicket(op.player.getUUID()) && !op.lease.hosted(), "Asking gives a ticket, not a session");
        h.assertTrue(open(op.player, pos) && op.lease.hosted() && inSession(op.player, pos), "The ticket opens the session");
        h.assertTrue(!DiegesisSupport.hasTicket(op.player.getUUID()), "and is used up by it");
        op.act(WorkAction.PRESENT, 0);
        h.assertTrue(!open(op.player, pos) && !inSession(op.player, pos), "It can not be used again");
        op.act(WorkAction.RELEASE);
        h.succeed();
    }

    static void aTicketIsForOnePlayerStationAndLease(GameTestHelper h) {
        TannersRackBlockEntity rack = rack(h);
        h.setBlock(NEXT, ModBlocks.TANNERS_VAT.get());
        BlockPos pos = rack.getBlockPos();
        TestSupport.Operator op = worker(h, "Holder");
        TestSupport.Operator watcher = worker(h, "Watcher");
        op.act(WorkAction.PRESENT, 1);
        h.assertTrue(!open(watcher.player, pos) && DiegesisSupport.hasTicket(op.player.getUUID()), "Another player can not use it");
        h.assertTrue(!open(op.player, h.absolutePos(NEXT)) && !DiegesisSupport.hasTicket(op.player.getUUID()), "It opens no other station, and is gone for having tried");
        op.act(WorkAction.PRESENT, 1);
        int lease = op.lease.id;
        op.act(WorkAction.RELEASE);
        h.assertTrue(!DiegesisSupport.hasTicket(op.player.getUUID()) && !open(op.player, pos), "It ends with its lease");
        TestSupport.Operator again = TestSupport.operate(h, op.player);
        h.assertTrue(again.lease.id != lease && !open(op.player, pos), "and the next lease has none of its own yet");
        // The packet of the old lease, arriving late, asks for nothing.
        WorkCommandHandler.handle(op.player, new StationCommandPacket(pos, rack.instanceId(), lease, 0, 99, WorkAction.PRESENT, 0, new int[]{1},
                new short[0], new short[0], null, null));
        h.assertTrue(!DiegesisSupport.hasTicket(op.player.getUUID()), "A lease that has ended can not ask");
        StationLeases.end(again.player, null);
        StationLeases.end(watcher.player, null);
        h.succeed();
    }

    static void aTicketRunsOut(GameTestHelper h) {
        TannersRackBlockEntity rack = rack(h);
        TestSupport.Operator op = worker(h, "Late");
        op.act(WorkAction.PRESENT, 1);
        try {
            Field field = Class.forName("com.otectus.immersivetanning.compat.diegesis.HostedSessions").getDeclaredField("TICKETS");
            field.setAccessible(true);
            @SuppressWarnings("unchecked") Map<UUID, Object> tickets = (Map<UUID, Object>) field.get(null);
            Object ticket = tickets.get(op.player.getUUID());
            Constructor<?> make = ticket.getClass().getDeclaredConstructors()[0];
            make.setAccessible(true);
            // The same ticket, as it is once the server's clock has passed it.
            tickets.put(op.player.getUUID(), make.newInstance(h.getLevel().dimension(), rack.getBlockPos(), op.lease.id, h.getLevel().getServer().getTickCount() - 1L));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        h.assertTrue(!open(op.player, rack.getBlockPos()) && !op.lease.hosted(), "A ticket that has run out opens nothing");
        h.assertTrue(rack.lease(op.player.getUUID()) == op.lease, "and the view it was for goes on without a session");
        op.act(WorkAction.RELEASE);
        h.succeed();
    }

    static void admissionAsksTheRulesAgain(GameTestHelper h) {
        TannersRackBlockEntity rack = rack(h);
        BlockPos pos = rack.getBlockPos();
        TestSupport.Operator op = worker(h, "Wanderer");
        op.act(WorkAction.PRESENT, 1);
        op.player.setPos(pos.getX() + 20.5, pos.getY(), pos.getZ() + 0.5);
        h.assertTrue(!open(op.player, pos) && !op.lease.hosted(), "A player who has gone out of reach is not let in");
        op.player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 1.5);
        op.act(WorkAction.PRESENT, 1);
        op.player.setGameMode(GameType.SPECTATOR);
        h.assertTrue(!open(op.player, pos) && !op.lease.hosted(), "nor a spectator");
        op.player.setGameMode(GameType.SURVIVAL);
        StationLeases.end(op.player, null);
        h.succeed();
    }

    /** A claim or protection mod speaks through Forge's block-use event; the library asks it before it lets a session in. */
    static void aProtectedStationOpensNoSession(GameTestHelper h) {
        TannersRackBlockEntity rack = rack(h);
        BlockPos pos = rack.getBlockPos();
        TestSupport.Operator op = worker(h, "Claimed");
        Consumer<PlayerInteractEvent.RightClickBlock> claim = event -> {
            if (event.getEntity() == op.player) event.setCanceled(true);
        };
        MinecraftForge.EVENT_BUS.addListener(claim);
        try {
            op.act(WorkAction.PRESENT, 1);
            h.assertTrue(!open(op.player, pos) && !op.lease.hosted() && !inSession(op.player, pos), "A protected block opens no session");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(claim);
        }
        h.assertTrue(rack.lease(op.player.getUUID()) == op.lease, "The lease is Immersive Tanning's to give or end");
        op.act(WorkAction.RELEASE);
        h.succeed();
    }

    static void watchersHaveSessionsOfTheirOwn(GameTestHelper h) {
        TannersRackBlockEntity rack = rack(h);
        BlockPos pos = rack.getBlockPos();
        TestSupport.Operator op = shown(h, "Operator");
        TestSupport.Operator watcher = shown(h, "Observer");
        h.assertTrue(op.lease.operating() && !watcher.lease.operating(), "One works, the other watches");
        h.assertTrue(inSession(op.player, pos) && inSession(watcher.player, pos), "and both are shown the station");
        says(watcher.player, new Packets.Close());
        ended(h, watcher, "The watcher leaving");
        h.assertTrue(inSession(op.player, pos) && op.lease.hosted() && rack.lease(op.player.getUUID()) == op.lease, "ends nothing of the operator's");
        op.act(WorkAction.RELEASE);
        ended(h, op, "The operator leaving");
        h.assertTrue(Diegesis.activeStation(h.getLevel(), pos).isEmpty(), "Nothing of the library's is left at the station");
        h.succeed();
    }

    static void theLibraryEndingASessionEndsTheView(GameTestHelper h) {
        rack(h);
        TestSupport.Operator op = shown(h, "Escaper");
        says(op.player, new Packets.Close());
        ended(h, op, "The client's library leaving");
        TestSupport.Operator other = shown(h, "Moved");
        Diegesis.close(other.player);
        ended(h, other, "Another mod closing it");
        h.succeed();
    }

    /** The client's library failed, or its player chose another camera: the view goes on, only the session is over. */
    static void aViewHandedOverOutlivesItsSession(GameTestHelper h) {
        TannersRackBlockEntity rack = rack(h);
        BlockPos pos = rack.getBlockPos();
        TestSupport.Operator op = shown(h, "HandedOver");
        op.act(WorkAction.PRESENT, 0);
        h.assertTrue(!inSession(op.player, pos) && !op.lease.hosted(), "The session is over");
        says(op.player, new Packets.Close()); // the client's library, hearing of it late
        h.assertTrue(rack.lease(op.player.getUUID()) == op.lease && rack.operator().equals(op.player.getUUID()), "The view and its role go on");
        TestSupport.fleshCarefully(op, rack);
        h.assertTrue(rack.mode() == TannersRackBlockEntity.Mode.SCRAPED, "and so does the work, got " + rack.mode());
        op.act(WorkAction.PRESENT, 1);
        h.assertTrue(open(op.player, pos) && op.lease.hosted(), "It can be shown by the library again");
        op.act(WorkAction.RELEASE);
        ended(h, op, "Leaving it then");
        h.succeed();
    }

    static void everyEndOfALeaseEndsItsSession(GameTestHelper h) {
        TannersRackBlockEntity rack = rack(h);
        Map<String, Consumer<TestSupport.Operator>> ends = new java.util.LinkedHashMap<>();
        ends.put("leaving", op -> op.act(WorkAction.RELEASE));
        ends.put("logging out", op -> StationLeases.onLogout(op.player));
        ends.put("dying", op -> StationLeases.onDeath(op.player));
        ends.put("changing dimension", op -> StationLeases.onDimensionChange(op.player));
        ends.put("walking off and acting", op -> {
            op.player.setPos(op.player.getX() + 20, op.player.getY(), op.player.getZ());
            op.act(WorkAction.KEEPALIVE, 0);
        });
        ends.put("the station unloading", op -> StationLeases.stationUnloaded(op.station));
        ends.forEach((how, end) -> {
            TestSupport.Operator op = shown(h, "Leaver");
            end.accept(op);
            ended(h, op, how);
        });
        TestSupport.Operator last = shown(h, "Breaker");
        h.getLevel().destroyBlock(rack.getBlockPos(), false);
        h.assertTrue(!inSession(last.player, rack.getBlockPos()) && StationLeases.of(last.player.getUUID()) == null, "Breaking the station ends its sessions");
        h.assertTrue(Diegesis.activeStation(h.getLevel(), rack.getBlockPos()).isEmpty(), "and leaves nothing of the library's there");
        h.succeed();
    }

    static void theNextStationTakesTheSessionAlong(GameTestHelper h) {
        TannersRackBlockEntity rack = rack(h);
        h.setBlock(NEXT, ModBlocks.TANNERS_VAT.get());
        BlockPos next = h.absolutePos(NEXT);
        StationBlockEntity vat = (StationBlockEntity) h.getBlockEntity(NEXT);
        TestSupport.Operator op = shown(h, "Goer");
        // As StationFocus.navigate asks: a focus command at the next station, from the player's own place.
        WorkCommandHandler.handle(op.player, new StationCommandPacket(next, vat.instanceId(), 0, 0, 0, WorkAction.FOCUS, 0, new int[0],
                new short[0], new short[0], null, null));
        StationLease lease = vat.lease(op.player.getUUID());
        h.assertTrue(lease != null && rack.lease(op.player.getUUID()) == null && !inSession(op.player, rack.getBlockPos()), "The view moved, and its session is over");
        h.assertTrue(!lease.hosted() && !open(op.player, next), "The next view has no session until its client asks for one");
        WorkCommandHandler.handle(op.player, new StationCommandPacket(next, vat.instanceId(), lease.id, 0, 1, WorkAction.PRESENT, 0, new int[]{1},
                new short[0], new short[0], null, null));
        h.assertTrue(open(op.player, next) && lease.hosted() && inSession(op.player, next), "and then it has");
        StationLeases.end(op.player, null);
        h.assertTrue(!inSession(op.player, next), "which ends with it");
        h.succeed();
    }

    /** Everything a client can send through the library at an open station, honest or not. */
    static void nothingSaidThroughTheLibraryChangesAStation(GameTestHelper h) {
        TannersRackBlockEntity rack = rack(h);
        BlockPos pos = rack.getBlockPos();
        TestSupport.Operator op = shown(h, "Speaker");
        op.player.getInventory().setItem(9, new ItemStack(ModItems.BARK.get(), 5));
        CompoundTag before = rack.saveWithoutMetadata();
        List<ItemStack> carried = op.player.getInventory().items.stream().map(ItemStack::copy).toList();
        SlotRef slot = new SlotRef("hide", 0);
        for (StationAction action : List.of(
                new StationAction.Click(new StationAction.Target.Station(slot), 0, StationAction.ClickKind.PICKUP),
                new StationAction.Click(new StationAction.Target.Station(slot), 0, StationAction.ClickKind.SPILL),
                new StationAction.Click(new StationAction.Target.Inventory(9), 0, StationAction.ClickKind.QUICK_MOVE),
                new StationAction.Click(new StationAction.Target.Output("leather"), 0, StationAction.ClickKind.PICKUP),
                new StationAction.SetControl("lever", 1F), new StationAction.Press("seat"), new StationAction.Pour("vat", "rack", 250),
                new StationAction.Custom("flesh", new CompoundTag()),
                new StationAction.Effect(new ResourceLocation("immersive_tanning", "splash"), "", new CompoundTag()))) {
            says(op.player, new Packets.Action(pos, action));
            h.assertTrue(before.equals(rack.saveWithoutMetadata()), action + " changed the rack");
        }
        for (int i = 0; i < carried.size(); i++) {
            h.assertTrue(ItemStack.matches(carried.get(i), op.player.getInventory().items.get(i)), "slot " + i + " changed to " + op.player.getInventory().items.get(i));
        }
        h.assertTrue(op.player.inventoryMenu.getCarried().isEmpty() && inSession(op.player, pos) && rack.lease(op.player.getUUID()) == op.lease,
                "Being refused ends nothing");
        op.act(WorkAction.RELEASE);
        h.succeed();
    }

    /** Another mod's watcher: hears everything, allows everything it is asked, and fails for one player. */
    private static final class Watcher implements StationListener {
        private final Map<UUID, List<String>> heard = new ConcurrentHashMap<>();

        private List<String> of(Player player) {
            return heard.getOrDefault(player.getUUID(), List.of());
        }

        private void hear(Player player, String what) {
            heard.computeIfAbsent(player.getUUID(), id -> new CopyOnWriteArrayList<>()).add(what);
        }

        @Override
        public void onOpen(StationContext station, Player player) {
            hear(player, "open");
            if (player.getGameProfile().getName().equals("Failing")) throw new IllegalStateException("a watcher that fails (expected in this test)");
        }

        @Override
        public void onClose(StationContext station, Player player) {
            hear(player, "close");
        }

        @Override
        public boolean mayPlace(StationContext station, Player player, SlotRef slot, ItemStack stack) {
            hear(player, "mayPlace");
            return true;
        }

        @Override
        public boolean mayTake(StationContext station, Player player, SlotRef slot) {
            hear(player, "mayTake");
            return true;
        }

        @Override
        public boolean mayPour(StationContext station, Player player, String from, String to, TankContents liquid) {
            hear(player, "mayPour");
            return true;
        }
    }

    private static final Watcher WATCHER = new Watcher();

    static {
        Diegesis.addListener(HostedStation.RACK.id(), WATCHER);
    }

    /** {@code Diegesis.addListener} from another mod: it hears players come and go, and what it allows opens nothing. */
    static void aWatchingModHearsAndIsNeverAsked(GameTestHelper h) {
        TannersRackBlockEntity rack = rack(h);
        TestSupport.Operator op = shown(h, "Watched");
        h.assertTrue(WATCHER.of(op.player).equals(List.of("open")), "An open session was heard as " + WATCHER.of(op.player));
        StationType type = Diegesis.stationFor(rack.getBlockState()).orElseThrow();
        StationContext context = context(type, rack, op.player);
        StationLogic watched = Listeners.wrap(type.id(), type.logic().create(context));
        SlotRef slot = new SlotRef("hide", 0);
        h.assertTrue(!watched.mayPlace(context, op.player, slot, new ItemStack(ModItems.BARK.get())) && !watched.mayTake(context, op.player, slot)
                && !watched.mayPour(context, op.player, "a", "b", TankContents.EMPTY) && watched.takeOutput(context, op.player, "leather").isEmpty(),
                "A watcher let something through");
        h.assertTrue(WATCHER.of(op.player).equals(List.of("open")), "It was asked: " + WATCHER.of(op.player));
        op.act(WorkAction.RELEASE);
        h.assertTrue(WATCHER.of(op.player).equals(List.of("open", "close")), "The end was heard as " + WATCHER.of(op.player));
        TestSupport.Operator failing = shown(h, "Failing");
        h.assertTrue(WATCHER.of(failing.player).equals(List.of("open")), "The failing watcher was called");
        TestSupport.fleshCarefully(failing, rack);
        h.assertTrue(rack.mode() == TannersRackBlockEntity.Mode.SCRAPED, "and the view works regardless");
        failing.act(WorkAction.RELEASE);
        ended(h, failing, "Leaving it");
        h.succeed();
    }

    private static StationContext context(StationType type, StationBlockEntity station, ServerPlayer user) {
        StationState state = new StationState(type.schema());
        return new StationContext() {
            @Override
            public StationType type() {
                return type;
            }

            @Override
            public Level level() {
                return station.getLevel();
            }

            @Override
            public BlockPos pos() {
                return station.getBlockPos();
            }

            @Override
            public BlockState blockState() {
                return station.getBlockState();
            }

            @Override
            public Direction facing() {
                return Direction.NORTH;
            }

            @Override
            public StationState state() {
                return state;
            }

            @Override
            public Collection<? extends Player> users() {
                return List.of(user);
            }

            @Override
            public void effect(ResourceLocation effect, String node, CompoundTag data) {
            }
        };
    }

    private DiegesisSessions() {}
}
