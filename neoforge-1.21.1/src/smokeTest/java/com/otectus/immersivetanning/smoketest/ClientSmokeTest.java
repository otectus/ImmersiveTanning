package com.otectus.immersivetanning.smoketest;

import com.google.gson.GsonBuilder;
import com.otectus.immersivetanning.ImmersiveTanning;
import com.otectus.immersivetanning.block.LeatherworkersBenchBlock;
import com.otectus.immersivetanning.block.TannersRackBlock;
import com.otectus.immersivetanning.block.TannersVatBlock;
import com.otectus.immersivetanning.blockentity.LeatherworkersBenchBlockEntity;
import com.otectus.immersivetanning.blockentity.TannersRackBlockEntity;
import com.otectus.immersivetanning.blockentity.TannersVatBlockEntity;
import com.otectus.immersivetanning.client.station.BenchBehavior;
import com.otectus.immersivetanning.client.station.StationFocus;
import com.otectus.immersivetanning.config.ServerConfig;
import com.otectus.immersivetanning.hide.HideData;
import com.otectus.immersivetanning.hide.HideSize;
import com.otectus.immersivetanning.leather.Finish;
import com.otectus.immersivetanning.leather.LeatherworkData;
import com.otectus.immersivetanning.minigame.FleshingSurface;
import com.otectus.immersivetanning.minigame.SeamPatterns;
import com.otectus.immersivetanning.minigame.StitchPattern;
import com.otectus.immersivetanning.recipe.TanningData;
import com.otectus.immersivetanning.registry.ModBlocks;
import com.otectus.immersivetanning.registry.ModCreativeTabs;
import com.otectus.immersivetanning.registry.ModItems;
import com.otectus.immersivetanning.registry.ModRecipeTypes;
import com.otectus.immersivetanning.station.BenchGeometry;
import com.otectus.immersivetanning.trait.HideTraitLoader;
import com.otectus.immersivetanning.trait.TraitRef;
import com.otectus.immersivetanning.work.LeatherworkJob;
import com.otectus.immersivetanning.work.MaterialLedger;
import com.otectus.immersivetanning.work.WorkPattern;
import com.otectus.immersivetanning.work.WorkPatterns;
import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * NeoForge 1.21.1 automated client smoke test ({@code runClient -PsmokeTest}, with or without
 * {@code -PwithoutOptionalMods}). Verifies real model baking and post-reload baking for every registered item and
 * display context (specifically Awl and Tanner's Knife 2D GUI vs 3D held geometry), creative tab, survival inventory,
 * first/third person hands, dropped tools, item frames, JEI views when loaded, knife log stripping, rack fleshing focus
 * and bench pattern-book + stitching focus.
 */
@EventBusSubscriber(modid = SmokeTestAgent.MOD_ID, value = Dist.CLIENT)
public final class ClientSmokeTest {
    private static final String OUTPUT = System.getProperty(SmokeTestAgent.OUTPUT_PROPERTY);
    private static final BlockPos RAW_RACK = new BlockPos(-3, 0, -2);
    private static final BlockPos FREE_BENCH = new BlockPos(8, 0, 2);
    private static final BlockPos KNIFE_LOG = new BlockPos(-6, 0, 5);
    private static final BlockPos KNIFE_STONE = new BlockPos(-4, 0, 5);
    private static final ResourceLocation BOOTS = ImmersiveTanning.id("leatherworking/leather_boots");

    private static final Map<String, Object> checks = new LinkedHashMap<>();
    private static final long START = Util.getMillis();
    private static int titleTicks;
    private static int worldTicks = -1;
    private static boolean worldRequested;
    private static boolean finished;
    private static Boolean originalVsync;
    private static Integer originalFrameLimit;
    private static int paused;
    private static BlockPos base;
    private static CompletableFuture<Void> pendingReload;
    private static volatile int knifeBark;
    private static int rackWaitTicks;
    private static int benchWaitTicks;
    private static boolean rackFleshed;
    private static boolean benchStarted;
    private static boolean benchCutQueued;
    private static boolean benchSeatQueued;
    private static boolean benchStitchQueued;

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        if (OUTPUT == null || finished) return;
        Minecraft mc = Minecraft.getInstance();
        try {
            if (mc.player == null || mc.level == null) {
                if (mc.screen instanceof AccessibilityOnboardingScreen first) first.onClose();
                if (mc.screen instanceof TitleScreen && ++titleTicks == 1) {
                    originalVsync = mc.options.enableVsync().get();
                    originalFrameLimit = mc.options.framerateLimit().get();
                    mc.options.enableVsync().set(false);
                    mc.options.framerateLimit().set(120);
                    mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
                    mc.getToasts().clear();
                    sizeWindow(mc);
                }
                if (mc.screen instanceof TitleScreen && titleTicks == 40 && !worldRequested) {
                    worldRequested = true;
                    checks.put("title_ms", Util.getMillis() - START);
                    log("title screen reached");
                    createWorld(mc);
                }
                return;
            }
            worldTicks++;
            if (worldTicks < 40) return;
            if (pendingReload != null) {
                if (!pendingReload.isDone()) {
                    paused++;
                    return;
                }
                pendingReload = null;
            }
            FocusDriver.tick();
            step(mc, worldTicks - paused);
        } catch (Exception e) {
            ImmersiveTanning.LOGGER.error("SMOKETEST failed at world tick {}", worldTicks, e);
            checks.put("agent_exception", e.toString());
            finish(mc, false, "agent exception");
        }
    }

    private static void step(Minecraft mc, int t) {
        switch (t) {
            case 60 -> {
                checks.put("world_ms", Util.getMillis() - START);
                runChecks(mc);
                stageWorld(mc);
            }
            case 75 -> camera(mc, 2.5, 5.5, 180F, 24F);
            case 95 -> {
                mc.options.hideGui = true;
                shot(mc, "smoketest_world");
            }
            case 98 -> camera(mc, 0.0, 2.6, 180F, 18F);
            case 112 -> shot(mc, "smoketest_racks");
            case 115 -> camera(mc, 7.0, 0.3, 180F, 48F);
            case 128 -> shot(mc, "smoketest_vats");
            case 131 -> camera(mc, 8.0, 3.7, 180F, 40F);
            case 144 -> shot(mc, "smoketest_benches");
            case 148 -> {
                mc.options.hideGui = false;
                stageToolsShowcase(mc);
            }
            case 158 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                shot(mc, "smoketest_tools_first_person");
            }
            case 162 -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            case 168 -> {
                shot(mc, "smoketest_tools_third_person");
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            }
            case 172 -> mc.setScreen(new TooltipSheet());
            case 182 -> shot(mc, "smoketest_tooltips");
            case 185 -> mc.setScreen(new InventoryScreen(mc.player));
            case 195 -> shot(mc, "smoketest_inventory");
            case 198 -> {
                mc.setScreen(null);
                boolean jeiLoaded = ModList.get().isLoaded("jei");
                checks.put("jei_status", jeiLoaded ? "loaded" : "absent");
                if (jeiLoaded) jeiShowTannery();
            }
            case 212 -> {
                if (ModList.get().isLoaded("jei")) shot(mc, "smoketest_jei_tannery");
            }
            case 215 -> {
                if (ModList.get().isLoaded("jei")) jeiShowLeatherworking();
            }
            case 228 -> {
                if (ModList.get().isLoaded("jei")) shot(mc, "smoketest_jei_leatherworking");
            }
            case 231 -> {
                if (ModList.get().isLoaded("jei")) jeiShowBook();
            }
            case 244 -> {
                if (ModList.get().isLoaded("jei")) shot(mc, "smoketest_jei_book");
            }
            case 247 -> {
                mc.setScreen(null);
                if (ModList.get().isLoaded("jei")) jeiBenchOutput();
            }
            case 260 -> {
                if (ModList.get().isLoaded("jei")) shot(mc, "smoketest_jei_bench_output");
            }
            case 264 -> {
                mc.setScreen(null);
                ArtSheet.checkModels(mc, checks, "art_models");
                checks.put("panel_uvs_continuous", ArtSheet.checkPanelUvs());
                checks.put("hide_normals_face_work", ArtSheet.checkHideNormals());
                checks.put("working_arms_keep_vanilla_dimensions", ArtSheet.checkArmDimensions());
                checkCreativeTab(mc);
                mc.setScreen(new ArtSheet());
            }
            case 276 -> shot(mc, "smoketest_art");
            case 280 -> pendingReload = mc.reloadResourcePacks();
            case 284 -> {
                ArtSheet.checkModels(mc, checks, "art_models_after_reload");
                mc.setScreen(new ArtSheet());
            }
            case 294 -> shot(mc, "smoketest_art_after_reload");
            // Knife strips an oak log once on the server; stone gives nothing.
            case 298 -> {
                mc.setScreen(null);
                knifeStage(mc);
            }
            case 310 -> knifeUse(mc, KNIFE_LOG, "knife_client_predicts_without_changing_the_block");
            case 316 -> knifeUse(mc, KNIFE_LOG, null);
            case 318 -> knifeUse(mc, KNIFE_STONE, null);
            case 328 -> knifeCheck(mc);
            // Exercise Tanner's Knife on the Tanner's Rack in focus mode.
            case 334 -> standAt(mc, RAW_RACK);
            case 344 -> holdAndUse(mc, ModItems.TANNERS_KNIFE.get(), RAW_RACK);
            case 364 -> {
                boolean focused = FocusDriver.focusedAt(base.offset(RAW_RACK)) && StationFocus.ownsCamera();
                checks.put("focus_rack_opens_with_knife", focused);
                if (focused) {
                    queueRackStrokes(mc);
                    rackWaitTicks = 0;
                }
            }
            default -> {
                if (t > 364 && !rackFleshed) {
                    rackWaitTicks++;
                    TannersRackBlockEntity rack = mc.level.getBlockEntity(base.offset(RAW_RACK)) instanceof TannersRackBlockEntity r ? r : null;
                    if (rack != null && rack.mode() == TannersRackBlockEntity.Mode.SCRAPED) {
                        checks.put("focus_rack_knife_fleshing", true);
                        shot(mc, "smoketest_focus_rack_done");
                        FocusDriver.clear();
                        FocusDriver.key(GLFW.GLFW_KEY_ESCAPE);
                        rackFleshed = true;
                        benchWaitTicks = 0;
                    } else if (rackWaitTicks > 500) {
                        checks.put("focus_rack_knife_fleshing", false);
                        FocusDriver.clear();
                        if (StationFocus.active()) StationFocus.leave(true);
                        rackFleshed = true;
                        benchWaitTicks = 0;
                    } else {
                        paused++;
                    }
                    return;
                }
                if (rackFleshed && !benchStarted) {
                    benchWaitTicks++;
                    if (benchWaitTicks == 10) {
                        if (StationFocus.active()) StationFocus.leave(true);
                        standAt(mc, FREE_BENCH);
                    } else if (benchWaitTicks == 22) {
                        holdAndUse(mc, ModItems.AWL.get(), FREE_BENCH);
                    } else if (benchWaitTicks == 38) {
                        boolean focused = FocusDriver.focusedAt(base.offset(FREE_BENCH)) && StationFocus.ownsCamera();
                        checks.put("focus_bench_opens_with_awl", focused);
                        if (focused) {
                            FocusDriver.click(base.offset(FREE_BENCH), BenchGeometry.BOOK.getCenter());
                        } else {
                            checks.put("focus_bench_awl_craft", false);
                            finish(mc, allPassed(), "complete");
                            return;
                        }
                    } else if (benchWaitTicks > 44) {
                        StationFocus.Session s = StationFocus.session();
                        if (s != null && s.behavior() instanceof BenchBehavior b && b.bookOffers(BOOTS)) {
                            shot(mc, "smoketest_bench_book");
                            b.prepareFromBook(BOOTS, Finish.SUPPLE);
                            benchStarted = true;
                            benchWaitTicks = 0;
                        } else if (benchWaitTicks > 140) {
                            checks.put("focus_bench_awl_craft", false);
                            finish(mc, allPassed(), "complete");
                            return;
                        }
                    }
                    paused++;
                    return;
                }
                if (benchStarted) {
                    benchWaitTicks++;
                    LeatherworkersBenchBlockEntity bench = mc.level.getBlockEntity(base.offset(FREE_BENCH)) instanceof LeatherworkersBenchBlockEntity b ? b : null;
                    LeatherworkJob job = bench == null ? null : bench.job();
                    if (bench != null && job == null && bench.hasOutput()) {
                        checks.put("focus_bench_awl_craft", true);
                        shot(mc, "smoketest_bench_result");
                        FocusDriver.clear();
                        if (StationFocus.active()) StationFocus.leave(true);
                        checks.put("focus_released_cleanly", !StationFocus.active());
                        finish(mc, allPassed(), "complete");
                        return;
                    }
                    if (job != null && FocusDriver.idle()) {
                        if (!benchCutQueued && (job.stage() == LeatherworkJob.Stage.RESERVED || job.stage() == LeatherworkJob.Stage.CUTTING)) {
                            queueBenchCuts(job);
                            benchCutQueued = true;
                        } else if (!benchSeatQueued && job.stage() == LeatherworkJob.Stage.ASSEMBLY) {
                            queueBenchSeats(job);
                            benchSeatQueued = true;
                        } else if (!benchStitchQueued && job.stage() == LeatherworkJob.Stage.STITCHING) {
                            queueBenchStitches(job);
                            benchStitchQueued = true;
                        }
                    }
                    if (benchWaitTicks > 1200) {
                        checks.put("focus_bench_awl_craft", false);
                        if (StationFocus.active()) StationFocus.leave(true);
                        finish(mc, allPassed(), "complete");
                        return;
                    }
                    paused++;
                }
            }
        }
    }

    private static void queueRackStrokes(Minecraft mc) {
        BlockPos pos = base.offset(RAW_RACK);
        TannersRackBlockEntity rack = mc.level.getBlockEntity(pos) instanceof TannersRackBlockEntity r ? r : null;
        if (rack == null || rack.work() == null) return;
        FleshingSurface surface = rack.work().surface();
        java.util.function.BooleanSupplier raw = () -> mc.level.getBlockEntity(pos) instanceof TannersRackBlockEntity r
                && r.mode() == TannersRackBlockEntity.Mode.RAW;
        int shots = 0;
        for (int p = 0; p < surface.patches(); p++) {
            float cos = Mth.cos(surface.grain(p));
            float sin = Mth.sin(surface.grain(p));
            for (float off = -8F; off <= 8F; off += 3.2F) {
                float cx = surface.patchX(p) - sin * off;
                float cy = surface.patchY(p) + cos * off;
                List<Vec3> stroke = new ArrayList<>();
                for (int i = 0; i <= 20; i++) {
                    float t = i / 20F;
                    float u = Mth.clamp(Mth.lerp(t, cx - cos * 11F, cx + cos * 11F) / FleshingSurface.W, 0.01F, 0.99F);
                    float v = Mth.clamp(Mth.lerp(t, cy - sin * 11F, cy + sin * 11F) / FleshingSurface.H, 0.01F, 0.99F);
                    stroke.add(FocusDriver.hide(u, v));
                }
                Runnable mid = shots++ == 2 ? () -> shot(mc, "smoketest_fleshing") : null;
                FocusDriver.drag(pos, stroke, 3, mid, raw);
            }
        }
        FocusDriver.run(() -> {
            if (raw.getAsBoolean()) FocusDriver.key(GLFW.GLFW_KEY_F);
        });
    }

    private static void queueBenchCuts(LeatherworkJob job) {
        BlockPos pos = base.offset(FREE_BENCH);
        for (int c = 0; c < job.pattern().cuts().size(); c++) {
            float[] path = job.pattern().cutPath(c);
            List<Vec3> points = new ArrayList<>();
            int n = Math.max(20, (int) Math.ceil(StitchPattern.length(path) / 0.03F));
            for (int i = 0; i <= n; i++) {
                float[] p = StitchPattern.pointAt(path, i / (float) n);
                points.add(FocusDriver.plane(p[0], p[1]));
            }
            FocusDriver.drag(pos, points, 6, c == 0 ? () -> shot(Minecraft.getInstance(), "smoketest_bench_cutting") : null, null);
        }
    }

    private static void queueBenchSeats(LeatherworkJob job) {
        BlockPos pos = base.offset(FREE_BENCH);
        WorkPattern pattern = job.pattern();
        for (int p = 0; p < pattern.panels().size(); p++) {
            float[] from = pattern.staging(p);
            WorkPattern.Placement to = pattern.placement(p);
            int idx = p;
            FocusDriver.drag(pos, FocusDriver.line(FocusDriver.plane(from[0], from[1]), FocusDriver.plane(to.x(), to.y()), 8), 5,
                    () -> {
                        FocusDriver.rotatePanel(to.rot() - from[2]);
                        if (idx == 0) shot(Minecraft.getInstance(), "smoketest_bench_assembly");
                    }, null);
        }
    }

    private static void queueBenchStitches(LeatherworkJob job) {
        BlockPos pos = base.offset(FREE_BENCH);
        for (int a = job.nextStitch(); a < job.stitchCount(); a++) {
            float[] f = job.stitchFrame(a);
            float pull = job.pattern().joinOf(a).pullIdeal();
            List<Vec3> path = new ArrayList<>();
            for (int i = 0; i <= 6; i++) path.add(FocusDriver.plane(f[4] + f[6] * pull * i / 6F, f[5] + f[7] * pull * i / 6F));
            FocusDriver.drag(pos, path, 4, a == 1 ? () -> shot(Minecraft.getInstance(), "smoketest_bench_stitching") : null, null);
        }
        float[] last = job.stitchFrame(job.stitchCount() - 1);
        FocusDriver.wait(4);
        FocusDriver.click(pos, FocusDriver.plane(last[4] + 0.04F, last[5] + 0.04F).add(0, 0.25, 0));
    }

    private static void runChecks(Minecraft mc) {
        TanningData data = TanningData.current();
        checks.put("summary", data.summary());
        checks.put("bench_recipes_server", data.recipes().size() >= 6);
        checks.put("bench_recipes_client", mc.level.getRecipeManager().getAllRecipesFor(ModRecipeTypes.LEATHERWORKING.get()).size() >= 6);
        checks.put("chestplate_crafting_disabled_client",
                mc.level.getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath("minecraft", "leather_chestplate")).isEmpty());
        checks.put("seam_patterns", SeamPatterns.has(ImmersiveTanning.id("saddle")) && SeamPatterns.has(ImmersiveTanning.id("strap")));
        checks.put("work_patterns", WorkPatterns.ids().size() >= 9 && WorkPatterns.get(ImmersiveTanning.id("boots")) != null
                && WorkPatterns.failures().isEmpty());
        String recordOnly = Component.translatable("tooltip.immersive_tanning.record_only").getString();
        Item.TooltipContext tipCtx = Item.TooltipContext.of(mc.level);
        boolean saddleSays = leatherwork(Items.SADDLE, Finish.HARNESS, 80, 85, null).getTooltipLines(tipCtx, mc.player, TooltipFlag.NORMAL)
                .stream().anyMatch(c -> c.getString().equals(recordOnly));
        boolean bootsSay = leatherwork(Items.LEATHER_BOOTS, Finish.HARNESS, 80, 85, null).getTooltipLines(tipCtx, mc.player, TooltipFlag.NORMAL)
                .stream().anyMatch(c -> c.getString().equals(recordOnly));
        checks.put("tooltip_record_only_on_saddle_not_boots", saddleSays && !bootsSay);
        checks.put("hide_traits", HideTraitLoader.all().size());
        ItemStack binding = new ItemStack(ModItems.BINDING_LEATHER.get());
        checks.put("client_ingredient_takes_binding", net.minecraft.world.item.crafting.Ingredient.of(Items.LEATHER).test(binding)
                && !net.minecraft.world.item.crafting.Ingredient.of(Items.LEATHER).test(new ItemStack(Items.LEATHER)));
        checks.put("client_book_recipe_takes_binding",
                mc.level.getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath("minecraft", "book"))
                        .map(r -> r.value().getIngredients().stream().anyMatch(i -> i.test(binding))).orElse(false));
        checks.put("client_rabbit_leather_makes_binding",
                mc.level.getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath("minecraft", "leather"))
                        .map(r -> r.value().getResultItem(mc.level.registryAccess()).is(ModItems.BINDING_LEATHER.get())).orElse(false));
    }

    private static void checkCreativeTab(Minecraft mc) {
        CreativeModeTab tab = ModCreativeTabs.MAIN.get();
        if (tab.getDisplayItems().isEmpty() && mc.level != null && mc.player != null) {
            tab.buildContents(new CreativeModeTab.ItemDisplayParameters(mc.player.connection.enabledFeatures(), false, mc.level.registryAccess()));
        }
        boolean hasAwl = tab.getDisplayItems().stream().anyMatch(s -> s.is(ModItems.AWL.get()));
        boolean hasKnife = tab.getDisplayItems().stream().anyMatch(s -> s.is(ModItems.TANNERS_KNIFE.get()));
        checks.put("creative_tab_has_tools", hasAwl && hasKnife);
    }

    private static void stageWorld(Minecraft mc) {
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null) return;
        server.execute(() -> {
            ServerLevel level = server.overworld();
            ServerPlayer player = server.getPlayerList().getPlayers().get(0);
            level.setDayTime(6000);
            level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
            base = player.blockPosition();
            for (int x = -8; x <= 10; x++) for (int z = -8; z <= 8; z++) {
                level.setBlockAndUpdate(base.offset(x, -1, z), Blocks.SPRUCE_PLANKS.defaultBlockState());
                for (int y = 0; y <= 4; y++) level.setBlockAndUpdate(base.offset(x, y, z), Blocks.AIR.defaultBlockState());
            }
            TraitRef tough = HideTraitLoader.get(ImmersiveTanning.id("tough"));
            BlockState rack = ModBlocks.TANNERS_RACK.get().defaultBlockState().setValue(TannersRackBlock.FACING, Direction.SOUTH);
            level.setBlockAndUpdate(base.offset(RAW_RACK), rack);
            ((TannersRackBlockEntity) level.getBlockEntity(base.offset(RAW_RACK))).mountRaw(HideData.raw(HideSize.LARGE, null));
            Finish[] finishes = {Finish.SUPPLE, Finish.HARNESS, Finish.HARDENED};
            float[] progress = {0.25F, 0.7F, 1F};
            for (int i = 0; i < 3; i++) {
                BlockPos pos = base.offset(-1 + i * 2, 0, -2);
                level.setBlockAndUpdate(pos, rack);
                TannersRackBlockEntity be = (TannersRackBlockEntity) level.getBlockEntity(pos);
                be.mountWet(new HideData(HideSize.LARGE, 80, i == 2 ? tough : null), finishes[i]);
                be.advance(Math.round(ServerConfig.get(ServerConfig.DRYING_TICKS) * progress[i]));
            }
            BlockState vatState = ModBlocks.TANNERS_VAT.get().defaultBlockState().setValue(TannersVatBlock.FACING, Direction.SOUTH);
            BlockPos vatPos = base.offset(6, 0, -2);
            level.setBlockAndUpdate(vatPos, vatState);
            TannersVatBlockEntity vat = (TannersVatBlockEntity) level.getBlockEntity(vatPos);
            vat.fillWater();
            vat.addTannin(8);
            vat.insertHide(new HideData(HideSize.LARGE, 80, null));
            vat.advance(ServerConfig.get(ServerConfig.TANNING_TICKS));
            vat.insertHide(new HideData(HideSize.MEDIUM, 60, null));
            vat.insertHide(new HideData(HideSize.SMALL, 90, null));
            level.setBlockAndUpdate(base.offset(8, 0, -2), vatState);
            BlockPos benchPos = base.offset(6, 0, 2);
            level.setBlockAndUpdate(benchPos, ModBlocks.LEATHERWORKERS_BENCH.get().defaultBlockState().setValue(LeatherworkersBenchBlock.FACING, Direction.SOUTH));
            ((LeatherworkersBenchBlockEntity) level.getBlockEntity(benchPos)).setJob(stagedJob(player));
            level.setBlockAndUpdate(base.offset(FREE_BENCH), ModBlocks.LEATHERWORKERS_BENCH.get().defaultBlockState().setValue(LeatherworkersBenchBlock.FACING, Direction.SOUTH));

            player.getInventory().clearContent();
            player.getInventory().add(new ItemStack(ModItems.TANNERS_KNIFE.get()));
            player.getInventory().add(new ItemStack(ModItems.AWL.get()));
            for (HideSize size : HideSize.values()) player.getInventory().add(new ItemStack(ModItems.rawHide(size), 3));
            player.getInventory().add(ModItems.SCRAPED_HIDE.get().create(HideSize.LARGE, 80, null));
            player.getInventory().add(ModItems.WET_TANNED_HIDE.get().create(HideSize.MEDIUM, 70, null));
            for (Finish finish : Finish.values()) player.getInventory().add(ModItems.leather(finish).create(80, null, 6));
            player.getInventory().add(new ItemStack(ModItems.BARK.get(), 12));
            player.getInventory().add(new ItemStack(ModItems.LEATHER_SCRAPS.get(), 5));
            player.getInventory().add(new ItemStack(ModItems.BINDING_LEATHER.get(), 8));
            player.setItemSlot(EquipmentSlot.FEET, leatherwork(Items.LEATHER_BOOTS, Finish.SUPPLE, 86, 91, null));
            player.setItemSlot(EquipmentSlot.CHEST, leatherwork(Items.LEATHER_CHESTPLATE, Finish.HARNESS, 96, 94, null));
            player.setItemSlot(EquipmentSlot.HEAD, leatherwork(Items.LEATHER_HELMET, Finish.HARDENED, 70, 55, tough));
        });
    }

    private static void stageToolsShowcase(Minecraft mc) {
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null || base == null) return;
        server.execute(() -> {
            ServerLevel level = server.overworld();
            ServerPlayer player = server.getPlayerList().getPlayers().get(0);
            BlockPos wallA = base.offset(-6, 1, -6);
            BlockPos wallB = base.offset(-5, 1, -6);
            level.setBlockAndUpdate(wallA, Blocks.OAK_PLANKS.defaultBlockState());
            level.setBlockAndUpdate(wallB, Blocks.OAK_PLANKS.defaultBlockState());
            ItemFrame knifeFrame = new ItemFrame(level, wallA.south(), Direction.SOUTH);
            knifeFrame.setItem(new ItemStack(ModItems.TANNERS_KNIFE.get()), false);
            level.addFreshEntity(knifeFrame);
            ItemFrame awlFrame = new ItemFrame(level, wallB.south(), Direction.SOUTH);
            awlFrame.setItem(new ItemStack(ModItems.AWL.get()), false);
            level.addFreshEntity(awlFrame);
            ItemEntity dropKnife = new ItemEntity(level, base.getX() - 5.7, base.getY() + 0.1, base.getZ() - 4.7, new ItemStack(ModItems.TANNERS_KNIFE.get()));
            dropKnife.setNeverPickUp();
            dropKnife.setDeltaMovement(Vec3.ZERO);
            level.addFreshEntity(dropKnife);
            ItemEntity dropAwl = new ItemEntity(level, base.getX() - 4.3, base.getY() + 0.1, base.getZ() - 4.7, new ItemStack(ModItems.AWL.get()));
            dropAwl.setNeverPickUp();
            dropAwl.setDeltaMovement(Vec3.ZERO);
            level.addFreshEntity(dropAwl);
            player.setGameMode(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.TANNERS_KNIFE.get()));
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.AWL.get()));
            player.teleportTo(level, base.getX() - 5.0, base.getY(), base.getZ() - 3.2, 180F, 12F);
        });
    }

    private static void knifeStage(Minecraft mc) {
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null || base == null) return;
        server.execute(() -> {
            ServerLevel level = server.overworld();
            ServerPlayer player = server.getPlayerList().getPlayers().get(0);
            player.setGameMode(GameType.SURVIVAL);
            player.teleportTo(level, base.getX() - 4.5, base.getY(), base.getZ() + 3.5, 0F, 45F);
            level.setBlockAndUpdate(base.offset(KNIFE_LOG), Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
            level.setBlockAndUpdate(base.offset(KNIFE_STONE), Blocks.STONE.defaultBlockState());
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.TANNERS_KNIFE.get()));
            knifeBark = player.getInventory().countItem(ModItems.BARK.get());
        });
    }

    private static void knifeUse(Minecraft mc, BlockPos relative, String predictionCheck) {
        if (base == null || mc.gameMode == null || mc.player == null) return;
        BlockPos pos = base.offset(relative);
        boolean log = mc.level.getBlockState(pos).is(Blocks.OAK_LOG);
        InteractionResult result = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        if (predictionCheck != null) {
            checks.put(predictionCheck, log && result.consumesAction() && mc.level.getBlockState(pos).is(Blocks.OAK_LOG));
        }
    }

    private static void knifeCheck(Minecraft mc) {
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null || base == null) return;
        checks.put("knife_client_sees_the_stripped_log", mc.level.getBlockState(base.offset(KNIFE_LOG)).is(Blocks.STRIPPED_OAK_LOG));
        server.execute(() -> {
            ServerLevel level = server.overworld();
            ServerPlayer player = server.getPlayerList().getPlayers().get(0);
            BlockState log = level.getBlockState(base.offset(KNIFE_LOG));
            int bark = player.getInventory().countItem(ModItems.BARK.get()) - knifeBark;
            int wear = player.getMainHandItem().getDamageValue();
            checks.put("knife_strips_once_for_bark_and_wear", log.is(Blocks.STRIPPED_OAK_LOG) && log.getValue(RotatedPillarBlock.AXIS) == Direction.Axis.X
                    && bark == ServerConfig.get(ServerConfig.BARK_PER_LOG) && wear == 1 && level.getBlockState(base.offset(KNIFE_STONE)).is(Blocks.STONE));
            player.setGameMode(GameType.CREATIVE);
        });
    }

    private static void standAt(Minecraft mc, BlockPos relative) {
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null || base == null) return;
        BlockPos pos = base.offset(relative);
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayers().get(0);
            player.setGameMode(GameType.CREATIVE);
            player.teleportTo(player.serverLevel(), pos.getX() + 0.5, pos.getY(), pos.getZ() + 2.2, 180F, 30F);
        });
    }

    private static void holdAndUse(Minecraft mc, Item item, BlockPos relative) {
        Inventory inv = mc.player.getInventory();
        for (int slot = 0; slot < Inventory.getSelectionSize(); slot++) {
            if (inv.getItem(slot).is(item)) {
                inv.selected = slot;
                BlockPos pos = base.offset(relative);
                mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false));
                return;
            }
        }
    }

    private static void jeiShowTannery() {
        SmokeJeiPlugin.showTanneryAndCheckTools(checks);
    }

    private static void jeiShowLeatherworking() {
        SmokeJeiPlugin.showLeatherworking();
    }

    private static void jeiShowBook() {
        SmokeJeiPlugin.showBook();
    }

    private static void jeiBenchOutput() {
        SmokeJeiPlugin.showBenchOutput(checks);
    }

    private static LeatherworkJob stagedJob(ServerPlayer player) {
        WorkPattern pattern = WorkPatterns.get(ImmersiveTanning.id("chestplate"));
        if (pattern == null) pattern = WorkPatterns.generic();
        MaterialLedger ledger = new MaterialLedger();
        ledger.add(MaterialLedger.Role.LEATHER, ModItems.leather(Finish.HARNESS).create(80, null, 8));
        LeatherworkJob job = LeatherworkJob.craft(player.getUUID(), player.getGameProfile().getName(),
                ImmersiveTanning.id("leatherworking/leather_chestplate"), new ItemStack(Items.LEATHER_CHESTPLATE),
                Finish.HARNESS, null, 80, 8, ledger, pattern);
        for (int c = 0; c < pattern.cuts().size(); c++) {
            float[] path = pattern.cutPath(c);
            int n = 80;
            float[] xs = new float[n + 1];
            float[] ys = new float[n + 1];
            for (int i = 0; i <= n; i++) {
                float[] p = StitchPattern.pointAt(path, i / (float) n);
                xs[i] = p[0];
                ys[i] = p[1];
            }
            job.cut(true, true, xs, ys, 1F);
        }
        for (int p = 0; p < pattern.panels().size(); p++) {
            WorkPattern.Placement target = pattern.placement(p);
            job.place(p, target.x(), target.y(), target.rot(), 1F);
        }
        for (int a = 0; a < job.stitchCount() / 2; a++) {
            float[] f = job.stitchFrame(a);
            float pull = pattern.joinOf(a).pullIdeal();
            job.puncture(a, f[4], f[5], 1F);
            job.releaseThread(f[4] + f[6] * pull, f[5] + f[7] * pull, false);
        }
        return job;
    }

    private static ItemStack leatherwork(Item item, Finish finish, int integrity, int workmanship, TraitRef trait) {
        ItemStack stack = new ItemStack(item);
        new LeatherworkData(finish, integrity, workmanship, trait, "Otectus").apply(stack);
        if (item == Items.LEATHER_HELMET || item == Items.LEATHER_CHESTPLATE || item == Items.LEATHER_LEGGINGS
                || item == Items.LEATHER_BOOTS || item == Items.LEATHER_HORSE_ARMOR) {
            stack.set(DataComponents.DYED_COLOR, new DyedItemColor(finish.leatherColor(), true));
        }
        return stack;
    }

    private static void camera(Minecraft mc, double dx, double dz, float yaw, float pitch) {
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null || base == null) return;
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayers().get(0);
            player.setGameMode(GameType.SPECTATOR);
            player.teleportTo(server.overworld(), base.getX() + 0.5 + dx, base.getY() + 1.2, base.getZ() + 0.5 + dz, yaw, pitch);
        });
    }

    private static void sizeWindow(Minecraft mc) {
        mc.getWindow().setWindowed(1280, 720);
        if (System.getenv("HYPRLAND_INSTANCE_SIGNATURE") == null) return;
        String target = "window = \"pid:" + ProcessHandle.current().pid() + "\"";
        Thread thread = new Thread(() -> {
            for (String dispatch : new String[]{"hl.dsp.window.float({ action = \"enable\", " + target + " })",
                    "hl.dsp.window.resize({ x = 1280, y = 720, " + target + " })", "hl.dsp.window.move({ x = 40, y = 40, " + target + " })"}) {
                try {
                    new ProcessBuilder("hyprctl", "dispatch", dispatch).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD)
                            .start().waitFor();
                } catch (IOException e) {
                    return;
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }, "smoketest-window");
        thread.setDaemon(true);
        thread.start();
    }

    private static void createWorld(Minecraft mc) {
        String name = "SmokeTestNF" + System.currentTimeMillis();
        LevelSettings settings = new LevelSettings(name, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(),
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(20260924L, false, false),
                access -> access.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                mc.screen);
    }

    static void shot(Minecraft mc, String name) {
        mc.getToasts().clear();
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), msg -> log("screenshot " + name));
    }

    private static boolean allPassed() {
        for (Object value : checks.values()) {
            if (value instanceof Boolean b && !b) return false;
        }
        return !checks.containsKey("agent_exception");
    }

    private static void finish(Minecraft mc, boolean pass, String reason) {
        finished = true;
        if (originalVsync != null) mc.options.enableVsync().set(originalVsync);
        if (originalFrameLimit != null) mc.options.framerateLimit().set(originalFrameLimit);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("pass", pass);
        result.put("reason", reason);
        result.put("checks", checks);
        try {
            Files.createDirectories(Path.of(OUTPUT));
            Files.writeString(Path.of(OUTPUT, "smoketest-result.json"), new GsonBuilder().setPrettyPrinting().create().toJson(result),
                    StandardCharsets.UTF_8);
        } catch (IOException e) {
            ImmersiveTanning.LOGGER.error("SMOKETEST could not write result", e);
        }
        log("finished: pass=" + pass + " (" + reason + ")");
        mc.stop();
    }

    private static void log(String message) {
        ImmersiveTanning.LOGGER.info("SMOKETEST {}", message);
    }

    private static final class TooltipSheet extends Screen {
        private TooltipSheet() {
            super(Component.literal("Tooltips"));
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            renderBackground(g, mouseX, mouseY, partialTick);
            TraitRef tough = HideTraitLoader.get(ImmersiveTanning.id("tough"));
            ItemStack[] stacks = {
                    leatherwork(Items.LEATHER_BOOTS, Finish.SUPPLE, 86, 91, null),
                    leatherwork(Items.LEATHER_CHESTPLATE, Finish.HARNESS, 96, 94, null),
                    ModItems.leather(Finish.HARDENED).create(70, tough, 3),
                    ModItems.WET_TANNED_HIDE.get().create(HideSize.LARGE, 80, tough)};
            int[][] at = {{6, 16}, {width / 2 + 6, 16}, {6, height / 2 + 8}, {width / 2 + 6, height / 2 + 8}};
            for (int i = 0; i < stacks.length; i++) {
                g.renderComponentTooltip(font, Screen.getTooltipFromItem(minecraft, stacks[i]), at[i][0], at[i][1]);
            }
        }
    }

    private ClientSmokeTest() {}
}
