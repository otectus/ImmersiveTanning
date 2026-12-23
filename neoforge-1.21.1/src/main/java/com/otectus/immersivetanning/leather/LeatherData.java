package com.otectus.immersivetanning.leather;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.otectus.immersivetanning.hide.HideData;
import com.otectus.immersivetanning.item.FinishedLeatherItem;
import com.otectus.immersivetanning.registry.ModDataComponents;
import com.otectus.immersivetanning.trait.TraitRef;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * One unit of finished leather. The finish is the item itself (Supple/Harness/Hardened Leather); the stack carries the
 * Integrity of the hide it came from, in steps of {@link HideData#INTEGRITY_STEP}, and the hide's innate trait in
 * {@link ModDataComponents#LEATHER_DATA}. Leather without data (creative menu, loot from other mods) counts as Standard.
 */
public record LeatherData(Finish finish, int integrity, @Nullable TraitRef trait) {
    public static final int DEFAULT_INTEGRITY = 50;

    public static final Codec<LeatherData> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Finish.CODEC.fieldOf("finish").forGetter(LeatherData::finish),
            Codec.INT.optionalFieldOf("integrity", DEFAULT_INTEGRITY).forGetter(LeatherData::integrity),
            TraitRef.CODEC.optionalFieldOf("trait").forGetter(d -> Optional.ofNullable(d.trait()))
    ).apply(inst, (finish, integrity, trait) -> new LeatherData(finish, integrity, trait.orElse(null))));

    public static final StreamCodec<RegistryFriendlyByteBuf, LeatherData> STREAM_CODEC = StreamCodec.composite(
            Finish.STREAM_CODEC, LeatherData::finish,
            ByteBufCodecs.VAR_INT, LeatherData::integrity,
            ByteBufCodecs.optional(TraitRef.STREAM_CODEC), d -> Optional.ofNullable(d.trait()),
            (finish, integrity, trait) -> new LeatherData(finish, integrity, trait.orElse(null))
    );

    public LeatherData {
        integrity = Mth.clamp(integrity, 0, 100);
    }

    public static Optional<LeatherData> get(ItemStack stack) {
        if (!(stack.getItem() instanceof FinishedLeatherItem leather)) return Optional.empty();
        LeatherData stored = stack.get(ModDataComponents.LEATHER_DATA.get());
        if (stored == null) return Optional.of(new LeatherData(leather.finish(), DEFAULT_INTEGRITY, null));
        return Optional.of(new LeatherData(leather.finish(), stored.integrity(), stored.trait()));
    }

    /** Writes Integrity and trait onto a leather stack of this finish. */
    public ItemStack applyTo(ItemStack stack) {
        stack.set(ModDataComponents.LEATHER_DATA.get(), this);
        return stack;
    }

    /** Leather that can be cut together for one piece: same finish and same trait. Integrity may differ. */
    public boolean compatible(LeatherData other) {
        return finish == other.finish && TraitRef.same(trait, other.trait);
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeEnum(finish);
        buf.writeVarInt(integrity);
        TraitRef.writeNullable(buf, trait);
    }

    public static LeatherData read(FriendlyByteBuf buf) {
        return new LeatherData(buf.readEnum(Finish.class), buf.readVarInt(), TraitRef.readNullable(buf));
    }
}
