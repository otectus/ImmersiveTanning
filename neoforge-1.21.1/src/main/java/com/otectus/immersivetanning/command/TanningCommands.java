package com.otectus.immersivetanning.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.otectus.immersivetanning.ImmersiveTanning;
import com.otectus.immersivetanning.blockentity.TannersRackBlockEntity;
import com.otectus.immersivetanning.blockentity.TannersVatBlockEntity;
import com.otectus.immersivetanning.compat.geneticanimals.GeneticAnimals;
import com.otectus.immersivetanning.compat.geneticanimals.HideMode;
import com.otectus.immersivetanning.config.ServerConfig;
import com.otectus.immersivetanning.effect.LeatherworkEffects;
import com.otectus.immersivetanning.hide.HideSourceLoader;
import com.otectus.immersivetanning.minigame.SeamPatterns;
import com.otectus.immersivetanning.recipe.TanningData;
import com.otectus.immersivetanning.registry.ModRecipeTypes;
import com.otectus.immersivetanning.registry.ModTags;
import com.otectus.immersivetanning.trait.HideTraitLoader;
import com.otectus.immersivetanning.work.WorkPatterns;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * {@code /immersive_tanning report [all|recipes|hides|compat|config]} - recipe, hide, trait, config and optional-mod diagnostics.
 * {@code /immersive_tanning inspect <entity>} / {@code inspect type <entity type>} - how one animal's hides are decided.
 * {@code /immersive_tanning advance <pos> <ticks>} - moves a vat's or rack's clock forward (operators, for testing).
 */
