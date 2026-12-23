package com.otectus.immersivetanning.loot;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.otectus.immersivetanning.compat.geneticanimals.GeneticAnimals;
import com.otectus.immersivetanning.hide.HideSourceLoader;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;
import org.jetbrains.annotations.NotNull;

/**
 * Adds the hide an entity's hide source names to its death loot and, by default, removes the leather it would
 * otherwise drop (see {@link HideDrops}). Applies only to the entity's own loot table, never to chests or fishing
 * opened by an entity. Genetic Animals entities are left to their death drops ({@code GeneticAnimalsDrops}), even if a
 * datapack gives them a loot table, so no hide is ever decided twice.
 */
public class HideDropModifier extends LootModifier {
    public static final MapCodec<HideDropModifier> CODEC = RecordCodecBuilder.mapCodec(inst -> codecStart(inst).apply(inst, HideDropModifier::new));

    public HideDropModifier(LootItemCondition[] conditions) {
        super(conditions);
    }

    @Override
    protected @NotNull ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext context) {
        Entity entity = context.getParamOrNull(LootContextParams.THIS_ENTITY);
        if (!(entity instanceof LivingEntity living) || !context.hasParam(LootContextParams.DAMAGE_SOURCE)) return loot;
        // Some mobs have no table at all, and their deaths still query one.
        if (living.getLootTable() == null || !context.getQueriedLootTableId().equals(living.getLootTable().location())
                || GeneticAnimals.owns(living.getType())) return loot;
        HideSourceLoader.HideSource source = HideSourceLoader.forEntity(living.getType());
        if (source == null) return loot;

        Entity killer = context.getParamOrNull(LootContextParams.ATTACKING_ENTITY);
        int looting = HideDrops.lootingLevel(living, killer);
        HideDrops.apply(loot, living, source, killer, looting, context.getRandom());
        return loot;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
