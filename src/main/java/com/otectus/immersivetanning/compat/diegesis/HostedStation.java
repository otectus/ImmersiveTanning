package com.otectus.immersivetanning.compat.diegesis;

import com.otectus.immersivetanning.ImmersiveTanning;
import com.otectus.immersivetanning.registry.ModBlocks;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/** The stations whose view Diegesis may present, each a Diegesis station named like its block. Names no Diegesis type. */
public enum HostedStation {
    RACK("tanners_rack", ModBlocks.TANNERS_RACK),
    VAT("tanners_vat", ModBlocks.TANNERS_VAT),
    BENCH("leatherworkers_bench", ModBlocks.LEATHERWORKERS_BENCH);

    private final ResourceLocation id;
    private final Supplier<? extends Block> block;

    HostedStation(String path, Supplier<? extends Block> block) {
        this.id = ImmersiveTanning.id(path);
        this.block = block;
    }

    public ResourceLocation id() {
        return id;
    }

    public Supplier<? extends Block> block() {
        return block;
    }

    @Nullable
    public static HostedStation of(BlockState state) {
        for (HostedStation station : values()) if (state.is(station.block.get())) return station;
        return null;
    }

    @Nullable
    public static HostedStation of(ResourceLocation id) {
        for (HostedStation station : values()) if (station.id.equals(id)) return station;
        return null;
    }
}
