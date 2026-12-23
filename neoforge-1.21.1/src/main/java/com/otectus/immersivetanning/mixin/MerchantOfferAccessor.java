package com.otectus.immersivetanning.mixin;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Optional;

/** Exposes {@link MerchantOffer}'s full constructor so trade conversions preserve {@code rewardExp}. */
@Mixin(MerchantOffer.class)
public interface MerchantOfferAccessor {
    @Invoker("<init>")
    static MerchantOffer create(ItemCost baseCostA, Optional<ItemCost> costB, ItemStack result,
                                int uses, int maxUses, boolean rewardExp, int specialPriceDiff,
                                int demand, float priceMultiplier, int xp) {
        throw new AssertionError();
    }
}
