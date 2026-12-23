package com.otectus.immersivetanning.registry;

import com.otectus.immersivetanning.ImmersiveTanning;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, ImmersiveTanning.MOD_ID);

    public static final DeferredHolder<SoundEvent, SoundEvent> RACK_MOUNT = register("block.tanners_rack.mount");
    public static final DeferredHolder<SoundEvent, SoundEvent> RACK_SCRAPE = register("block.tanners_rack.scrape");
    public static final DeferredHolder<SoundEvent, SoundEvent> RACK_DRIED = register("block.tanners_rack.dried");
    public static final DeferredHolder<SoundEvent, SoundEvent> VAT_FILL = register("block.tanners_vat.fill");
    public static final DeferredHolder<SoundEvent, SoundEvent> VAT_BARK = register("block.tanners_vat.bark");
    public static final DeferredHolder<SoundEvent, SoundEvent> VAT_HIDE = register("block.tanners_vat.hide");
    public static final DeferredHolder<SoundEvent, SoundEvent> VAT_BUBBLE = register("block.tanners_vat.bubble");
    public static final DeferredHolder<SoundEvent, SoundEvent> BENCH_CUT = register("block.leatherworkers_bench.cut");
    public static final DeferredHolder<SoundEvent, SoundEvent> BENCH_STITCH = register("block.leatherworkers_bench.stitch");
    public static final DeferredHolder<SoundEvent, SoundEvent> BENCH_FINISH = register("block.leatherworkers_bench.finish");
    public static final DeferredHolder<SoundEvent, SoundEvent> KNIFE_STRIP = register("item.tanners_knife.strip");
    public static final DeferredHolder<SoundEvent, SoundEvent> AWL_REPAIR = register("item.awl.repair");
    public static final DeferredHolder<SoundEvent, SoundEvent> ACTION_FAIL = register("ui.tanning.fail");
    public static final DeferredHolder<SoundEvent, SoundEvent> TIMING_CUE = register("ui.tanning.timing_cue");

    // 1.3: hands-on work. Every one has its own synthesized sound and subtitle (see art/tanning_sounds.py).
    public static final DeferredHolder<SoundEvent, SoundEvent> RACK_SCRAPE_ROUGH = register("block.tanners_rack.scrape_rough");
    public static final DeferredHolder<SoundEvent, SoundEvent> RACK_LACE = register("block.tanners_rack.lace");
    public static final DeferredHolder<SoundEvent, SoundEvent> RACK_SEAT = register("block.tanners_rack.seat");
    public static final DeferredHolder<SoundEvent, SoundEvent> RACK_BURNISH = register("block.tanners_rack.burnish");
    public static final DeferredHolder<SoundEvent, SoundEvent> RACK_SMOOTH = register("block.tanners_rack.smooth");
    public static final DeferredHolder<SoundEvent, SoundEvent> WET_LEATHER = register("block.tanners_rack.wet_leather");
    public static final DeferredHolder<SoundEvent, SoundEvent> VAT_POUR = register("block.tanners_vat.pour");
    public static final DeferredHolder<SoundEvent, SoundEvent> VAT_SWEEP = register("block.tanners_vat.sweep");
    public static final DeferredHolder<SoundEvent, SoundEvent> VAT_LIFT = register("block.tanners_vat.lift");
    public static final DeferredHolder<SoundEvent, SoundEvent> BENCH_PANEL = register("block.leatherworkers_bench.panel");
    public static final DeferredHolder<SoundEvent, SoundEvent> BENCH_NEEDLE = register("block.leatherworkers_bench.needle");
    public static final DeferredHolder<SoundEvent, SoundEvent> BENCH_TIGHTEN = register("block.leatherworkers_bench.tighten");
    public static final DeferredHolder<SoundEvent, SoundEvent> BENCH_TIE = register("block.leatherworkers_bench.tie");
    public static final DeferredHolder<SoundEvent, SoundEvent> BENCH_PAGE = register("block.leatherworkers_bench.page");
    public static final DeferredHolder<SoundEvent, SoundEvent> BENCH_LOOSEN = register("block.leatherworkers_bench.loosen");

    private static DeferredHolder<SoundEvent, SoundEvent> register(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(ImmersiveTanning.id(name)));
    }

    private ModSounds() {}
}
