package com.otectus.immersivetanning.recipe;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.otectus.immersivetanning.hide.HideSize;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;

import java.util.Optional;

/**
 * JSON format:
 * <pre>
 * {
 *   "type": "immersive_tanning:hide_mounting",
 *   "neoforge:conditions": [{"type": "neoforge:mod_loaded", "modid": "butchery"}],
 *   "ingredient": [{"item": "butchery:cow_skin"}, {"item": "butchery:donkey_skin"}],
 *   "size": "large",
 *   "trait": "immersive_tanning:insulating"
 * }
 * </pre>
 */
public class HideMountingRecipeSerializer implements RecipeSerializer<HideMountingRecipe> {

    public static final MapCodec<HideMountingRecipe> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
            Ingredient.CODEC_NONEMPTY.fieldOf("ingredient").forGetter(HideMountingRecipe::ingredient),
            HideSize.CODEC.fieldOf("size").forGetter(HideMountingRecipe::size),
            ResourceLocation.CODEC.optionalFieldOf("trait").forGetter(r -> Optional.ofNullable(r.trait()))
    ).apply(inst, (ingredient, size, trait) -> new HideMountingRecipe(ingredient, size, trait.orElse(null))));

    public static final StreamCodec<RegistryFriendlyByteBuf, HideMountingRecipe> STREAM_CODEC = StreamCodec.composite(
            Ingredient.CONTENTS_STREAM_CODEC, HideMountingRecipe::ingredient,
            HideSize.STREAM_CODEC, HideMountingRecipe::size,
            ByteBufCodecs.optional(ResourceLocation.STREAM_CODEC), r -> Optional.ofNullable(r.trait()),
            (ingredient, size, trait) -> new HideMountingRecipe(ingredient, size, trait.orElse(null))
    );

    @Override
    public MapCodec<HideMountingRecipe> codec() {
        return CODEC;
    }

    @Override
    public StreamCodec<RegistryFriendlyByteBuf, HideMountingRecipe> streamCodec() {
        return STREAM_CODEC;
    }
}
