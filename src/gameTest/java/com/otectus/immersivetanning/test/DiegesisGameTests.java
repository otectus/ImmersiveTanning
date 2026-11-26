package com.otectus.immersivetanning.test;

import com.otectus.immersivetanning.ImmersiveTanning;
import com.otectus.immersivetanning.blockentity.TannersRackBlockEntity;
import com.otectus.immersivetanning.compat.diegesis.DiegesisSupport;
import com.otectus.immersivetanning.hide.HideData;
import com.otectus.immersivetanning.hide.HideSize;
import com.otectus.immersivetanning.registry.ModBlocks;
import com.otectus.immersivetanning.registry.ModItems;
import com.otectus.immersivetanning.work.WorkAction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import static com.otectus.immersivetanning.test.TestSupport.STATION;

/**
 * The optional Diegesis integration, on the server: with a supported release loaded (the tests are {@link DiegesisSessions})
 * and without, where asking for a session changes nothing. Names no Diegesis type, so it loads either way.
 */
@GameTestHolder(ImmersiveTanning.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DiegesisGameTests {

    /** A run finds the Diegesis it was given and what becomes of it: used, not there, or left alone as unsupported. */
    @GameTest(template = "empty")
    public static void diegesisIsAsThisRunExpects(GameTestHelper h) {
        boolean loaded = ModList.get().isLoaded(DiegesisSupport.MOD_ID);
        DiegesisSupport.State expected = DiegesisSupport.State.valueOf(System.getProperty("immersive_tanning.gametest.diegesis",
                loaded ? "ready" : "absent").toUpperCase(Locale.ROOT));
        h.assertTrue(DiegesisSupport.state() == expected, "Diegesis was to be " + expected + ": " + DiegesisSupport.summary());
        h.assertTrue(loaded == (expected != DiegesisSupport.State.ABSENT) && loaded == (DiegesisSupport.version() != null), "It is loaded: " + loaded);
        boolean used = expected == DiegesisSupport.State.READY;
        h.assertTrue(DiegesisSupport.available() == used && DiegesisSupport.summary().contains(used ? "presents the cinematic view" : "built-in camera"),
                DiegesisSupport.summary());
        h.succeed();
    }

    /** Automation is never shown a view, and asking for one costs it nothing. */
    @GameTest(template = "empty")
    public static void fakePlayersAreNeverShownAView(GameTestHelper h) {
        h.setBlock(STATION, ModBlocks.TANNERS_RACK.get());
        FakePlayer player = TestSupport.player(h);
        TestSupport.Operator op = TestSupport.operate(h, player);
        op.act(WorkAction.PRESENT, 1);
        h.assertTrue(!DiegesisSupport.hasTicket(player.getUUID()) && !op.lease.hosted(), "A fake player holds no ticket");
        h.assertTrue(op.station.lease(player.getUUID()) == op.lease, "and keeps its lease");
        op.act(WorkAction.RELEASE);
        h.succeed();
    }

    @GameTestGenerator
    public static Collection<TestFunction> profile() {
        List<TestFunction> tests = new ArrayList<>();
        if (!DiegesisSupport.available()) {
            tests.add(test("without_it_asking_changes_nothing", DiegesisGameTests::withoutItAskingChangesNothing));
            return tests;
        }
        tests.add(test("stations_are_shared_and_empty", DiegesisSessions::stationsAreSharedAndEmpty));
        tests.add(test("a_session_opens_once_on_its_ticket", DiegesisSessions::aSessionOpensOnceOnItsTicket));
        tests.add(test("a_ticket_is_for_one_player_station_and_lease", DiegesisSessions::aTicketIsForOnePlayerStationAndLease));
        tests.add(test("a_ticket_runs_out", DiegesisSessions::aTicketRunsOut));
        tests.add(test("admission_asks_the_rules_again", DiegesisSessions::admissionAsksTheRulesAgain));
        tests.add(test("a_protected_station_opens_no_session", DiegesisSessions::aProtectedStationOpensNoSession));
        tests.add(test("watchers_have_sessions_of_their_own", DiegesisSessions::watchersHaveSessionsOfTheirOwn));
        tests.add(test("the_library_ending_a_session_ends_the_view", DiegesisSessions::theLibraryEndingASessionEndsTheView));
        tests.add(test("a_view_handed_over_outlives_its_session", DiegesisSessions::aViewHandedOverOutlivesItsSession));
        tests.add(test("every_end_of_a_lease_ends_its_session", DiegesisSessions::everyEndOfALeaseEndsItsSession));
        tests.add(test("the_next_station_takes_the_session_along", DiegesisSessions::theNextStationTakesTheSessionAlong));
        tests.add(test("nothing_said_through_the_library_changes_a_station", DiegesisSessions::nothingSaidThroughTheLibraryChangesAStation));
        tests.add(test("a_watching_mod_hears_and_is_never_asked", DiegesisSessions::aWatchingModHearsAndIsNeverAsked));
        return tests;
    }

    private static TestFunction test(String name, Consumer<GameTestHelper> body) {
        return new TestFunction("defaultBatch", "diegesisgametests." + name, ImmersiveTanning.MOD_ID + ":empty", 100, 0L, true, body);
    }

    /** The same commands from the same player, on a server without the library: refused, and the work goes on. */
    private static void withoutItAskingChangesNothing(GameTestHelper h) {
        h.setBlock(STATION, ModBlocks.TANNERS_RACK.get());
        TannersRackBlockEntity rack = (TannersRackBlockEntity) h.getBlockEntity(STATION);
        rack.mountRaw(HideData.raw(HideSize.SMALL, null));
        ServerPlayer player = TestSupport.connected(h, "NoLibrary");
        player.getInventory().add(new ItemStack(ModItems.TANNERS_KNIFE.get()));
        TestSupport.Operator op = TestSupport.operate(h, player);
        op.act(WorkAction.PRESENT, 1);
        h.assertTrue(!DiegesisSupport.hasTicket(player.getUUID()) && !op.lease.hosted(), "There is nothing to be admitted to");
        op.act(WorkAction.PRESENT, 0);
        h.assertTrue(rack.lease(player.getUUID()) == op.lease, "The lease is untouched");
        TestSupport.fleshCarefully(op, rack);
        h.assertTrue(rack.mode() == TannersRackBlockEntity.Mode.SCRAPED, "and the hide can be worked, got " + rack.mode());
        op.act(WorkAction.RELEASE);
        h.assertTrue(rack.lease(player.getUUID()) == null, "and left");
        h.succeed();
    }

    private DiegesisGameTests() {}
}