public final class TanningCommands {
    private static final String[] TRACKED_COMPATS = {
            "butchery", "alexsbutchery", "dragnsbutchery", "iceandfirebutchery", "lycanitesbutchery",
            "legendarysurvivaloverhaul", "iceandfire", "alexsmobs", "dragnlivestock", "farmersdelight",
            "jei", "jade", "runecraft_core", "immersive_smithing", "immersive_brewing", "immersive_jewelry",
            "immersive_enchantment", "immersive_wool"
    };

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext context) {
        dispatcher.register(Commands.literal("immersive_tanning")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("report")
                        .executes(ctx -> sendReport(ctx.getSource(), "all"))
                        .then(Commands.literal("all").executes(ctx -> sendReport(ctx.getSource(), "all")))
                        .then(Commands.literal("recipes").executes(ctx -> sendReport(ctx.getSource(), "recipes")))
                        .then(Commands.literal("hides").executes(ctx -> sendReport(ctx.getSource(), "hides")))
                        .then(Commands.literal("compat").executes(ctx -> sendReport(ctx.getSource(), "compat")))
                        .then(Commands.literal("config").executes(ctx -> sendReport(ctx.getSource(), "config"))))
                .then(Commands.literal("inspect")
                        .then(Commands.literal("type")
                                .then(Commands.argument("type", ResourceArgument.resource(context, Registries.ENTITY_TYPE)).executes(ctx -> {
                                    EntityType<?> type = ResourceArgument.getSummonableEntityType(ctx, "type").value();
                                    inspect(ctx.getSource(), type, null).forEach(line -> ctx.getSource().sendSuccess(() -> Component.literal(line), false));
                                    return 1;
                                })))
                        .then(Commands.argument("entity", EntityArgument.entity()).executes(ctx -> {
                            Entity entity = EntityArgument.getEntity(ctx, "entity");
                            inspect(ctx.getSource(), entity.getType(), entity).forEach(line -> ctx.getSource().sendSuccess(() -> Component.literal(line), false));
                            return 1;
                        })))
                .then(Commands.literal("advance")
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .then(Commands.argument("ticks", IntegerArgumentType.integer(1, 1_000_000)).executes(ctx -> {
                                    BlockPos pos = BlockPosArgument.getLoadedBlockPos(ctx, "pos");
                                    int ticks = IntegerArgumentType.getInteger(ctx, "ticks");
                                    BlockEntity be = ctx.getSource().getLevel().getBlockEntity(pos);
                                    if (be instanceof TannersVatBlockEntity vat) vat.advance(ticks);
                                    else if (be instanceof TannersRackBlockEntity rack) rack.advance(ticks);
                                    else {
                                        ctx.getSource().sendFailure(Component.translatable("message.immersive_tanning.not_a_tannery_station"));
                                        return 0;
                                    }
                                    ctx.getSource().sendSuccess(() -> Component.translatable("message.immersive_tanning.advanced", ticks), true);
                                    return 1;
                                })))));
    }

    private static int sendReport(CommandSourceStack source, String section) {
        TanningData data = TanningData.current();
        List<String> lines = reportLines(source, section);
        for (String line : lines) source.sendSuccess(() -> Component.literal(line), false);
        return data.recipes().size();
    }

    public static List<String> reportLines(CommandSourceStack source, String section) {
        List<String> out = new ArrayList<>();
        TanningData data = TanningData.current();
        String modVersion = ModList.get().getModContainerById(ImmersiveTanning.MOD_ID)
                .map(c -> c.getModInfo().getVersion().toString()).orElse("unknown");
        out.add("Immersive Tanning " + modVersion + " (NeoForge 1.21.1) — report [" + section + "]");

        if ("all".equals(section) || "recipes".equals(section)) {
            out.add(data.summary());
            out.add("Routing: " + data.rewrittenBinding().size() + " Binding results, "
                    + data.suppressedRecipes().size() + " suppressed, "
                    + data.keptRecipes().size() + " kept, "
                    + data.unsupportedBinding().size() + " unsupported, "
                    + data.disabledBenchRecipes().size() + " disabled bench");
            int limit = "recipes".equals(section) ? 25 : 8;
            appendMap(out, "Suppressed", data.suppressedReasons(), limit);
            appendMap(out, "Kept", data.keptRecipes(), limit);
            appendMap(out, "Unsupported Binding result", data.unsupportedBinding(), limit);
            appendMap(out, "Disabled bench", data.disabledBenchRecipes(), limit);
            if ("recipes".equals(section)) {
                appendMap(out, "Rewritten Binding result", data.rewrittenBinding(), 15);
            }
            appendList(out, "Note", data.notes(), "recipes".equals(section) ? 30 : 12);
        }

        if ("all".equals(section) || "hides".equals(section)) {
            int mounting = source.getServer().getRecipeManager().getAllRecipesFor(ModRecipeTypes.HIDE_MOUNTING.get()).size();
            out.add(HideSourceLoader.all().size() + " hide sources covering "
                    + HideSourceLoader.coveredEntityTypes() + " entity types, " + HideTraitLoader.all().size() + " hide traits, "
                    + mounting + " hide mounting recipes");
            List<String> unknown = HideSourceLoader.unknownEntities();
            if (!unknown.isEmpty()) {
                int cap = "hides".equals(section) ? 24 : 12;
                out.add(" - " + unknown.size() + " hide source entities not installed: "
                        + String.join(", ", unknown.subList(0, Math.min(cap, unknown.size())))
                        + (unknown.size() > cap ? " (... and " + (unknown.size() - cap) + " more)" : ""));
            }
            for (String invalid : HideSourceLoader.invalid()) out.add(" - Skipped invalid hide source " + invalid);
            for (String missingTrait : HideSourceLoader.unknownTraits()) out.add(" - Hide source references unknown trait " + missingTrait);
            out.add(WorkPatterns.ids().size() + " work patterns, " + SeamPatterns.ids().size() + " seam patterns");
            WorkPatterns.failures().forEach((id, why) -> out.add(" - Skipped work pattern " + id + ": " + why));
            SeamPatterns.failures().forEach((id, why) -> out.add(" - Skipped seam pattern " + id + ": " + why));
        }

        if ("all".equals(section) || "compat".equals(section)) {
            out.add(GeneticAnimals.summary());
            boolean lsoLoaded = ModList.get().isLoaded(LeatherworkEffects.LSO_MOD_ID);
            if (lsoLoaded) {
                String lsoVer = modVersion(LeatherworkEffects.LSO_MOD_ID);
                boolean attrs = BuiltInRegistries.ATTRIBUTE.containsKey(LeatherworkEffects.LSO_COLD_RESISTANCE_ID)
                        && BuiltInRegistries.ATTRIBUTE.containsKey(LeatherworkEffects.LSO_HEAT_RESISTANCE_ID);
                out.add("Legendary Survival Overhaul " + lsoVer + ": "
                        + (!ServerConfig.get(ServerConfig.LSO_ENABLED) ? "disabled in config"
                        : attrs ? "active (Insulating +" + ServerConfig.get(ServerConfig.LSO_COLD_RESISTANCE_PER_PIECE)
                        + " cold_resistance, Heatproof +" + ServerConfig.get(ServerConfig.LSO_HEAT_RESISTANCE_PER_PIECE) + " heat_resistance)"
                        : "unavailable (expected cold_resistance/heat_resistance attributes not registered)"));
            } else {
                out.add("Legendary Survival Overhaul: not installed");
            }
            List<String> loaded = new ArrayList<>();
            for (String id : TRACKED_COMPATS) {
                if (ModList.get().isLoaded(id)) loaded.add(id + "@" + modVersion(id));
            }
            out.add("Optional integrations loaded: " + (loaded.isEmpty() ? "none (standalone)" : String.join(", ", loaded)));
        }

        if ("all".equals(section) || "config".equals(section)) {
            out.add("Config: replaceDrops=" + ServerConfig.get(ServerConfig.REPLACE_LEATHER_DROPS)
                    + ", lootingHides=" + ServerConfig.get(ServerConfig.LOOTING_ADDS_HIDES)
                    + ", replaceLoot=" + ServerConfig.get(ServerConfig.REPLACE_LEATHER_LOOT)
                    + ", replaceTrades=" + ServerConfig.get(ServerConfig.REPLACE_LEATHER_IN_TRADES)
                    + ", replaceEquip=" + ServerConfig.get(ServerConfig.REPLACE_LEATHER_EQUIPMENT_RECIPES)
                    + ", autoDetect=" + ServerConfig.get(ServerConfig.AUTO_DETECT_LEATHER_EQUIPMENT));
            out.add("Tannery: tanTicks=" + ServerConfig.get(ServerConfig.TANNING_TICKS)
                    + ", dryTicks=" + ServerConfig.get(ServerConfig.DRYING_TICKS)
                    + ", vatCap=" + ServerConfig.get(ServerConfig.VAT_CAPACITY)
                    + ", vatMaxTannin=" + TannersVatBlockEntity.effectiveMaxTannin()
                    + ", challengeTiming=" + ServerConfig.get(ServerConfig.CHALLENGE_TIMING)
                    + ", assisted=" + ServerConfig.get(ServerConfig.ALLOW_ASSISTED_PROFILE)
                    + ", automation=" + ServerConfig.get(ServerConfig.ENABLE_AUTOMATION));
        }

        return out;
    }

    private static void appendMap(List<String> out, String label, Map<ResourceLocation, String> map, int limit) {
        if (map.isEmpty()) return;
        int shown = 0;
        for (Map.Entry<ResourceLocation, String> e : map.entrySet()) {
            if (shown >= limit) {
                out.add(" - " + label + ": ... and " + (map.size() - shown) + " more");
                break;
            }
            out.add(" - " + label + " " + e.getKey() + ": " + e.getValue());
            shown++;
        }
    }

    private static void appendList(List<String> out, String label, List<String> list, int limit) {
        if (list.isEmpty()) return;
        int shown = 0;
        for (String item : list) {
            if (shown >= limit) {
                out.add(" - " + label + ": ... and " + (list.size() - shown) + " more");
                break;
            }
            out.add(" - " + item);
            shown++;
        }
    }

    private static String modVersion(String modId) {
        return ModList.get().getModContainerById(modId).map(c -> c.getModInfo().getVersion().toString()).orElse("?");
    }

    /**
     * How an entity's hides are decided: the winning source and what it says, the sources it shadows, which stage
     * drops the hide, the carcass route, and for Genetic Animals the mode and hooks. Says what would happen, never rolls
     * a drop.
     */
    static List<String> inspect(CommandSourceStack source, EntityType<?> type, @Nullable Entity entity) {
        List<String> out = new ArrayList<>();
        String age = entity instanceof LivingEntity living ? (living.isBaby() ? " (juvenile)" : " (adult)") : "";
        out.add(EntityType.getKey(type) + age);
        List<HideSourceLoader.HideSource> matching = HideSourceLoader.matching(type);
        HideSourceLoader.Decision decision = HideSourceLoader.resolve(type);
        HideSourceLoader.HideSource winner = decision.source();
        switch (decision.kind()) {
            case NO_SOURCE -> out.add("Hide source: none matches, so it drops no hide");
            case SUPPRESSED -> out.add("Hide source: " + describe(winner, type) + " stops its hides (" + (winner.size() == null ? "size none" : "count 0") + ")");
            case HIDE -> out.add("Hide source: " + describe(winner, type) + ": " + winner.size().getSerializedName() + " x" + winner.count()
                    + (winner.trait() != null ? ", trait " + winner.trait() : ""));
        }
        for (HideSourceLoader.HideSource shadowed : matching) {
            if (shadowed != winner) out.add(" - also matches, not used: " + describe(shadowed, type));
        }
        boolean carcassAnimal = type.is(ModTags.CARCASS_ANIMALS);
        boolean butchery = ModList.get().isLoaded("butchery");
        if (!GeneticAnimals.owns(type)) {
            out.add("Stage: its loot table (hide_drops loot modifier), or its death drops when it has no loot table (carried cargo preserved)");
            out.add("Carcass: " + (carcassAnimal ? "an observed carcass, or a verified carcass tool/enchantment on an adult, drops no hide"
                    : "not in #immersive_tanning:carcass_animals, never a carcass kill"));
            return out;
        }
        out.add(GeneticAnimals.summary());
        if (!GeneticAnimals.enabled()) {
            out.add("Stage: none; with the integration off Immersive Tanning adds no hide (leather still becomes Binding Leather"
                    + (ServerConfig.get(ServerConfig.REPLACE_LEATHER_LOOT) ? ")" : " only with replaceLeatherLoot on)"));
            return out;
        }
        out.add("Stage: its death drops, after Genetic Animals' own death loot (the loot modifier skips it); carried items are never used");
        if (decision.dropsHide()) {
            if (GeneticAnimals.mode() == HideMode.NATIVE) {
                out.add("NATIVE: the leather and rabbit hide it actually drops become hides, at most " + winner.size().getSerializedName()
                        + " each (one leather is one leather's worth); genes, coat, age and fire decide that drop, so it is not predicted here."
                        + " No skin, no hide; Looting is only what Genetic Animals itself gives");
            } else {
                out.add("TANNING: an adult drops " + winner.count() + " " + winner.size().getSerializedName() + " hide(s) whatever it drops itself"
                        + (ServerConfig.get(ServerConfig.LOOTING_ADDS_HIDES) ? ", Looting adds up to one per level" : "") + "; juveniles none");
            }
            out.add("Its own leather and rabbit hide " + (ServerConfig.get(ServerConfig.REPLACE_LEATHER_DROPS)
                    ? "are replaced by the hides" : "stay next to the hides (replaceLeatherDrops off)"));
        }
        out.add("Carcass: " + (butchery && carcassAnimal
                ? "only when Butchery actually turns the kill into a carcass (its carcass item appears at the death); then no hide"
                : "no carcass route (" + (butchery ? "not in #immersive_tanning:carcass_animals" : "Butchery is not installed") + "); a cleaver changes nothing"));
        return out;
    }

    private static String describe(HideSourceLoader.HideSource source, EntityType<?> type) {
        return source.id() + " (priority " + source.priority() + ", by " + String.join(", ", source.matchedBy(type)) + ")";
    }

    private TanningCommands() {}
}
