package com.otectus.immersivetanning.mixin;

import com.otectus.immersivetanning.effect.LeatherworkEffects;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Applied after the default priority, so it also reaches an ItemStack#hurtAndBreak that another mod modified. */
@Mixin(value = ItemStack.class, priority = 1500)
public abstract class ItemStackMixin {

    /** Scales incoming durability damage for leatherwork before Unbreaking is applied. */
    @ModifyVariable(
            method = "hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Consumer;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;processDurabilityChange(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;I)I",
                    shift = At.Shift.BEFORE),
            argsOnly = true, ordinal = 0)
    private int immersive_tanning$scaleDurabilityDamage(int amount) {
        return LeatherworkEffects.adjustDamage((ItemStack) (Object) this, amount);
    }
}
