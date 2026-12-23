package com.otectus.immersivetanning.leather;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.otectus.immersivetanning.registry.ModDataComponents;
import com.otectus.immersivetanning.trait.TraitRef;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.UUID;

/**
 * The long-term identity of a piece made at the Leatherworker's Bench: Integrity (how well the hide was prepared),
 * Workmanship (how well it was stitched), Finish (what the leather was made to do) and an optional innate trait.
 * Stored in {@link ModDataComponents#LEATHERWORK_DATA} so other mods' data is left alone; stacks without it behave
 * exactly like ordinary items.
 */
public record LeatherworkData(Finish finish, int integrity, int workmanship, @Nullable TraitRef trait, @Nullable String crafter) {
    public static final String ROOT = "immersive_tanning";
    public static final int VERSION = 1;
    public static final String CARRY = "DurabilityCarry";
    /** Kept as a constant name for diagnostics/tests. */
    public static final String CRAFTER_UUID = "CrafterUUID";

    public static final Codec<LeatherworkData> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Finish.CODEC.fieldOf("finish").forGetter(LeatherworkData::finish),
            Codec.INT.fieldOf("integrity").forGetter(LeatherworkData::integrity),
            Codec.INT.fieldOf("workmanship").forGetter(LeatherworkData::workmanship),
            TraitRef.CODEC.optionalFieldOf("trait").forGetter(d -> Optional.ofNullable(d.trait())),
            Codec.STRING.optionalFieldOf("crafter").forGetter(d -> Optional.ofNullable(d.crafter()))
    ).apply(inst, (finish, integrity, workmanship, trait, crafter) ->
            new LeatherworkData(finish, integrity, workmanship, trait.orElse(null), crafter.orElse(null))));

    public static final StreamCodec<RegistryFriendlyByteBuf, LeatherworkData> STREAM_CODEC = StreamCodec.composite(
            Finish.STREAM_CODEC, LeatherworkData::finish,
            ByteBufCodecs.VAR_INT, LeatherworkData::integrity,
            ByteBufCodecs.VAR_INT, LeatherworkData::workmanship,
            ByteBufCodecs.optional(TraitRef.STREAM_CODEC), d -> Optional.ofNullable(d.trait()),
            ByteBufCodecs.optional(ByteBufCodecs.STRING_UTF8), d -> Optional.ofNullable(d.crafter()),
            (finish, integrity, workmanship, trait, crafter) ->
                    new LeatherworkData(finish, integrity, workmanship, trait.orElse(null), crafter.orElse(null))
    );

    public LeatherworkData {
        integrity = Mth.clamp(integrity, 0, 100);
        workmanship = Mth.clamp(workmanship, 0, 100);
    }

    public TanningQuality quality() {
        return TanningQuality.fromScore(overallScore());
    }

    public int overallScore() {
        return TanningQuality.overallScore(integrity, workmanship);
    }

    public static boolean has(ItemStack stack) {
        return stack.has(ModDataComponents.LEATHERWORK_DATA.get());
    }

    public static Optional<LeatherworkData> get(ItemStack stack) {
        return Optional.ofNullable(stack.get(ModDataComponents.LEATHERWORK_DATA.get()));
    }

    /** Records the player who stitched the piece. Only the bench calls this; {@link #apply} leaves it in place. */
    public static void stampCrafter(ItemStack stack, UUID player) {
        stack.set(ModDataComponents.CRAFTER_ID.get(), player);
    }

    /** The player who stitched the piece, when a player did. */
    public static Optional<UUID> crafterId(ItemStack stack) {
        return Optional.ofNullable(stack.get(ModDataComponents.CRAFTER_ID.get()));
    }

    /**
     * Writes this identity onto the stack, keeping any durability carry already accumulated, and records the
     * scale-backed profile when the item is scale-backed (see {@link LeatherworkProfile}).
     */
    public void apply(ItemStack stack) {
        stack.set(ModDataComponents.LEATHERWORK_DATA.get(), this);
        LeatherworkProfile.record(stack);
    }
}
