package com.otectus.immersivetanning.test;

import com.otectus.immersivetanning.ImmersiveTanning;
import com.otectus.immersivetanning.command.TanningCommands;
import com.otectus.immersivetanning.config.ServerConfig;
import com.otectus.immersivetanning.recipe.AuxInventory;
import com.otectus.immersivetanning.recipe.AuxiliaryIngredient;
import com.otectus.immersivetanning.recipe.LeatherworkingRecipe;
import com.otectus.immersivetanning.recipe.TanningData;
import com.otectus.immersivetanning.registry.ModItems;
import com.otectus.immersivetanning.registry.ModRecipeTypes;
import com.otectus.immersivetanning.registry.ModTags;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/**
 * Bench recipes that name the crafting recipes they replace ({@code replaces}): only what they name, only when they can
 * be made and the named recipe makes the same item, and never past the switches and blacklists. The test datapack
 * stands vanilla diamond armor and prismarine in for Ice and Fire's armor and scales.
 */
@GameTestHolder(ImmersiveTanning.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ReplacementGameTests {
    private static final ResourceLocation STAND_IN = ImmersiveTanning.id("test/scale_chestplate");
    private static final ResourceLocation CHESTPLATE = ResourceLocation.fromNamespaceAndPath("minecraft", "diamond_chestplate");

    @GameTest(template = "empty")
    public static void explicitReplacementTakesOnlyWhatItNames(GameTestHelper h) {
        TanningData data = TanningData.current();
        RecipeManager manager = h.getLevel().getServer().getRecipeManager();
        LeatherworkingRecipe stitched = data.recipe(STAND_IN);
        h.assertTrue(stitched != null && stitched.leather() == 2 && stitched.auxiliary().size() == 1
                && stitched.auxiliary().get(0).count() == 8 && stitched.auxiliary().get(0).ingredient().test(new ItemStack(Items.PRISMARINE_SHARD))
                && stitched.seam().equals(ImmersiveTanning.id("chestplate")) && stitched.replaces().equals(List.of(CHESTPLATE)),
                "The stand-in bench recipe loads with its leather, scales, seam and replaced recipe");
        h.assertTrue(manager.byKey(CHESTPLATE).isEmpty() && data.suppressedRecipes().get(CHESTPLATE) == Items.DIAMOND_CHESTPLATE,
                "The crafting recipe it names is disabled");
        h.assertTrue(manager.byKey(ResourceLocation.fromNamespaceAndPath("minecraft", "diamond_helmet")).isPresent(), "Recipes nobody names stay");
        h.assertTrue(manager.byKey(ResourceLocation.fromNamespaceAndPath("minecraft", "diamond_boots")).isPresent()
                && note(data, "Kept minecraft:diamond_boots (named by immersive_tanning:test/scale_mismatch): it makes minecraft:diamond_boots, not minecraft:diamond_helmet"),
                "A named recipe that makes something else stays, got " + data.notes());
        h.assertTrue(manager.byKey(ResourceLocation.fromNamespaceAndPath("minecraft", "diamond_leggings")).isPresent()
                && note(data, "Kept the crafting recipes immersive_tanning:test/scale_unmakeable replaces: auxiliary 1 matches no item"),
                "A bench recipe that can never be made replaces nothing, got " + data.notes());
        h.assertTrue(data.recipe(ImmersiveTanning.id("leatherworking/saddle")).replaces().isEmpty()
                && data.recipe(ImmersiveTanning.id("leatherworking/leather_chestplate")) != null,
                "Bench recipes without replaces load as before");

        h.assertTrue(!ModList.get().isLoaded("iceandfire"), "Ice and Fire is not part of the test server");
        h.assertTrue(data.recipes().stream().noneMatch(r -> r.getId().getPath().startsWith("leatherworking/compat/iceandfire/"))
                && data.notes().stream().noneMatch(n -> n.contains("iceandfire")), "Without Ice and Fire its bench recipes do not load and leave no notes");
        Set<String> tagged = BuiltInRegistries.ITEM.getTag(ModTags.SCALE_BACKED)
                .map(set -> set.stream().map(holder -> holder.unwrapKey().orElseThrow().location().toString()).collect(Collectors.toSet())).orElse(Set.of());
        h.assertTrue(tagged.equals(Set.of("minecraft:diamond_helmet", "minecraft:diamond_chestplate", "minecraft:diamond_leggings", "minecraft:diamond_boots")),
                "The test datapack's scale_backed tag shadows the main one and its optional Ice and Fire entries resolve to nothing, got " + tagged);
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void replacementFollowsTheSwitchesAndRebuildsCleanly(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        RecipeManager manager = server.getRecipeManager();
        boolean replace = ServerConfig.REPLACE_LEATHER_EQUIPMENT_RECIPES.get();
        List<? extends String> recipes = ServerConfig.RECIPE_BLACKLIST.get();
        List<? extends String> mods = ServerConfig.MOD_BLACKLIST.get();
        int benchRecipes = manager.getAllRecipesFor(ModRecipeTypes.LEATHERWORKING.get()).size();
        try {
            ServerConfig.REPLACE_LEATHER_EQUIPMENT_RECIPES.set(false);
            TanningData.rebuild(server);
            h.assertTrue(manager.byKey(CHESTPLATE).isPresent() && TanningData.current().recipe(STAND_IN) != null
                    && manager.byKey(ResourceLocation.fromNamespaceAndPath("minecraft", "leather_chestplate")).isPresent(),
                    "With replacement off every crafting recipe returns and the bench recipes stay");

            ServerConfig.REPLACE_LEATHER_EQUIPMENT_RECIPES.set(true);
            ServerConfig.RECIPE_BLACKLIST.set(List.of(CHESTPLATE.toString()));
            TanningData.rebuild(server);
            h.assertTrue(manager.byKey(CHESTPLATE).isPresent() && TanningData.current().recipe(STAND_IN) != null
                    && note(TanningData.current(), "Kept minecraft:diamond_chestplate (named by immersive_tanning:test/scale_chestplate): it is in recipeBlacklist"),
                    "recipeBlacklist keeps a named recipe next to the bench recipe");

            ServerConfig.RECIPE_BLACKLIST.set(List.of());
            ServerConfig.MOD_BLACKLIST.set(List.of("minecraft"));
            TanningData.rebuild(server);
            h.assertTrue(manager.byKey(CHESTPLATE).isPresent() && TanningData.current().recipe(STAND_IN) == null,
                    "modBlacklist disables the bench recipes of the mod's items and keeps their crafting recipes");

            ServerConfig.MOD_BLACKLIST.set(List.of());
            TanningData.rebuild(server);
            TanningData.rebuild(server);
            h.assertTrue(manager.byKey(CHESTPLATE).isEmpty() && TanningData.current().suppressedRecipes().containsKey(CHESTPLATE),
                    "Back on, the named recipe is disabled again");
            h.assertTrue(TanningData.current().recipesProducing(Items.DIAMOND_CHESTPLATE).size() == 1
                    && manager.getAllRecipesFor(ModRecipeTypes.LEATHERWORKING.get()).size() == benchRecipes,
                    "Repeated rebuilds keep one bench recipe per piece and add nothing");
        } finally {
            ServerConfig.REPLACE_LEATHER_EQUIPMENT_RECIPES.set(replace);
            ServerConfig.RECIPE_BLACKLIST.set(recipes);
            ServerConfig.MOD_BLACKLIST.set(mods);
            TanningData.rebuild(server);
        }
        h.succeed();
    }

    /** Real datapack reloads (what /reload does), alone in their batch because a reload replaces every recipe. */
    @GameTest(template = "empty", batch = "datapack_reload")
    public static void datapackReloadsRestoreAndReapplyReplacement(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        boolean replace = ServerConfig.REPLACE_LEATHER_EQUIPMENT_RECIPES.get();
        try {
            ServerConfig.REPLACE_LEATHER_EQUIPMENT_RECIPES.set(false);
            reload(server);
            h.assertTrue(server.getRecipeManager().byKey(CHESTPLATE).isPresent() && TanningData.current().recipe(STAND_IN) != null,
                    "A reload with replacement off brings the crafting recipe back");

            ServerConfig.REPLACE_LEATHER_EQUIPMENT_RECIPES.set(true);
            reload(server);
            int benchRecipes = server.getRecipeManager().getAllRecipesFor(ModRecipeTypes.LEATHERWORKING.get()).size();
            h.assertTrue(server.getRecipeManager().byKey(CHESTPLATE).isEmpty() && TanningData.current().recipesProducing(Items.DIAMOND_CHESTPLATE).size() == 1,
                    "A reload with replacement on disables it again");

            reload(server);
            h.assertTrue(server.getRecipeManager().byKey(CHESTPLATE).isEmpty()
                    && server.getRecipeManager().getAllRecipesFor(ModRecipeTypes.LEATHERWORKING.get()).size() == benchRecipes
                    && TanningData.current().recipesProducing(Items.DIAMOND_CHESTPLATE).size() == 1,
                    "Another reload keeps the same recipes, without duplicates or stale entries");
        } finally {
            if (ServerConfig.REPLACE_LEATHER_EQUIPMENT_RECIPES.get() != replace) {
                ServerConfig.REPLACE_LEATHER_EQUIPMENT_RECIPES.set(replace);
                reload(server);
            }
        }
        h.succeed();
    }

    /** Reloads the selected datapacks and waits on the server thread, running its queued tasks, until it is applied. */
    private static void reload(MinecraftServer server) {
        CompletableFuture<Void> done = server.reloadResources(server.getPackRepository().getSelectedIds());
        server.managedBlock(done::isDone);
        done.join();
    }

    private static boolean note(TanningData data, String text) {
        return data.notes().contains(text);
    }

    @GameTest(template = "empty")
    public static void unmakeableExplicitBenchRecipeIsFilteredAndFallbackStays(GameTestHelper h) {
        TanningData data = TanningData.current();
        ResourceLocation unmakeableId = ImmersiveTanning.id("test/scale_unmakeable");
        h.assertTrue(data.recipe(unmakeableId) == null && data.disabledBenchRecipes().containsKey(unmakeableId),
                "An unmakeable bench recipe is excluded from active offers and recorded in disabledBenchRecipes");
        h.assertTrue(h.getLevel().getServer().getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath("minecraft", "diamond_leggings")).isPresent(),
                "Its fallback crafting recipe stays active");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void auxInventoryFlowMatchingAndToolProtection(GameTestHelper h) {
        FakePlayer player = TestSupport.player(h);
        player.getInventory().setItem(0, new ItemStack(Items.IRON_INGOT, 1));
        player.getInventory().setItem(1, new ItemStack(Items.GOLD_INGOT, 1));
        player.getInventory().setItem(2, new ItemStack(ModItems.TANNERS_KNIFE.get()));
        player.getInventory().setItem(3, new ItemStack(ModItems.AWL.get()));
        List<AuxiliaryIngredient> overlapping = List.of(
                new AuxiliaryIngredient(Ingredient.of(Items.IRON_INGOT, Items.GOLD_INGOT), 1),
                new AuxiliaryIngredient(Ingredient.of(Items.IRON_INGOT), 1)
        );
        h.assertTrue(AuxInventory.hasAll(player, overlapping, -1),
                "Flow matching solves broad-before-narrow overlap without greedy starvation");
        List<ItemStack> taken = AuxInventory.take(player, overlapping, -1);
        h.assertTrue(taken != null && taken.size() == 2 && player.getInventory().getItem(0).isEmpty()
                && player.getInventory().getItem(1).isEmpty(), "Both overlapping items are consumed cleanly");

        List<AuxiliaryIngredient> asksTool = List.of(new AuxiliaryIngredient(Ingredient.of(ModItems.AWL.get()), 1));
        h.assertTrue(!AuxInventory.hasAll(player, asksTool, -1), "Protected awl slot is never consumed as an auxiliary");
        player.getInventory().setItem(4, new ItemStack(Items.STRING, 1));
        List<AuxiliaryIngredient> asksProtected = List.of(new AuxiliaryIngredient(Ingredient.of(Items.STRING), 1));
        h.assertTrue(!AuxInventory.hasAll(player, asksProtected, 4), "Explicitly protected slot is never consumed");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void filteredReportAndMultiVariantDetection(GameTestHelper h) {
        var source = h.getLevel().getServer().createCommandSourceStack();
        for (String section : new String[]{"all", "recipes", "hides", "compat", "config"}) {
            List<String> lines = TanningCommands.reportLines(source, section);
            h.assertTrue(!lines.isEmpty() && lines.get(0).contains("[" + section + "]"),
                    "Filtered report section " + section + " produces structured diagnostics");
        }
        List<String> notes = new ArrayList<>();
        var saddleUpgrade = new ShapelessRecipe("", CraftingBookCategory.EQUIPMENT,
                new ItemStack(Items.LEATHER_HORSE_ARMOR), NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.LEATHER), Ingredient.of(Items.SADDLE)));
        h.assertTrue(TanningData.detect(ImmersiveTanning.id("test/saddle_upgrade"), saddleUpgrade, new ItemStack(Items.LEATHER_HORSE_ARMOR), notes) == null,
                "Non-damageable equipment ingredients (like Saddle) are treated as upgrades, not auto-routed");

        var variantA = new ShapelessRecipe("", CraftingBookCategory.EQUIPMENT,
                new ItemStack(Items.LEATHER_BOOTS), NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.LEATHER), Ingredient.of(Items.IRON_NUGGET)));
        var variantB = new ShapelessRecipe("", CraftingBookCategory.EQUIPMENT,
                new ItemStack(Items.LEATHER_BOOTS), NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.LEATHER), Ingredient.of(Items.GOLD_NUGGET)));
        java.util.Set<ResourceLocation> usedIds = new java.util.HashSet<>();
        java.util.Map<ResourceLocation, String> kept = new java.util.HashMap<>();
        LeatherworkingRecipe detA = TanningData.detect(ImmersiveTanning.id("test/boots_iron"), variantA, new ItemStack(Items.LEATHER_BOOTS), notes, usedIds, kept);
        if (detA != null) usedIds.add(detA.getId());
        LeatherworkingRecipe detB = TanningData.detect(ImmersiveTanning.id("test/boots_gold"), variantB, new ItemStack(Items.LEATHER_BOOTS), notes, usedIds, kept);
        h.assertTrue(detA != null && detB != null && !detA.getId().equals(detB.getId()),
                "Multiple distinct recipes producing the same item receive unique auto IDs");
        h.succeed();
    }

    private ReplacementGameTests() {}
}
