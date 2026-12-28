package com.otectus.immersivetanning.hide;

import com.otectus.immersivetanning.item.RawHideItem;
import com.otectus.immersivetanning.recipe.HideMountingRecipe;
import com.otectus.immersivetanning.registry.ModRecipeTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;

import java.util.Optional;

/**
 * What the Tanner's Rack accepts as a raw hide: this mod's raw hides, then any item a hide mounting recipe names
 * (Butchery skins, modded pelts). Works on both sides; on the client a mounted trait is not resolved, which only
 * matters to the server.
 */
public final class HideItems {

    /** The raw hide a stack mounts as, if the rack accepts it. */
    public static Optional<HideData> resolve(Level level, ItemStack stack) {
        if (stack.isEmpty()) return Optional.empty();
        if (stack.getItem() instanceof RawHideItem raw) return Optional.of(raw.data(stack));
        return recipe(level, stack).map(HideMountingRecipe::hide);
    }

    public static boolean isMountable(Level level, ItemStack stack) {
        return stack.getItem() instanceof RawHideItem || recipe(level, stack).isPresent();
    }

    /**
     * The mounting recipe for a foreign hide item; empty for this mod's raw hides and anything else.
     * When multiple recipes match (e.g. a trait-carrying override over a generic bundle), precedence is deterministic:
     * custom pack namespace > has trait > immersive_tanning over alexsbutchery > larger hide size > recipe id.
     */
    public static Optional<HideMountingRecipe> recipe(Level level, ItemStack stack) {
        if (stack.isEmpty() || stack.getItem() instanceof RawHideItem) return Optional.empty();
        RecipeHolder<HideMountingRecipe> best = null;
        for (RecipeHolder<HideMountingRecipe> holder : level.getRecipeManager().getAllRecipesFor(ModRecipeTypes.HIDE_MOUNTING.get())) {
            if (!holder.value().accepts(stack)) continue;
            if (best == null || comparePrecedence(holder.id(), holder.value(), best.id(), best.value()) < 0) best = holder;
        }
        return best == null ? Optional.empty() : Optional.of(best.value());
    }

    private static int comparePrecedence(net.minecraft.resources.ResourceLocation aId, HideMountingRecipe a,
                                         net.minecraft.resources.ResourceLocation bId, HideMountingRecipe b) {
        int aRank = namespaceRank(aId.getNamespace());
        int bRank = namespaceRank(bId.getNamespace());
        if (aRank != bRank) return Integer.compare(aRank, bRank);
        boolean aTrait = a.trait() != null;
        boolean bTrait = b.trait() != null;
        if (aTrait != bTrait) return aTrait ? -1 : 1;
        if (a.size() != b.size()) return Integer.compare(b.size().ordinal(), a.size().ordinal());
        return aId.toString().compareTo(bId.toString());
    }

    private static int namespaceRank(String ns) {
        if ("alexsbutchery".equals(ns)) return 2;
        if ("immersive_tanning".equals(ns)) return 1;
        return 0;
    }

    private HideItems() {}
}
