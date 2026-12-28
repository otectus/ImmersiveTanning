package com.otectus.immersivetanning.smoketest;

import com.otectus.immersivetanning.client.compat.jei.LeatherworkingCategory;
import com.otectus.immersivetanning.client.compat.jei.TanneryCategory;
import com.otectus.immersivetanning.recipe.LeatherworkingRecipe;
import com.otectus.immersivetanning.registry.ModItems;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.Map;

/** Captures the JEI runtime and isolates all JEI calls from {@link ClientSmokeTest} so {@code -PwithoutOptionalMods} loads cleanly. */
@JeiPlugin
public class SmokeJeiPlugin implements IModPlugin {
    static volatile IJeiRuntime runtime;

    @Override
    public ResourceLocation getPluginUid() {
        return new ResourceLocation(SmokeTestAgent.MOD_ID, "jei");
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        runtime = jeiRuntime;
    }

    static void showTanneryAndCheckTools(Map<String, Object> checks) {
        if (runtime != null) {
            runtime.getRecipesGui().showTypes(List.of(TanneryCategory.TYPE));
            checks.put("jei_runtime", true);
            var ingredients = runtime.getIngredientManager().getAllIngredients(VanillaTypes.ITEM_STACK);
            boolean hasAwl = ingredients.stream().anyMatch(s -> s.is(ModItems.AWL.get()));
            boolean hasKnife = ingredients.stream().anyMatch(s -> s.is(ModItems.TANNERS_KNIFE.get()));
            checks.put("jei_tools_registered", hasAwl && hasKnife);
        } else {
            checks.put("jei_runtime", false);
        }
    }

    static void showLeatherworking() {
        if (runtime != null) runtime.getRecipesGui().showTypes(List.of(LeatherworkingCategory.TYPE));
    }

    static void showBook() {
        if (runtime != null) {
            var focus = runtime.getJeiHelpers().getFocusFactory().createFocus(
                    RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, new ItemStack(Items.BOOK));
            runtime.getRecipesGui().show(focus);
        }
    }

    static void showBenchOutput(Map<String, Object> checks) {
        if (runtime == null) {
            checks.put("jei_bench_output_not_crafting", false);
            return;
        }
        Item dragon = ForgeRegistries.ITEMS.getValue(new ResourceLocation("iceandfire", "armor_red_chestplate"));
        Item item = dragon == null || dragon == Items.AIR ? Items.LEATHER_CHESTPLATE : dragon;
        var focus = runtime.getJeiHelpers().getFocusFactory().createFocus(
                RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, new ItemStack(item));
        List<LeatherworkingRecipe> bench = runtime.getRecipeManager().createRecipeLookup(LeatherworkingCategory.TYPE)
                .limitFocus(List.of(focus)).get().filter(r -> r.result().is(item)).toList();
        long crafting = runtime.getRecipeManager().createRecipeLookup(RecipeTypes.CRAFTING).limitFocus(List.of(focus)).get().count();
        checks.put("jei_bench_output_not_crafting", bench.size() == 1 && crafting == 0);
        checks.put("jei_bench_output_detail", bench.stream().map(r -> r.getId() + ": " + r.leather() + " leather, "
                + r.auxiliary().stream().map(a -> a.count() + " " + a.displayStack().getHoverName().getString()).toList()).toList() + ", crafting recipes " + crafting);
        runtime.getRecipesGui().show(focus);
    }
}
