package com.otectus.immersivetanning.recipe;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * JSON format:
 * <pre>
 * {
 *   "type": "immersive_tanning:leatherworking",
 *   "leather": 5,
 *   "auxiliary": [{"ingredient": {"item": "minecraft:string"}, "count": 2}],
 *   "result": {"id": "minecraft:saddle"},
 *   "seam": "immersive_tanning:saddle",
 *   "work_pattern": "immersive_tanning:saddle",
 *   "replaces": ["minecraft:saddle"]
 * }
 * </pre>
 */
public class LeatherworkingRecipeSerializer implements RecipeSerializer<LeatherworkingRecipe> {

    private static final Codec<List<ResourceLocation>> REPLACES_CODEC = Codec.either(
            ResourceLocation.CODEC.listOf(),
            ResourceLocation.CODEC
    ).xmap(
            either -> either.map(list -> list, List::of),
            Either::left
    );

    public static final MapCodec<LeatherworkingRecipe> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
            Codec.intRange(1, 64).fieldOf("leather").forGetter(LeatherworkingRecipe::leather),
            AuxiliaryIngredient.CODEC.listOf().optionalFieldOf("auxiliary", List.of()).forGetter(LeatherworkingRecipe::auxiliary),
            ItemStack.STRICT_CODEC.fieldOf("result").forGetter(LeatherworkingRecipe::result),
            ResourceLocation.CODEC.optionalFieldOf("seam").forGetter(r -> Optional.ofNullable(r.explicitSeam())),
            ResourceLocation.CODEC.optionalFieldOf("work_pattern").forGetter(r -> Optional.ofNullable(r.workPattern())),
            REPLACES_CODEC.optionalFieldOf("replaces", List.of()).forGetter(LeatherworkingRecipe::replaces)
    ).apply(inst, (leather, aux, result, seam, workPattern, replaces) -> {
        LeatherworkingRecipe recipe = new LeatherworkingRecipe(null, leather, aux, result, seam.orElse(null), false, null, replaces);
        workPattern.ifPresent(recipe::setWorkPattern);
        return recipe;
    }));

    public static final StreamCodec<RegistryFriendlyByteBuf, LeatherworkingRecipe> STREAM_CODEC = StreamCodec.of(
            LeatherworkingRecipeSerializer::toNetwork,
            LeatherworkingRecipeSerializer::fromNetwork
    );

    @Override
    public MapCodec<LeatherworkingRecipe> codec() {
        return CODEC;
    }

    @Override
    public StreamCodec<RegistryFriendlyByteBuf, LeatherworkingRecipe> streamCodec() {
        return STREAM_CODEC;
    }

    private static LeatherworkingRecipe fromNetwork(RegistryFriendlyByteBuf buf) {
        ResourceLocation id = buf.readResourceLocation();
        int leather = buf.readVarInt();
        int auxCount = buf.readVarInt();
        List<AuxiliaryIngredient> aux = new ArrayList<>(auxCount);
        for (int i = 0; i < auxCount; i++) aux.add(AuxiliaryIngredient.STREAM_CODEC.decode(buf));
        ItemStack result = ItemStack.STREAM_CODEC.decode(buf);
        ResourceLocation seam = buf.readBoolean() ? buf.readResourceLocation() : null;
        boolean auto = buf.readBoolean();
        ResourceLocation source = buf.readBoolean() ? buf.readResourceLocation() : null;
        LeatherworkingRecipe recipe = new LeatherworkingRecipe(id, leather, aux, result, seam, auto, source);
        recipe.resolveSeam(buf.readResourceLocation());
        if (buf.readBoolean()) recipe.setWorkPattern(buf.readResourceLocation());
        recipe.resolvePattern(buf.readResourceLocation(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
        return recipe;
    }

    private static void toNetwork(RegistryFriendlyByteBuf buf, LeatherworkingRecipe recipe) {
        buf.writeResourceLocation(recipe.getId());
        buf.writeVarInt(recipe.leather());
        buf.writeVarInt(recipe.auxiliary().size());
        for (AuxiliaryIngredient a : recipe.auxiliary()) AuxiliaryIngredient.STREAM_CODEC.encode(buf, a);
        ItemStack.STREAM_CODEC.encode(buf, recipe.result());
        buf.writeBoolean(recipe.explicitSeam() != null);
        if (recipe.explicitSeam() != null) buf.writeResourceLocation(recipe.explicitSeam());
        buf.writeBoolean(recipe.isAuto());
        buf.writeBoolean(recipe.sourceRecipe() != null);
        if (recipe.sourceRecipe() != null) buf.writeResourceLocation(recipe.sourceRecipe());
        buf.writeResourceLocation(recipe.seam());
        buf.writeBoolean(recipe.workPattern() != null);
        if (recipe.workPattern() != null) buf.writeResourceLocation(recipe.workPattern());
        buf.writeResourceLocation(recipe.resolvedPattern());
        buf.writeVarInt(recipe.patternCuts());
        buf.writeVarInt(recipe.patternPanels());
        buf.writeVarInt(recipe.patternStitches());
    }
}
