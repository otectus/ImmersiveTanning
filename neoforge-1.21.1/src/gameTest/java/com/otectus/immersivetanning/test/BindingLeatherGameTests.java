package com.otectus.immersivetanning.test;

import com.otectus.immersivetanning.ImmersiveTanning;
import com.otectus.immersivetanning.leather.BindingLeather;
import com.otectus.immersivetanning.leather.Finish;
import com.otectus.immersivetanning.loot.BindingLeatherLootModifier;
import com.otectus.immersivetanning.recipe.LeatherConversionRecipe;
import com.otectus.immersivetanning.recipe.TanningData;
import com.otectus.immersivetanning.registry.ModItems;
import com.otectus.immersivetanning.registry.ModTags;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Optional;

/** Binding Leather takes vanilla leather's place in ingredients, results, anvil repair, loot and trades. */
@GameTestHolder(ImmersiveTanning.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BindingLeatherGameTests {

    @GameTest(template = "empty")
    public static void ingredientsTakeBindingLeatherInsteadOfLeather(GameTestHelper h) {
        ItemStack binding = new ItemStack(ModItems.BINDING_LEATHER.get());
        ItemStack leather = new ItemStack(Items.LEATHER);
        Ingredient item = Ingredient.of(Items.LEATHER);
        h.assertTrue(item.test(binding) && !item.test(leather), "An ingredient naming leather takes Binding Leather, not leather");
        Ingredient tag = Ingredient.of(Tags.Items.LEATHERS);
        h.assertTrue(tag.test(binding) && !tag.test(leather), "#c:leathers takes Binding Leather, not leather");
        h.assertTrue(!tag.test(new ItemStack(ModItems.leather(Finish.HARNESS))), "Finished leather is cut into Binding Leather first");
        h.assertTrue(item.getItems().length == 1 && item.getItems()[0].is(ModItems.BINDING_LEATHER.get()), "Recipe viewers show Binding Leather");
        h.assertTrue(Items.LEATHER_CHESTPLATE.isValidRepairItem(new ItemStack(Items.LEATHER_CHESTPLATE), binding)
                && !Items.LEATHER_CHESTPLATE.isValidRepairItem(new ItemStack(Items.LEATHER_CHESTPLATE), leather), "Anvils repair leather armor with Binding Leather");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void recipesCraftWithAndMakeBindingLeather(GameTestHelper h) {
        var manager = h.getLevel().getServer().getRecipeManager();
        var access = h.getLevel().registryAccess();
        TransientCraftingContainer grid = grid();
        grid.setItem(0, new ItemStack(ModItems.BINDING_LEATHER.get()));
        for (int i = 1; i <= 3; i++) grid.setItem(i, new ItemStack(Items.PAPER));
        Optional<RecipeHolder<CraftingRecipe>> book = manager.getRecipeFor(RecipeType.CRAFTING, grid.asCraftInput(), h.getLevel());
        h.assertTrue(book.isPresent() && book.get().value().assemble(grid.asCraftInput(), access).is(Items.BOOK), "Binding Leather and paper make a book");
        grid.setItem(0, new ItemStack(Items.LEATHER));
        h.assertTrue(manager.getRecipeFor(RecipeType.CRAFTING, grid.asCraftInput(), h.getLevel()).isEmpty(), "Vanilla leather no longer makes a book");

        var rabbitLeather = manager.byKey(ResourceLocation.fromNamespaceAndPath("minecraft", "leather")).orElseThrow();
        h.assertTrue(rabbitLeather.value().getResultItem(access).is(ModItems.BINDING_LEATHER.get()), "Rabbit hide makes Binding Leather");
        h.assertTrue(TanningData.current().bindingResults() >= 1, "Leather-making recipes are counted");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void leftoverLeatherConvertsOneToOne(GameTestHelper h) {
        var manager = h.getLevel().getServer().getRecipeManager();
        TransientCraftingContainer grid = grid();
        grid.setItem(4, new ItemStack(Items.LEATHER));
        Optional<RecipeHolder<CraftingRecipe>> recipe = manager.getRecipeFor(RecipeType.CRAFTING, grid.asCraftInput(), h.getLevel());
        h.assertTrue(recipe.isPresent() && recipe.get().value() instanceof LeatherConversionRecipe, "A lone leather converts");
        h.assertTrue(recipe.get().value().assemble(grid.asCraftInput(), h.getLevel().registryAccess()).is(ModItems.BINDING_LEATHER.get()), "It becomes Binding Leather");
        grid.setItem(5, new ItemStack(Items.LEATHER));
        h.assertTrue(manager.getRecipeFor(RecipeType.CRAFTING, grid.asCraftInput(), h.getLevel()).map(r -> !(r.value() instanceof LeatherConversionRecipe)).orElse(true),
                "Two leathers are not a conversion");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void lootAndTradesDealInBindingLeather(GameTestHelper h) {
        ObjectArrayList<ItemStack> loot = new ObjectArrayList<>();
        loot.add(new ItemStack(Items.LEATHER, 3));
        loot.add(new ItemStack(Items.BONE));
        BindingLeatherLootModifier.convert(loot);
        h.assertTrue(loot.get(0).is(ModItems.BINDING_LEATHER.get()) && loot.get(0).getCount() == 3 && loot.get(1).is(Items.BONE),
                "Loot leather becomes Binding Leather, other loot is untouched");

        MerchantOffer buy = new MerchantOffer(new ItemCost(Items.LEATHER, 6), Optional.empty(), new ItemStack(Items.EMERALD), 0, 16, 2, 0.05F, 0);
        MerchantOffer swapped = BindingLeather.offer(buy);
        h.assertTrue(swapped.getBaseCostA().is(ModItems.BINDING_LEATHER.get()) && swapped.getBaseCostA().getCount() == 6
                && swapped.getResult().is(Items.EMERALD) && swapped.getMaxUses() == 16, "A leather trade asks for Binding Leather");
        MerchantOffer other = new MerchantOffer(new ItemCost(Items.EMERALD), Optional.empty(), new ItemStack(Items.BREAD), 0, 16, 2, 0.05F, 0);
        h.assertTrue(BindingLeather.offer(other) == other, "Other trades are left alone");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void itemFrameAndNamedConversionPreserveData(GameTestHelper h) {
        var manager = h.getLevel().getServer().getRecipeManager();
        var access = h.getLevel().registryAccess();
        TransientCraftingContainer frameGrid = grid();
        for (int i = 0; i < 9; i++) frameGrid.setItem(i, new ItemStack(i == 4 ? ModItems.BINDING_LEATHER.get() : Items.STICK));
        Optional<RecipeHolder<CraftingRecipe>> frame = manager.getRecipeFor(RecipeType.CRAFTING, frameGrid.asCraftInput(), h.getLevel());
        ItemStack frameOut = frame.map(r -> r.value().assemble(frameGrid.asCraftInput(), access)).orElse(ItemStack.EMPTY);
        h.assertTrue(frameOut.is(Items.ITEM_FRAME) && frameOut.getCount() == 1, "Binding Leather and sticks craft an item frame");
        frameGrid.setItem(4, new ItemStack(Items.LEATHER));
        h.assertTrue(manager.getRecipeFor(RecipeType.CRAFTING, frameGrid.asCraftInput(), h.getLevel()).isEmpty(), "Vanilla leather does not craft an item frame");

        TransientCraftingContainer rabbitGrid = grid();
        rabbitGrid.setItem(0, new ItemStack(Items.RABBIT_HIDE));
        rabbitGrid.setItem(1, new ItemStack(Items.RABBIT_HIDE));
        rabbitGrid.setItem(3, new ItemStack(Items.RABBIT_HIDE));
        rabbitGrid.setItem(4, new ItemStack(Items.RABBIT_HIDE));
        Optional<RecipeHolder<CraftingRecipe>> rabbitRecipe = manager.getRecipeFor(RecipeType.CRAFTING, rabbitGrid.asCraftInput(), h.getLevel());
        ItemStack rabbitOut = rabbitRecipe.map(r -> r.value().assemble(rabbitGrid.asCraftInput(), access)).orElse(ItemStack.EMPTY);
        h.assertTrue(rabbitOut.is(ModItems.BINDING_LEATHER.get()) && rabbitOut.getCount() == 1, "Four rabbit hides craft 1 Binding Leather");

        TransientCraftingContainer convGrid = grid();
        ItemStack named = new ItemStack(Items.LEATHER);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("WaxedLeather"));
        CompoundTag extra = new CompoundTag();
        extra.putString("OtherMod", "kept");
        named.set(DataComponents.CUSTOM_DATA, CustomData.of(extra));
        convGrid.setItem(0, named);
        Optional<RecipeHolder<CraftingRecipe>> conv = manager.getRecipeFor(RecipeType.CRAFTING, convGrid.asCraftInput(), h.getLevel());
        ItemStack converted = conv.map(r -> r.value().assemble(convGrid.asCraftInput(), access)).orElse(ItemStack.EMPTY);
        CustomData preserved = converted.get(DataComponents.CUSTOM_DATA);
        h.assertTrue(converted.is(ModItems.BINDING_LEATHER.get()) && "WaxedLeather".equals(converted.getHoverName().getString())
                && preserved != null && "kept".equals(preserved.copyTag().getString("OtherMod")),
                "Leather conversion preserves custom name and extra DataComponents");

        ItemStack taggedStick = new ItemStack(Items.STICK);
        CompoundTag custom = new CompoundTag();
        custom.putString("Custom", "ok");
        taggedStick.set(DataComponents.CUSTOM_DATA, CustomData.of(custom));
        Ingredient strict = DataComponentIngredient.of(false, taggedStick);
        h.assertTrue(strict.test(taggedStick) && !strict.test(new ItemStack(Items.STICK)), "Custom component ingredients keep exact matching");
        Ingredient plainLeather = Ingredient.of(Items.LEATHER);
        ItemStack[] first = plainLeather.getItems();
        ItemStack[] second = plainLeather.getItems();
        h.assertTrue(first == second && first.length == 1 && first[0].is(ModItems.BINDING_LEATHER.get()),
                "Memoized leather ingredient display array is reused without reallocating");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void conventionalLeatherTagsMatchBindingNotFinished(GameTestHelper h) {
        ItemStack binding = new ItemStack(ModItems.BINDING_LEATHER.get());
        ItemStack leather = new ItemStack(Items.LEATHER);
        ItemStack finished = ModItems.leather(Finish.SUPPLE).create(80, null, 1);
        Ingredient cTag = Ingredient.of(Tags.Items.LEATHERS);
        Ingredient legacyForgeTag = Ingredient.of(ItemTags.create(ResourceLocation.fromNamespaceAndPath("forge", "leather")));
        Ingredient localTag = Ingredient.of(ModTags.LEATHER_INGREDIENTS);
        h.assertTrue(cTag.test(binding) && !cTag.test(leather) && !cTag.test(finished),
                "#c:leathers matches Binding Leather only");
        h.assertTrue(legacyForgeTag.test(binding) && !legacyForgeTag.test(leather) && !legacyForgeTag.test(finished),
                "#forge:leather compat tag matches Binding Leather only");
        h.assertTrue(localTag.test(binding) && localTag.test(finished),
                "#immersive_tanning:leather_ingredients recognizes leather items for recipe analysis");
        h.succeed();
    }

    static TransientCraftingContainer grid() {
        AbstractContainerMenu menu = new AbstractContainerMenu(null, 0) {
            @Override
            public ItemStack quickMoveStack(Player player, int slot) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(Player player) {
                return true;
            }
        };
        return new TransientCraftingContainer(menu, 3, 3);
    }

    private BindingLeatherGameTests() {}
}
