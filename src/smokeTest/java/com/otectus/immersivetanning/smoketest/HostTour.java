package com.otectus.immersivetanning.smoketest;

import com.mojang.blaze3d.platform.InputConstants;
import com.otectus.immersivetanning.ImmersiveTanning;
import com.otectus.immersivetanning.blockentity.LeatherworkersBenchBlockEntity;
import com.otectus.immersivetanning.blockentity.StationBlockEntity;
import com.otectus.immersivetanning.blockentity.TannersRackBlockEntity;
import com.otectus.immersivetanning.block.TannersRackBlock;
import com.otectus.immersivetanning.client.compat.RecipeViewer;
import com.otectus.immersivetanning.client.station.FocusScreen;
import com.otectus.immersivetanning.client.station.StationFocus;
import com.otectus.immersivetanning.client.station.StationShots;
import com.otectus.immersivetanning.client.station.VatBehavior;
import com.otectus.immersivetanning.client.station.ViewHosts;
import com.otectus.immersivetanning.config.ClientConfig;
import com.otectus.immersivetanning.hide.HideData;
import com.otectus.immersivetanning.hide.HideSize;
import com.otectus.immersivetanning.leather.Finish;
import com.otectus.immersivetanning.minigame.FleshingSurface;
import com.otectus.immersivetanning.registry.ModBlocks;
import com.otectus.immersivetanning.registry.ModItems;
import com.otectus.immersivetanning.station.RackGeometry;
import com.otectus.immersivetanning.station.StationFrame;
import com.otectus.immersivetanning.work.StationLease;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Who shows the focused view, and what that may never change: run with Diegesis showing it and with the built-in camera
 * ({@code immersive_tanning.smoketest.host}), and the same outcomes are expected of both. Every station is shown by the
 * expected host, at its authored shot, with the HUD kept and the player's body out of it; chat, the pause menu and JEI's
 * pages come and go over the view, also when they close in the middle of a tick; the next station, another task, another
 * camera mode and a resource reload keep the picture whole; leaving gives everything back at once; and what goes wrong
 * (another mod taking the click, a protected block, a session ended from elsewhere, no room for a shot, a broken station, a
 * hit, the library failing) ends in the built-in view or in no view, never in a stuck one.
 *
 * <p>{@code -PrealKeys} adds work done with the physical keyboard alone ({@link RealKeys}).</p>
 */
@Mod.EventBusSubscriber(modid = SmokeTestAgent.MOD_ID, value = Dist.CLIENT)
public final class HostTour {
    private static final String HOST = System.getProperty("immersive_tanning.smoketest.host");
    /** Whether this run says who must show the cinematic view (the dev client does). */
    static final boolean ENABLED = HOST != null;
    /** Whether that is Diegesis. */
    static final boolean LIBRARY = "diegesis".equals(HOST);
    /** A rack of the tour's own, beside the staged ones. */
    private static final BlockPos RACK = new BlockPos(5, 0, -5);
    private static final BlockPos VAT = FocusTour.EMPTY_VAT;
    private static final BlockPos OTHER_VAT = FocusTour.FULL_VAT;
    private static final BlockPos BENCH = FocusTour.FREE_BENCH;

    private record Step(String name, int timeoutTicks, Runnable action, BooleanSupplier done) {}

    private static Map<String, Object> checks;
    private static BlockPos base;
    private static List<Step> steps = List.of();
    private static int index;
    private static int stepTicks;
    private static boolean over = true;

    // what the frames showed while sampling
    private static boolean sampling;
    @Nullable
    private static Vec3 lastCamera;
    private static double largestStep;
    private static double farthestFromStart;
    @Nullable
    private static Vec3 sampleStart;
    private static int framesWithoutHud;
    private static int framesWithBody;
    private static int framesOfOtherScreens;
    /** Every frame's camera position and field of view since sampling began. */
    private static final List<Vec3> path = new ArrayList<>();
    private static final List<Double> fovs = new ArrayList<>();

    // what other mods do in this run
    private static boolean takeClientUse;
    private static boolean protectOnServer;
    private static int clientUses;
    private static int serverUses;

    private static volatile boolean serverAnswer;
    private static volatile int serverLease;
    private static int leaseBefore;
    private static Object screenBefore;
    private static int mark;

    static void start(BlockPos origin, Map<String, Object> results, boolean failure) {
        checks = results;
        base = origin;
        steps = failure ? failureSteps() : steps();
        index = 0;
        stepTicks = 0;
        over = base == null || Minecraft.getInstance().getSingleplayerServer() == null;
        checks.put("host_tour_started" + (failure ? "_failure" : ""), !over);
    }

