package com.otectus.immersivetanning.recipe;

import com.otectus.immersivetanning.registry.ModItems;
import com.otectus.immersivetanning.registry.ModRecipeSerializers;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * One vanilla leather alone in a crafting grid becomes one Binding Leather, so leather a player already holds is never
 * stranded. It compares items directly: an ordinary ingredient cannot name vanilla leather any more (see IngredientMixin).
 */
public class LeatherConversionRecipe extends CustomRecipe {

    public LeatherConversionRecipe(CraftingBookCategory category) {
        super(category);
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        int leather = 0;
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.isEmpty()) continue;
            if (!stack.is(Items.LEATHER)) return false;
            leather++;
        }
        return leather == 1;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (!stack.isEmpty() && stack.is(Items.LEATHER)) {
                return com.otectus.immersivetanning.leather.BindingLeather.replace(stack.copyWithCount(1));
            }
        }
        return new ItemStack(ModItems.BINDING_LEATHER.get());
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 1;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipeSerializers.LEATHER_CONVERSION.get();
    }
}
