package com.otectus.immersivetanning.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.otectus.immersivetanning.leather.BindingLeather;
import com.otectus.immersivetanning.registry.ModItems;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;
import net.neoforged.neoforge.common.crafting.ICustomIngredient;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Applied after the default priority, so it chains cleanly with performance mods (FastSuite, ModernFix).
 *
 * <p>Uses MixinExtras {@link ModifyReturnValue} plus reference memoization so unaffected ingredients allocate zero
 * objects and perform zero repeated array scans on {@code getItems()} / {@code test()}. Custom ingredients are left to
 * their own predicates (children of {@code CompoundIngredient} swap individually), except {@link DataComponentIngredient}
 * where both {@code getItems()} and {@code test()} preserve exact component predicates across Binding Leather.</p>
 */
@Mixin(value = Ingredient.class, priority = 1500)
public abstract class IngredientMixin {
    @Shadow
    @Nullable
    private ItemStack[] itemStacks;

    @Shadow
    @Nullable
    private ICustomIngredient customIngredient;

    @Unique
    @Nullable
    private ItemStack[] immersive_tanning$checked;

    @Unique
    @Nullable
    private ItemStack[] immersive_tanning$swapped;

    @ModifyReturnValue(method = "getItems", at = @At("RETURN"))
    private ItemStack[] immersive_tanning$bindingLeather(ItemStack[] items) {
        if (items == null) return null;
        if (this.customIngredient != null && !(this.customIngredient instanceof DataComponentIngredient)) {
            return items;
        }
        if (items == this.immersive_tanning$checked) {
            return this.immersive_tanning$swapped != null ? this.immersive_tanning$swapped : items;
        }
        ItemStack[] swapped = BindingLeather.swap(items);
        if (swapped == null) {
            this.immersive_tanning$checked = items;
            this.immersive_tanning$swapped = null;
            return items;
        }
        if (items == this.itemStacks) {
            this.itemStacks = swapped;
            this.immersive_tanning$checked = swapped;
            this.immersive_tanning$swapped = null;
        } else {
            this.immersive_tanning$checked = items;
            this.immersive_tanning$swapped = swapped;
        }
        return swapped;
    }

    @Inject(method = "test(Lnet/minecraft/world/item/ItemStack;)Z", at = @At("HEAD"), cancellable = true)
    private void immersive_tanning$testComponentBindingLeather(@Nullable ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (stack == null || !(this.customIngredient instanceof DataComponentIngredient) || !BindingLeather.available()) return;
        if (stack.is(ModItems.BINDING_LEATHER.get())) {
            cir.setReturnValue(this.customIngredient.test(stack.transmuteCopy(Items.LEATHER, stack.getCount())));
        } else if (stack.is(Items.LEATHER)) {
            cir.setReturnValue(false);
        }
    }
}