    static boolean running() {
        return !over;
    }

    static void tick() {
        if (over) return;
        FocusDriver.tick();
        Step step = steps.get(index);
        if (stepTicks++ == 0) step.action().run();
        boolean done = step.done().getAsBoolean();
        if (!done && stepTicks <= step.timeoutTicks()) return;
        checks.put("host_" + step.name(), done);
        if (!done) checks.put("host_" + step.name() + "_state", state());
        stepTicks = 0;
        mark = 0;
        if (++index < steps.size()) return;
        over = true;
        sampling = false;
        FocusDriver.clear();
        leave();
        ClientConfig.CAMERA_MODE.set(ClientConfig.CameraMode.CINEMATIC);
    }

    // ------------------------------------------------------------------ the steps

    private static List<Step> steps() {
        List<Step> out = new ArrayList<>();

        // ---- every station, at its shot
        out.add(new Step("rack_of_its_own", 60, () -> {
            ClientConfig.CAMERA_MODE.set(ClientConfig.CameraMode.CINEMATIC);
            onServer(player -> {
                player.serverLevel().setBlockAndUpdate(at(RACK), ModBlocks.TANNERS_RACK.get().defaultBlockState()
                        .setValue(TannersRackBlock.FACING, Direction.SOUTH));
                rackOn(player, RACK).mountRaw(HideData.raw(HideSize.LARGE, null));
                if (player.getInventory().countItem(ModItems.TANNERS_KNIFE.get()) == 0) player.getInventory().add(ModItems.TANNERS_KNIFE.get().getDefaultInstance());
            });
            standAt(RACK);
        }, () -> stepTicks > 10));
        shown(out, "rack_fleshing", RACK, StationShots.Task.FLESHING, null);
        out.add(new Step("rack_task_change_reframes_in_one_glide", 120, () -> {
            sample();
            onServer(player -> {
                TannersRackBlockEntity rack = rackOn(player, RACK);
                rack.clear();
                HideData hide = new HideData(HideSize.LARGE, 85, null);
                rack.mountWet(ModItems.WET_TANNED_HIDE.get().create(hide), hide, Finish.HARNESS);
            });
        }, () -> stepTicks > 20 && atShot(RACK, StationShots.Task.FINISHING) && host(RACK) && straight("rack_reframe")));
        out.add(new Step("rack_task_change_back", 120, () -> onServer(player -> {
            TannersRackBlockEntity rack = rackOn(player, RACK);
            rack.clear();
            rack.mountRaw(HideData.raw(HideSize.LARGE, null));
        }), () -> stepTicks > 12 && atShot(RACK, StationShots.Task.FLESHING) && host(RACK)));
        out.add(new Step("rack_leaving_gives_everything_back", 60, () -> FocusDriver.key(GLFW.GLFW_KEY_ESCAPE), HostTour::givenBack));
        out.add(new Step("opening_is_one_glide", 160, () -> standAt(VAT), () -> {
            if (stepTicks == 12) {
                sample();
                use(VAT);
            }
            return stepTicks > 44 && host(VAT) && straight("opening");
        }));
        out.add(new Step("leaving_is_one_glide", 60, () -> {
            sample();
            press(GLFW.GLFW_KEY_ESCAPE);
        }, () -> stepTicks > 24 && givenBack() && straight("leaving")));
        shown(out, "vat", VAT, StationShots.Task.VAT, "smoketest_host_vat");
        out.add(new Step("vat_hud_and_body_every_frame", 60, () -> sample(), () -> {
            if (stepTicks < 30) return false;
            sampling = false;
            checks.put("host_vat_frames_detail", framesWithoutHud + " without HUD, " + framesWithBody + " with the body, " + framesOfOtherScreens + " of other screens");
            return framesWithoutHud == 0 && framesWithBody == 0 && framesOfOtherScreens == 0;
        }));

        // ---- screens over the view
        out.add(new Step("chat_opens_over_the_view", 60, () -> {
            leaseBefore = StationFocus.session().lease;
            sample();
            press(Minecraft.getInstance().options.keyChat.getKey().getValue());
        }, () -> stepTicks > 8 && Minecraft.getInstance().screen instanceof ChatScreen && StationFocus.active() && stillAtShot(VAT)));
        out.add(new Step("chat_closes_back_to_the_work", 60, () -> press(GLFW.GLFW_KEY_ESCAPE), () -> backAtWork(VAT)));
        out.add(new Step("chat_closed_by_a_tick_returns_too", 80, () -> Minecraft.getInstance().setScreen(new ChatScreen("")), () -> {
            if (stepTicks == 8) Minecraft.getInstance().setScreen(null); // a controller mod's button, in the client tick
            return stepTicks > 10 && backAtWork(VAT);
        }));
        out.add(new Step("pause_menu_over_the_view", 80, () -> Minecraft.getInstance().setScreen(new PauseScreen(true)), () -> {
            if (stepTicks == 10) {
                checks.put("host_pause_keeps_the_view", Minecraft.getInstance().screen instanceof PauseScreen && StationFocus.active());
                press(GLFW.GLFW_KEY_ESCAPE);
            }
            return stepTicks > 14 && backAtWork(VAT);
        }));
        out.add(new Step("recipe_page_over_the_view", 120, () -> {
            checks.put("host_recipe_viewer_available", RecipeViewer.available());
            RecipeViewer.show(Items.LEATHER_BOOTS.getDefaultInstance());
        }, () -> {
            Minecraft mc = Minecraft.getInstance();
            if (stepTicks == 12) {
                checks.put("host_recipe_page_keeps_the_view", mc.screen != null && mc.screen.getClass().getName().startsWith("mezz.jei.") && StationFocus.active()
                        && stillAtShot(VAT));
                press(GLFW.GLFW_KEY_ESCAPE);
            }
            return stepTicks > 16 && backAtWork(VAT);
        }));
        out.add(new Step("the_camera_never_moved_under_them", 10, () -> {
            sampling = false;
            checks.put("host_overlay_camera_detail", "largest step " + largestStep + ", farthest " + farthestFromStart);
        }, () -> farthestFromStart < 0.03 && StationFocus.session() != null && StationFocus.session().lease == leaseBefore));
        out.add(new Step("a_resource_reload_keeps_the_view", 1200, () -> Minecraft.getInstance().reloadResourcePacks(),
                () -> stepTicks > 20 && Minecraft.getInstance().getOverlay() == null && ++mark > 20 && atShot(VAT, StationShots.Task.VAT) && host(VAT)));

        out.add(new Step("a_rebound_attack_button_presses_the_work", 60, () -> {
            Minecraft mc = Minecraft.getInstance();
            mc.options.keyAttack.setKey(InputConstants.Type.MOUSE.getOrCreate(1));
            mc.options.keyUse.setKey(InputConstants.Type.MOUSE.getOrCreate(0));
            net.minecraft.client.KeyMapping.resetMapping();
        }, () -> {
            Minecraft mc = Minecraft.getInstance();
            if (stepTicks == 4 && mc.screen instanceof FocusScreen screen) {
                float[] at = FocusDriver.gui(at(VAT), com.otectus.immersivetanning.station.VatGeometry.paddleBox().getCenter());
                if (at != null) {
                    screen.mouseMoved(at[0], at[1]);
                    screen.mouseClicked(at[0], at[1], 1);
                    screen.mouseReleased(at[0], at[1], 1);
                }
            }
            if (stepTicks < 8) return false;
            StationFocus.Session s = StationFocus.session();
            boolean taken = s != null && s.behavior() instanceof VatBehavior vat && vat.paddleInHand();
            if (s != null) s.behavior().secondary();
            mc.options.keyAttack.setToDefault();
            mc.options.keyUse.setToDefault();
            net.minecraft.client.KeyMapping.resetMapping();
            return taken;
        }));

        // ---- the next station, and camera modes
        out.add(new Step("next_station_is_one_glide", 120, () -> {
            sample();
            screenBefore = Minecraft.getInstance().screen;
            StationFocus.navigate(1);
        }, () -> {
            StationFocus.Session s = StationFocus.session();
            if (s == null || s.pos.equals(at(VAT)) || stepTicks < 14) return false;
            BlockPos relative = s.pos.subtract(base);
            if (!host(relative) || ++mark < 8) return false;
            checks.put("host_next_station_keeps_the_screen", Minecraft.getInstance().screen == screenBefore);
            return straight("next_station");
        }));
        out.add(new Step("only_one_session_is_left", 40, () -> {}, () -> {
            StationFocus.Session s = StationFocus.session();
            return s != null && onServerNow(player -> !hostedOn(player, VAT) && sessionAsExpected(player, s.pos));
        }));
        out.add(new Step("previous_station_comes_back", 120, () -> StationFocus.navigate(-1), () -> stepTicks > 14 && host(VAT) && atShot(VAT, StationShots.Task.VAT)));
        out.add(new Step("mode_to_reduced_motion_holds_the_shot", 80, () -> {
            sample();
            press(GLFW.GLFW_KEY_V);
        }, () -> {
            if (stepTicks < 16) return false;
            sampling = false;
            checks.put("host_mode_reduced_detail", "farthest " + farthestFromStart);
            return ClientConfig.get(ClientConfig.CAMERA_MODE) == ClientConfig.CameraMode.REDUCED_MOTION && ViewHosts.presenter() == ViewHosts.Presenter.BUILT_IN
                    && farthestFromStart < 0.03 && !libraryFocused() && onServerNow(player -> !hostedOn(player, VAT) && !inSession(player, VAT) && leaseOn(player, VAT) != null);
        }));
        out.add(new Step("mode_to_stationary_is_the_players_own_view", 60, () -> press(GLFW.GLFW_KEY_V), () -> stepTicks > 10
                && ClientConfig.get(ClientConfig.CAMERA_MODE) == ClientConfig.CameraMode.STATIONARY && cameraFromEyes() < 0.05 && StationFocus.stationary()));
        out.add(new Step("mode_back_to_cinematic", 80, () -> press(GLFW.GLFW_KEY_V), () -> stepTicks > 10 && host(VAT) && atShot(VAT, StationShots.Task.VAT)));

        // ---- leaving, coming back, leaving through other things
        out.add(new Step("used_again_at_once", 120, () -> {
            leave();
            use(VAT);
        }, () -> {
            if (stepTicks == 2 && !StationFocus.active()) use(VAT); // the click of a tick later, at the latest
            return stepTicks > 12 && host(VAT);
        }));
        out.add(new Step("the_inventory_key_leaves", 60, () -> press(Minecraft.getInstance().options.keyInventory.getKey().getValue()), () -> {
            if (stepTicks == 8) Minecraft.getInstance().setScreen(null);
            return stepTicks > 14 && givenBack();
        }));
        shown(out, "bench", BENCH, StationShots.Task.BENCH, "smoketest_host_bench");
        out.add(new Step("bench_stitching_reframes_in_one_glide", 120, () -> {
            sample();
            onServer(player -> benchOn(player).setJob(ClientSmokeTest.stagedJob(player, "boots", true)));
        }, () -> stepTicks > 20 && atShot(BENCH, StationShots.Task.STITCHING) && host(BENCH) && straight("bench_reframe")));
        out.add(new Step("bench_back_to_the_mat", 120, () -> onServer(player -> benchOn(player).setJob(null)),
                () -> stepTicks > 12 && atShot(BENCH, StationShots.Task.BENCH) && host(BENCH)));
        out.add(new Step("a_foreign_screen_ends_the_view", 60, () -> Minecraft.getInstance().setScreen(new net.minecraft.client.gui.screens.OptionsScreen(null,
                Minecraft.getInstance().options)), () -> {
            if (stepTicks == 8) Minecraft.getInstance().setScreen(null);
            return stepTicks > 14 && givenBack();
        }));

        // ---- an animal in the way (looked at, not judged: smoketest_host_cow_in_the_way.png)
        out.add(new Step("a_cow_walks_into_the_shot", 120, () -> {
            standAt(VAT);
        }, () -> {
            if (stepTicks == 10) use(VAT);
            if (stepTicks == 40) onServer(player -> {
                Mob cow = EntityType.COW.create(player.serverLevel());
                Vec3 spot = StationFrame.pxToWorld(at(VAT), Direction.SOUTH, 10, 12, -2);
                cow.moveTo(spot.x, spot.y, spot.z, 90F, 0F);
                cow.setNoAi(true);
                cow.setNoGravity(true);
                player.serverLevel().addFreshEntity(cow);
            });
            if (stepTicks == 60) ClientSmokeTest.shot(Minecraft.getInstance(), "smoketest_host_cow_in_the_way");
            if (stepTicks == 64) onServer(player -> player.serverLevel().getEntitiesOfClass(Mob.class, new AABB(at(VAT)).inflate(4),
                    mob -> mob.getType() == EntityType.COW).forEach(net.minecraft.world.entity.Entity::discard));
            return stepTicks > 70 && host(VAT);
        }));

        // ---- what others do to it
        if (LIBRARY) {
            out.add(new Step("a_session_ended_from_elsewhere_ends_the_view", 60, () -> onServer(HostProbe::endSession),
                    () -> givenBack() && onServerNow(player -> leaseOn(player, VAT) == null)));
            out.add(new Step("another_mod_taking_the_click_leaves_the_built_in_view", 100, () -> {
                clientUses = 0;
                serverUses = 0;
                takeClientUse = false;
                use(VAT);
                takeClientUse = true;
            }, () -> {
                if (stepTicks < 30) return false;
                takeClientUse = false;
                checks.put("host_taken_click_detail", "client " + clientUses + ", server " + serverUses + ", " + ViewHosts.fallback());
                return ViewHosts.presenter() == ViewHosts.Presenter.BUILT_IN && atShot(VAT, StationShots.Task.VAT) && serverUses == 1 && !libraryFocused()
                        && onServerNow(player -> leaseOn(player, VAT) != null);
            }));
            out.add(new Step("a_refused_session_leaves_the_built_in_view", 120, () -> {
                leave();
                protectOnServer = false;
            }, () -> {
                if (stepTicks == 6) use(VAT);
                if (stepTicks == 8) protectOnServer = true;
                if (stepTicks < 50) return false;
                protectOnServer = false;
                checks.put("host_refused_detail", String.valueOf(ViewHosts.fallback()));
                return ViewHosts.presenter() == ViewHosts.Presenter.BUILT_IN && atShot(VAT, StationShots.Task.VAT) && !libraryFocused()
                        && onServerNow(player -> leaseOn(player, VAT) != null && !hostedOn(player, VAT));
            }));
        }
        out.add(new Step("no_room_for_a_shot_is_the_players_own_view", 120, () -> {
            leave();
            onServer(player -> shotBlocks(VAT).forEach(pos -> player.serverLevel().setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState())));
        }, () -> {
            if (stepTicks == 10) use(VAT);
            if (stepTicks < 40) return false;
            boolean own = StationFocus.active() && StationFocus.stationary() && cameraFromEyes() < 0.05 && ViewHosts.presenter() == ViewHosts.Presenter.BUILT_IN;
            onServer(player -> shotBlocks(VAT).forEach(pos -> player.serverLevel().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState())));
            return own;
        }));
        out.add(new Step("a_hit_ends_the_view", 100, () -> {
            leave();
            onServer(player -> player.setGameMode(GameType.SURVIVAL));
        }, () -> {
            if (stepTicks == 12) use(VAT);
            if (stepTicks == 40) {
                checks.put("host_before_the_hit", host(VAT));
                onServer(player -> player.hurt(player.damageSources().generic(), 1F));
            }
            if (stepTicks < 50) return false;
            boolean ended = givenBack();
            if (ended) onServer(player -> {
                player.setGameMode(GameType.CREATIVE);
                player.setHealth(player.getMaxHealth());
            });
            return ended;
        }));
        shown(out, "rack_again", RACK, StationShots.Task.FLESHING, "smoketest_host_rack");
        if (RealKeys.available()) keyboard(out);
        out.add(new Step("a_broken_station_ends_the_view", 80, () -> onServer(player -> player.serverLevel().destroyBlock(at(RACK), false)),
                () -> stepTicks > 10 && givenBack()));
        return out;
    }

    /** A hide worked on the beam with nothing but the physical keyboard. */
    private static void keyboard(List<Step> out) {
        out.add(new Step("keyboard_scrapes_a_hide", 900, () -> {
            checks.put("host_keyboard_presenter", String.valueOf(ViewHosts.presenter()));
            RealKeys.tap("Tab");
        }, () -> {
            FleshingSurface surface = surface(RACK);
            if (surface == null) return false;
            if (surface.coverage() > 0.06F && stepTicks > 60) {
                RealKeys.releaseAll();
                return host(RACK);
            }
            // Tab to a patch, Space down, back and forth along its grain, Space up, and on.
            int phase = stepTicks % 60;
            if (phase == 4) RealKeys.down("space");
            if (phase == 8) RealKeys.down("Right");
            if (phase == 26) { RealKeys.up("Right"); RealKeys.down("Left"); }
            if (phase == 50) RealKeys.up("Left");
            if (phase == 52) RealKeys.up("space");
            if (phase == 56) RealKeys.tap("Tab");
            return false;
        }));
        out.add(new Step("keyboard_opens_chat_empty_and_comes_back", 120, () -> {
            sample();
            RealKeys.tap("t");
        }, () -> {
            if (stepTicks == 20) {
                checks.put("host_keyboard_chat_is_open_and_empty", Minecraft.getInstance().screen instanceof ChatScreen chat && typed(chat).isEmpty());
                RealKeys.tap("Escape");
            }
            return stepTicks > 40 && Minecraft.getInstance().screen instanceof FocusScreen && host(RACK) && farthestFromStart < 0.03;
        }));
        out.add(new Step("keyboard_leaves", 80, () -> RealKeys.tap("Escape"), HostTour::givenBack));
        out.add(new Step("keyboard_next_station", 160, () -> use(RACK), () -> {
            if (stepTicks == 30) RealKeys.tap("bracketright");
            StationFocus.Session s = StationFocus.session();
            return stepTicks > 60 && s != null && !s.pos.equals(at(RACK)) && host(s.pos.subtract(base));
        }));
        out.add(new Step("keyboard_back_at_the_rack", 120, () -> {
            leave();
            standAt(RACK);
        }, () -> {
            if (stepTicks == 14) use(RACK);
            return stepTicks > 30 && host(RACK);
        }));
    }

    private static String typed(ChatScreen chat) {
        return chat.children().stream().filter(net.minecraft.client.gui.components.EditBox.class::isInstance)
                .map(box -> ((net.minecraft.client.gui.components.EditBox) box).getValue()).findFirst().orElse("no box");
    }

    /** After everything else: the library failing in the middle of a view. */
    private static List<Step> failureSteps() {
        List<Step> out = new ArrayList<>();
        out.add(new Step("before_the_failure", 120, () -> standAt(VAT), () -> {
            if (stepTicks == 10) use(VAT);
            return stepTicks > 30 && host(VAT) && atShot(VAT, StationShots.Task.VAT);
        }));
        out.add(new Step("a_failing_library_leaves_the_built_in_view", 80, () -> {
            leaseBefore = StationFocus.session().lease;
            sample();
            ViewHosts.fail(new IllegalStateException("the library failed (expected in this test)"));
        }, () -> {
            if (stepTicks < 20) return false;
            sampling = false;
            checks.put("host_failure_detail", "farthest " + farthestFromStart + ", " + ViewHosts.fallback());
            return ViewHosts.presenter() == ViewHosts.Presenter.BUILT_IN && farthestFromStart < 0.03 && framesWithoutHud == 0 && !libraryFocused()
                    && StationFocus.session().lease == leaseBefore && onServerNow(player -> leaseOn(player, VAT) != null && !hostedOn(player, VAT) && !inSession(player, VAT));
        }));
        out.add(new Step("work_goes_on_after_the_failure", 120, () -> {
            leave();
            use(BENCH);
        }, () -> {
            if (stepTicks == 4) use(BENCH);
            return stepTicks > 20 && ViewHosts.presenter() == ViewHosts.Presenter.BUILT_IN && atShot(BENCH, StationShots.Task.BENCH);
        }));
        return out;
    }

    /** A station used and shown by the expected host, at the shot of its task, with the work's own screen in front. */
    private static void shown(List<Step> out, String name, BlockPos relative, StationShots.Task task, @Nullable String photo) {
        out.add(new Step(name + "_shown_at_its_shot", 160, () -> standAt(relative), () -> {
            if (stepTicks == 10) use(relative);
            if (stepTicks < 30 || !host(relative) || !atShot(relative, task) || ++mark < 4) return false;
            if (photo != null) ClientSmokeTest.shot(Minecraft.getInstance(), photo);
            Minecraft mc = Minecraft.getInstance();
            return mc.screen instanceof FocusScreen && !mc.options.hideGui && !mc.gameRenderer.getMainCamera().isDetached()
                    && onServerNow(player -> sessionAsExpected(player, at(relative)));
        }));
    }

    // ------------------------------------------------------------------ what is asked

    /** The expected host shows the view: Diegesis by its own word and ours, or the built-in camera with nothing of Diegesis. */
    private static boolean host(BlockPos relative) {
        BlockPos pos = at(relative);
        if (!FocusDriver.focusedAt(pos)) return false;
        if (LIBRARY) return ViewHosts.libraryShows(pos) && HostProbe.shows(pos);
        return ViewHosts.presenter() == ViewHosts.Presenter.BUILT_IN && !libraryFocused();
    }

    private static boolean libraryFocused() {
        return net.minecraftforge.fml.ModList.get().isLoaded("diegesis") && HostProbe.focused();
    }

    private static boolean atShot(BlockPos relative, StationShots.Task task) {
        Minecraft mc = Minecraft.getInstance();
        BlockPos pos = at(relative);
        Direction facing = FocusDriver.facing(pos);
        StationShots.Shot shot = StationShots.choose(mc.level, pos, facing, task, mc.player).orElse(null);
        if (shot == null) return false;
        Vec3 wanted = StationFrame.pxToWorld(pos, facing, shot.position().x, shot.position().y, shot.position().z);
        Vec3 look = StationFrame.pxToWorld(pos, facing, shot.target().x, shot.target().y, shot.target().z).subtract(wanted).normalize();
        var camera = mc.gameRenderer.getMainCamera();
        double turned = look.dot(new Vec3(camera.getLookVector()));
        return camera.getPosition().distanceTo(wanted) < 0.02 && turned > 0.9999;
    }

    private static boolean stillAtShot(BlockPos relative) {
        return atShot(relative, StationShots.Task.VAT) && farthestFromStart < 0.03;
    }

    private static boolean backAtWork(BlockPos relative) {
        return Minecraft.getInstance().screen instanceof FocusScreen && host(relative) && stillAtShot(relative)
                && StationFocus.session().lease == leaseBefore;
    }

    /** No view, no screen, the player's own camera and HUD, and nobody's session or lease left behind. */
    private static boolean givenBack() {
        Minecraft mc = Minecraft.getInstance();
        return stepTicks > 12 && !StationFocus.active() && mc.screen == null && cameraFromEyes() < 0.05 && !mc.options.hideGui && !libraryFocused()
                && ViewHosts.presenter() == null && onServerNow(player -> com.otectus.immersivetanning.work.StationLeases.of(player.getUUID()) == null);
    }

    private static double cameraFromEyes() {
        Minecraft mc = Minecraft.getInstance();
        return mc.gameRenderer.getMainCamera().getPosition().distanceTo(mc.player.getEyePosition(mc.getFrameTime()));
    }

    private static boolean sessionAsExpected(ServerPlayer player, BlockPos pos) {
        StationLease lease = player.level().getBlockEntity(pos) instanceof StationBlockEntity station ? station.lease(player.getUUID()) : null;
        return lease != null && lease.hosted() == LIBRARY && (!LIBRARY || HostProbe.inSession(player, pos));
    }

    private static boolean inSession(ServerPlayer player, BlockPos relative) {
        return net.minecraftforge.fml.ModList.get().isLoaded("diegesis") && HostProbe.inSession(player, at(relative));
    }

    private static boolean hostedOn(ServerPlayer player, BlockPos relative) {
        StationLease lease = leaseOn(player, relative);
        return lease != null && lease.hosted();
    }

    @Nullable
    private static StationLease leaseOn(ServerPlayer player, BlockPos relative) {
        return player.level().getBlockEntity(at(relative)) instanceof StationBlockEntity station ? station.lease(player.getUUID()) : null;
    }

    private static TannersRackBlockEntity rackOn(ServerPlayer player, BlockPos relative) {
        return (TannersRackBlockEntity) player.level().getBlockEntity(at(relative));
    }

    private static LeatherworkersBenchBlockEntity benchOn(ServerPlayer player) {
        return (LeatherworkersBenchBlockEntity) player.level().getBlockEntity(at(BENCH));
    }

    @Nullable
    private static FleshingSurface surface(BlockPos relative) {
        return Minecraft.getInstance().level.getBlockEntity(at(relative)) instanceof TannersRackBlockEntity rack && rack.work() != null ? rack.work().surface() : null;
    }

    /** Where the cameras of a station's shots stand. */
    private static List<BlockPos> shotBlocks(BlockPos relative) {
        List<BlockPos> out = new ArrayList<>();
        for (StationShots.Shot shot : StationShots.shots(StationShots.Task.VAT)) {
            out.add(BlockPos.containing(StationFrame.pxToWorld(at(relative), Direction.SOUTH, shot.position().x, shot.position().y, shot.position().z)));
        }
        return out;
    }

    // ------------------------------------------------------------------ input and the server

    private static void standAt(BlockPos relative) {
        leave();
        BlockPos pos = at(relative);
        onServer(player -> {
            player.setGameMode(GameType.CREATIVE);
            player.teleportTo(player.serverLevel(), pos.getX() + 0.5, pos.getY(), pos.getZ() + 2.2, 180F, 30F);
        });
    }

    private static void leave() {
        if (StationFocus.active()) StationFocus.leave(true);
        Minecraft.getInstance().setScreen(null);
    }

    /** The block used with the knife in hand, through the client's own interaction path. */
    private static void use(BlockPos relative) {
        Minecraft mc = Minecraft.getInstance();
        Inventory inv = mc.player.getInventory();
        for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) if (inv.getItem(slot).is(ModItems.TANNERS_KNIFE.get())) inv.selected = slot;
        BlockPos pos = at(relative);
        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false));
    }

    /** A key through the game's own keyboard handler, as GLFW delivers it. */
    private static void press(int key) {
        Minecraft mc = Minecraft.getInstance();
        long window = mc.getWindow().getWindow();
        mc.keyboardHandler.keyPress(window, key, GLFW.glfwGetKeyScancode(key), GLFW.GLFW_PRESS, 0);
        mc.keyboardHandler.keyPress(window, key, GLFW.glfwGetKeyScancode(key), GLFW.GLFW_RELEASE, 0);
    }

    private static BlockPos at(BlockPos relative) {
        return base.offset(relative);
    }

    private static void onServer(Consumer<ServerPlayer> task) {
        IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
        if (server != null) server.execute(() -> task.accept(server.getPlayerList().getPlayers().get(0)));
    }

    /** What the server says, waiting for it. */
    private static boolean onServerNow(java.util.function.Predicate<ServerPlayer> question) {
        IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
        return server != null && server.submit(() -> question.test(server.getPlayerList().getPlayers().get(0))).join();
    }

    // ------------------------------------------------------------------ frames and other mods

    static void sample() {
        sampling = true;
        lastCamera = null;
        sampleStart = null;
        largestStep = 0;
        farthestFromStart = 0;
        framesWithoutHud = 0;
        framesWithBody = 0;
        framesOfOtherScreens = 0;
        path.clear();
        fovs.clear();
    }

    /** Whether the sampled frames went straight to where they ended: never away from it, off the line, or past the zoom. */
    static boolean straight(String what) {
        sampling = false;
        if (path.size() < 4) return false;
        Vec3 from = path.get(0);
        Vec3 to = path.get(path.size() - 1);
        Vec3 line = to.subtract(from);
        double length = line.length();
        double back = 0;
        double off = 0;
        double nearest = Double.MAX_VALUE;
        for (Vec3 at : path) {
            double left = at.distanceTo(to);
            back = Math.max(back, left - nearest);
            nearest = Math.min(nearest, left);
            double along = length < 1.0E-6 ? 0 : Math.max(0, Math.min(1, at.subtract(from).dot(line) / (length * length)));
            off = Math.max(off, at.distanceTo(from.add(line.scale(along))));
        }
        double low = Math.min(fovs.get(0), fovs.get(fovs.size() - 1));
        double high = Math.max(fovs.get(0), fovs.get(fovs.size() - 1));
        double zoom = 0;
        for (double fov : fovs) zoom = Math.max(zoom, Math.max(low - fov, fov - high));
        checks.put("host_" + what + "_path", String.format(java.util.Locale.ROOT, "%d frames over %.3f blocks: back %.4f, off the line %.4f, largest step %.3f, beyond the zoom %.3f",
                path.size(), length, back, off, largestStep, zoom));
        // 0.02 blocks is the idle sway (0.005) and the fading of the last rounding: a hop of the library's is 0.12.
        return length > 0.15 && back < 0.02 && off < 0.02 && zoom < 1.0;
    }

    @SubscribeEvent
    public static void onFrame(TickEvent.RenderTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (!sampling || event.phase != TickEvent.Phase.END || mc.player == null) return;
        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        if (lastCamera != null) largestStep = Math.max(largestStep, camera.distanceTo(lastCamera));
        if (sampleStart == null) sampleStart = camera;
        farthestFromStart = Math.max(farthestFromStart, camera.distanceTo(sampleStart));
        lastCamera = camera;
        path.add(camera);
        fovs.add(com.otectus.immersivetanning.client.station.PointerRay.fov(70));
        if (mc.options.hideGui) framesWithoutHud++;
        if (mc.gameRenderer.getMainCamera().isDetached()) framesWithBody++;
        if (!(mc.screen instanceof FocusScreen)) framesOfOtherScreens++;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide()) {
            clientUses++;
            if (takeClientUse) event.setCanceled(true);
        } else {
            boolean asked = event.getHitVec().getLocation().equals(Vec3.atCenterOf(event.getPos())); // the library asking, not a use
            if (!asked) serverUses++;
            if (protectOnServer) event.setCanceled(true);
        }
    }

    private static String state() {
        Minecraft mc = Minecraft.getInstance();
        StationFocus.Session s = StationFocus.session();
        return "screen " + (mc.screen == null ? "none" : mc.screen.getClass().getName()) + ", focus " + (s == null ? "none" : s.pos.subtract(base).toShortString())
                + ", presenter " + ViewHosts.presenter() + ", library focused " + libraryFocused() + ", fallback " + ViewHosts.fallback() + ", from eyes " + cameraFromEyes()
                + ", hud hidden " + mc.options.hideGui + ", mode " + ClientConfig.get(ClientConfig.CAMERA_MODE) + ", largest step " + largestStep
                + ", farthest " + farthestFromStart + ", refusal " + StationFocus.lastRefusal();
    }

    private HostTour() {}
}
