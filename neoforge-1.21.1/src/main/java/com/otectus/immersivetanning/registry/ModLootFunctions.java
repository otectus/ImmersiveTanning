package com.otectus.immersivetanning.registry;

import com.otectus.immersivetanning.ImmersiveTanning;
import com.otectus.immersivetanning.loot.SetHideTraitFunction;
import com.otectus.immersivetanning.loot.SetLeatherworkFunction;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModLootFunctions {
    public static final DeferredRegister<LootItemFunctionType<?>> LOOT_FUNCTIONS =
            DeferredRegister.create(Registries.LOOT_FUNCTION_TYPE, ImmersiveTanning.MOD_ID);

    public static final DeferredHolder<LootItemFunctionType<?>, LootItemFunctionType<SetHideTraitFunction>> SET_HIDE_TRAIT =
            LOOT_FUNCTIONS.register("set_hide_trait", () -> new LootItemFunctionType<>(SetHideTraitFunction.CODEC));

    public static final DeferredHolder<LootItemFunctionType<?>, LootItemFunctionType<SetLeatherworkFunction>> SET_LEATHERWORK =
            LOOT_FUNCTIONS.register("set_leatherwork", () -> new LootItemFunctionType<>(SetLeatherworkFunction.CODEC));

    private ModLootFunctions() {}
}
