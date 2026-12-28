package com.otectus.immersivetanning.mixin;

import com.otectus.immersivetanning.leather.BindingLeather;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Applied after the default priority, so it injects into the method bodies that performance mods (FastSuite, ModernFix)
 * put in place with {@code @Overwrite}; their {@code getItems} no longer writes the vanilla cache field itself.
 *
 * <p>Only standard {@link Ingredient} instances (item, tag, and multi-entry JSON arrays, plus {@code CompoundIngredient}
 * children which are themselves {@code Ingredient.class}) are swapped so custom NBT/difference ingredient subclasses
 * never desynchronize {@code getItems()} display from {@code test(ItemStack)} matching. Memoizes the last inspected
 * array reference so subsequent calls perform zero array scans and zero allocations even under external caches.</p>
 */
@Mixin(value = Ingredient.class, priority = 1500)
public abstract class IngredientMixin {
    @Shadow
    private ItemStack[] itemStacks;

    @Unique
    private ItemStack[] immersive_tanning$checked;

    @Unique
    private ItemStack[] immersive_tanning$swapped;

    @Inject(method = "getItems", at = @At("RETURN"), cancellable = true)
    private void immersive_tanning$bindingLeather(CallbackInfoReturnable<ItemStack[]> cir) {
        ItemStack[] items = cir.getReturnValue();
        if (items == null || ((Object) this).getClass() != Ingredient.class) return;
        if (items == this.immersive_tanning$checked) {
            if (this.immersive_tanning$swapped != null) cir.setReturnValue(this.immersive_tanning$swapped);
            return;
        }
        ItemStack[] swapped = BindingLeather.swap(items);
        if (swapped == null) {
            this.immersive_tanning$checked = items;
            this.immersive_tanning$swapped = null;
            return;
        }
        if (items == this.itemStacks) {
            this.itemStacks = swapped;
            this.immersive_tanning$checked = swapped;
            this.immersive_tanning$swapped = null;
        } else {
            this.immersive_tanning$checked = items;
            this.immersive_tanning$swapped = swapped;
        }
        cir.setReturnValue(swapped);
    }
}
