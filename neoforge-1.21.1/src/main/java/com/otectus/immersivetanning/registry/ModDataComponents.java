package com.otectus.immersivetanning.registry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.otectus.immersivetanning.ImmersiveTanning;
import com.otectus.immersivetanning.hide.HideData;
import com.otectus.immersivetanning.leather.Finish;
import com.otectus.immersivetanning.leather.LeatherData;
import com.otectus.immersivetanning.leather.LeatherworkData;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.UUID;

/**
 * Strongly typed Data Components stored on hides, finished leather, finished leatherwork and carried workpieces.
 * Replaces all 1.20.1 root NBT tags under {@code immersive_tanning}.
 */
public final class ModDataComponents {
    public static final DeferredRegister.DataComponents DATA_COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, ImmersiveTanning.MOD_ID);

    /** Hide identity carried on raw hides (when traited) and processed hides (scraped / wet tanned). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<HideData>> HIDE_DATA =
            DATA_COMPONENTS.registerComponentType("hide_data", builder -> builder
                    .persistent(HideData.CODEC)
                    .networkSynchronized(HideData.STREAM_CODEC));

    /** Finished leather Integrity and optional innate trait. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<LeatherData>> LEATHER_DATA =
            DATA_COMPONENTS.registerComponentType("leather_data", builder -> builder
                    .persistent(LeatherData.CODEC)
                    .networkSynchronized(LeatherData.STREAM_CODEC));

    /** Finished leatherwork identity (finish, integrity, workmanship, trait, crafter display name). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<LeatherworkData>> LEATHERWORK_DATA =
            DATA_COMPONENTS.registerComponentType("leatherwork_data", builder -> builder
                    .persistent(LeatherworkData.CODEC)
                    .networkSynchronized(LeatherworkData.STREAM_CODEC));

    /** UUID of the player who stitched a finished piece at the bench (distinguishes player-made from villager/loot gear). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<UUID>> CRAFTER_ID =
            DATA_COMPONENTS.registerComponentType("crafter_id", builder -> builder
                    .persistent(UUIDUtil.CODEC)
                    .networkSynchronized(UUIDUtil.STREAM_CODEC));

    /** Recorded effect profile (e.g., {@code "scale_backed"}), kept even if tags later change. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> LEATHERWORK_PROFILE =
            DATA_COMPONENTS.registerComponentType("leatherwork_profile", builder -> builder
                    .persistent(Codec.STRING)
                    .networkSynchronized(ByteBufCodecs.STRING_UTF8));

    /** Fractional durability damage remainder carried between hits by {@code LeatherworkEffects#adjustDamage}. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Double>> DURABILITY_CARRY =
            DATA_COMPONENTS.registerComponentType("durability_carry", builder -> builder
                    .persistent(Codec.DOUBLE)
                    .networkSynchronized(ByteBufCodecs.DOUBLE));

    /** Drying state carried on a wet hide removed from a Tanner's Rack before finishing drying. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<PausedDrying>> PAUSED_DRYING =
            DATA_COMPONENTS.registerComponentType("paused_drying", builder -> builder
                    .persistent(PausedDrying.CODEC)
                    .networkSynchronized(PausedDrying.STREAM_CODEC));

    /** Partial fleshing work carried on a raw hide taken off a Tanner's Rack before completion. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<CustomData>> FLESHING_WORK =
            DATA_COMPONENTS.registerComponentType("fleshing_work", builder -> builder
                    .persistent(CustomData.CODEC)
                    .networkSynchronized(CustomData.STREAM_CODEC));

    /** Unfinished bench workpiece carried off the Leatherworker's Bench mid-job. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<UnfinishedWorkpiece>> UNFINISHED_JOB =
            DATA_COMPONENTS.registerComponentType("unfinished_job", builder -> builder
                    .persistent(UnfinishedWorkpiece.CODEC)
                    .networkSynchronized(UnfinishedWorkpiece.STREAM_CODEC));

    /** Drying progress carried on an unfinished wet hide taken off the rack. */
    public record PausedDrying(Finish finish, long elapsed, int ticks) {
        public static final Codec<PausedDrying> CODEC = RecordCodecBuilder.create(inst -> inst.group(
                Finish.CODEC.fieldOf("finish").forGetter(PausedDrying::finish),
                Codec.LONG.fieldOf("elapsed").forGetter(PausedDrying::elapsed),
                Codec.INT.fieldOf("ticks").forGetter(PausedDrying::ticks)
        ).apply(inst, PausedDrying::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, PausedDrying> STREAM_CODEC = StreamCodec.composite(
                Finish.STREAM_CODEC, PausedDrying::finish,
                ByteBufCodecs.VAR_LONG, PausedDrying::elapsed,
                ByteBufCodecs.VAR_INT, PausedDrying::ticks,
                PausedDrying::new
        );
    }

    /** Serialized bench job plus pre-resolved preview metadata for tooltip/name rendering without registry access. */
    public record UnfinishedWorkpiece(CustomData jobData, ItemStack resultPreview, String stage, String ownerName) {
        public static final Codec<UnfinishedWorkpiece> CODEC = RecordCodecBuilder.create(inst -> inst.group(
                CustomData.CODEC.fieldOf("job").forGetter(UnfinishedWorkpiece::jobData),
                ItemStack.OPTIONAL_CODEC.optionalFieldOf("result", ItemStack.EMPTY).forGetter(UnfinishedWorkpiece::resultPreview),
                Codec.STRING.optionalFieldOf("stage", "").forGetter(UnfinishedWorkpiece::stage),
                Codec.STRING.optionalFieldOf("owner", "").forGetter(UnfinishedWorkpiece::ownerName)
        ).apply(inst, UnfinishedWorkpiece::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, UnfinishedWorkpiece> STREAM_CODEC = StreamCodec.composite(
                CustomData.STREAM_CODEC, UnfinishedWorkpiece::jobData,
                ItemStack.OPTIONAL_STREAM_CODEC, UnfinishedWorkpiece::resultPreview,
                ByteBufCodecs.STRING_UTF8, UnfinishedWorkpiece::stage,
                ByteBufCodecs.STRING_UTF8, UnfinishedWorkpiece::ownerName,
                UnfinishedWorkpiece::new
        );

        public CompoundTag copyJobTag() {
            return jobData.copyTag();
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof UnfinishedWorkpiece other)) return false;
            return jobData.equals(other.jobData)
                    && ItemStack.matches(resultPreview, other.resultPreview)
                    && stage.equals(other.stage)
                    && ownerName.equals(other.ownerName);
        }

        @Override
        public int hashCode() {
            int h = jobData.hashCode();
            h = 31 * h + ItemStack.hashItemAndComponents(resultPreview);
            h = 31 * h + stage.hashCode();
            h = 31 * h + ownerName.hashCode();
            return h;
        }
    }

    private ModDataComponents() {}
}
