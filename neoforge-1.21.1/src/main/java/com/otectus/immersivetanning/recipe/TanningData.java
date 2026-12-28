package com.otectus.immersivetanning.recipe;

import com.otectus.immersivetanning.ImmersiveTanning;
import com.otectus.immersivetanning.compat.geneticanimals.GeneticAnimals;
import com.otectus.immersivetanning.config.ServerConfig;
import com.otectus.immersivetanning.leather.BindingLeather;
import com.otectus.immersivetanning.minigame.SeamPatterns;
import com.otectus.immersivetanning.registry.ModTags;
import com.otectus.immersivetanning.work.WorkPatterns;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.BlastingRecipe;
import net.minecraft.world.item.crafting.CampfireCookingRecipe;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.item.crafting.SmokingRecipe;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Immutable server-side snapshot of the active leatherworking recipes and the crafting recipes they replaced. Rebuilt
 * after every datapack reload once tags are bound (never during gameplay); gameplay code only reads {@link #current()}.
 *
 * <p>Automatic detection is conservative: a vanilla {@link ShapedRecipe} or {@link ShapelessRecipe} is routed through
 * the bench only when its unstackable result is leather armor or in {@code #immersive_tanning:leatherwork_equipment},
 * at least one ingredient is wholly leather, every non-leather ingredient resolves to real items, and no ingredient is
 * itself existing equipment. Custom dynamic serializers and equipment upgrades stay on the crafting table.</p>
 *
 * <p>Explicit replacement is narrower still: a bench recipe that names crafting recipes in {@code replaces} disables
 * each one only while replacement is enabled, the bench recipe is active and can be made (every auxiliary matches an
 * item), the named recipe is a loaded crafting recipe making the same item variant, and neither blacklist protects it.
 * Every decision is recorded in {@code /immersive_tanning report}.</p>
 */
public final class TanningData {
    private static final TanningData EMPTY = new TanningData(
            List.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), List.of(), 0);
    private static volatile TanningData current = EMPTY;
    private static volatile boolean dirty = true;
    /** Counts datapack loads (see {@link #reloadMarker()}); the loaded recipes are kept once per load. */
    private static volatile int reloadGeneration;
    private static int pristineGeneration = -1;
    @Nullable
    private static List<RecipeHolder<?>> pristine;

    private final Map<ResourceLocation, LeatherworkingRecipe> byId;
    private final Map<Item, List<LeatherworkingRecipe>> byResult;
    private final Map<ResourceLocation, Item> suppressed;
    private final Map<ResourceLocation, String> suppressedReasons;
    private final Map<ResourceLocation, String> keptRecipes;
    private final Map<ResourceLocation, String> rewrittenBinding;
    private final Map<ResourceLocation, String> unsupportedBinding;
    private final Map<ResourceLocation, String> disabledBench;
    private final List<String> notes;
    private final int bindingResults;

    private TanningData(
            List<LeatherworkingRecipe> recipes,
            Map<ResourceLocation, Item> suppressed,
            Map<ResourceLocation, String> suppressedReasons,
            Map<ResourceLocation, String> keptRecipes,
            Map<ResourceLocation, String> rewrittenBinding,
            Map<ResourceLocation, String> unsupportedBinding,
            Map<ResourceLocation, String> disabledBench,
            List<String> notes,
            int bindingResults
    ) {
        Map<ResourceLocation, LeatherworkingRecipe> ids = new LinkedHashMap<>();
        Map<Item, List<LeatherworkingRecipe>> results = new HashMap<>();
        for (LeatherworkingRecipe r : recipes) {
            ids.put(r.getId(), r);
            results.computeIfAbsent(r.resultItem(), k -> new ArrayList<>()).add(r);
        }
        results.replaceAll((k, v) -> List.copyOf(v));
        this.byId = Map.copyOf(ids);
        this.byResult = Map.copyOf(results);
        this.suppressed = Map.copyOf(suppressed);
        this.suppressedReasons = Map.copyOf(suppressedReasons);
        this.keptRecipes = Map.copyOf(keptRecipes);
        this.rewrittenBinding = Map.copyOf(rewrittenBinding);
        this.unsupportedBinding = Map.copyOf(unsupportedBinding);
        this.disabledBench = Map.copyOf(disabledBench);
        this.notes = List.copyOf(notes);
        this.bindingResults = bindingResults;
    }

    public static TanningData current() {
        return current;
    }

    public static boolean isDirty() {
        return dirty;
    }

    @Nullable
    public LeatherworkingRecipe recipe(ResourceLocation id) { return byId.get(id); }
    public Collection<LeatherworkingRecipe> recipes() { return byId.values(); }
    public List<LeatherworkingRecipe> recipesProducing(Item item) { return byResult.getOrDefault(item, List.of()); }
    /** Disabled crafting recipe ids and the item each one produced. */
    public Map<ResourceLocation, Item> suppressedRecipes() { return suppressed; }
    public Map<ResourceLocation, String> suppressedReasons() { return suppressedReasons; }
    public Map<ResourceLocation, String> keptRecipes() { return keptRecipes; }
    public Map<ResourceLocation, String> rewrittenBinding() { return rewrittenBinding; }
    public Map<ResourceLocation, String> unsupportedBinding() { return unsupportedBinding; }
    public Map<ResourceLocation, String> disabledBenchRecipes() { return disabledBench; }
    @Nullable
    public String disabledBenchReason(@Nullable ResourceLocation id) { return id == null ? null : disabledBench.get(id); }
    public List<String> notes() { return notes; }
    /** Recipes that made vanilla leather and now make Binding Leather. */
    public int bindingResults() { return bindingResults; }

    public String summary() {
        long auto = byId.values().stream().filter(LeatherworkingRecipe::isAuto).count();
        return (byId.size() - auto) + " explicit and " + auto + " automatic leatherworking recipes, "
                + suppressed.size() + " crafting recipes routed through the bench, "
                + bindingResults + " leather recipes making Binding Leather";
    }

    /**
     * A reload listener that only counts datapack loads, so the next rebuild takes its recipes fresh from the reloaded
     * recipe manager rather than from the copy kept since the last load.
     */
    public static PreparableReloadListener reloadMarker() {
        return (ResourceManagerReloadListener) resources -> {
            reloadGeneration++;
            dirty = true;
        };
    }

    /** Rebuilds from the recipes the datapacks loaded and the current tags and config, then rewrites the recipe manager. */
    public static synchronized void rebuild(MinecraftServer server) {
        long start = System.nanoTime();
        RecipeManager manager = server.getRecipeManager();
        RegistryAccess access = server.registryAccess();
        List<String> notes = new ArrayList<>();
        Map<ResourceLocation, String> rewrittenBinding = new LinkedHashMap<>();
        Map<ResourceLocation, String> unsupportedBinding = new LinkedHashMap<>();
        Map<ResourceLocation, String> suppressedReasons = new LinkedHashMap<>();
        Map<ResourceLocation, String> keptRecipes = new LinkedHashMap<>();
        Map<ResourceLocation, String> disabledBench = new LinkedHashMap<>();
        Set<String> recipeBlacklist = new HashSet<>(ServerConfig.list(ServerConfig.RECIPE_BLACKLIST));
        Set<String> modBlacklist = new HashSet<>(ServerConfig.list(ServerConfig.MOD_BLACKLIST));
        boolean replaceEnabled = ServerConfig.get(ServerConfig.REPLACE_LEATHER_EQUIPMENT_RECIPES);
        if (pristine == null || pristineGeneration != reloadGeneration) {
            pristine = List.copyOf(manager.getRecipes());
            pristineGeneration = reloadGeneration;
        }

        // 0. Recipes that make vanilla leather make Binding Leather instead (ingredients are swapped by IngredientMixin).
        List<RecipeHolder<?>> all = new ArrayList<>(pristine);
        int bindingResults = 0;
        for (int i = 0; i < all.size(); i++) {
            RecipeHolder<?> holder = all.get(i);
            Recipe<?> r = holder.value();
            ItemStack result;
            try {
                result = r.getResultItem(access);
            } catch (RuntimeException e) {
                continue;
            }
            if (result == null || !result.is(Items.LEATHER)) continue;
            Recipe<?> rebuilt = withBindingResult(r, BindingLeather.replace(result));
            if (rebuilt != null) {
                all.set(i, new RecipeHolder<>(holder.id(), rebuilt));
                bindingResults++;
                rewrittenBinding.put(holder.id(), r.getClass().getSimpleName());
            } else {
                unsupportedBinding.put(holder.id(), r.getClass().getSimpleName());
                notes.add("Recipe " + holder.id() + " (" + r.getClass().getSimpleName() + ") makes vanilla leather and could not be converted");
            }
        }

        // 1. Explicit recipes; stale automatic recipes and unmakeable empty-tag bench recipes are dropped.
        Set<ResourceLocation> removed = new HashSet<>();
        List<LeatherworkingRecipe> active = new ArrayList<>();
        Set<Item> explicitResults = new HashSet<>();
        Set<ResourceLocation> usedIds = new HashSet<>();
        for (RecipeHolder<?> holder : all) {
            if (!(holder.value() instanceof LeatherworkingRecipe lr)) continue;
            lr.setId(holder.id());
            if (lr.isAuto()) {
                removed.add(holder.id());
                continue;
            }
            String unmakeableReason = unmakeable(lr);
            if (lr.result().is(ModTags.NON_LEATHERWORK_EQUIPMENT) || modBlacklist.contains(namespace(lr.resultItem()))) {
                removed.add(holder.id());
                disabledBench.put(holder.id(), "result is excluded from leatherworking");
                notes.add("Disabled " + holder.id() + ": result is excluded from leatherworking");
            } else if (GeneticAnimals.owns(lr.resultItem()) && !GeneticAnimals.tackAtBench()) {
                removed.add(holder.id());
                disabledBench.put(holder.id(), "Genetic Animals tack keeps its own recipes (compat.geneticAnimals)");
                notes.add("Disabled " + holder.id() + ": Genetic Animals tack keeps its own recipes (compat.geneticAnimals)");
            } else if (unmakeableReason != null) {
                removed.add(holder.id());
                disabledBench.put(holder.id(), unmakeableReason);
                if (!lr.replaces().isEmpty()) {
                    if (replaceEnabled) {
                        notes.add("Kept the crafting recipes " + holder.id() + " replaces: " + unmakeableReason);
                    }
                    for (ResourceLocation rep : lr.replaces()) {
                        keptRecipes.put(rep, "named by unmakeable " + holder.id() + ": " + unmakeableReason);
                    }
                } else {
                    notes.add("Disabled " + holder.id() + ": " + unmakeableReason);
                }
            } else {
                active.add(lr);
                explicitResults.add(lr.resultItem());
                usedIds.add(holder.id());
            }
        }

        // 2. Automatic recipes from crafting recipes of leather equipment.
        Map<ResourceLocation, Recipe<?>> loaded = new HashMap<>();
        List<RecipeHolder<CraftingRecipe>> crafting = new ArrayList<>();
        for (RecipeHolder<?> holder : all) {
            loaded.put(holder.id(), holder.value());
            if (holder.value() instanceof CraftingRecipe c && holder.value().getType() == RecipeType.CRAFTING) {
                crafting.add(new RecipeHolder<>(holder.id(), c));
            }
        }
        crafting.sort(Comparator.comparing(h -> h.id().toString()));
        Map<ResourceLocation, Integer> leatherSlotsByRecipe = new HashMap<>();
        Map<ResourceLocation, ResourceLocation> autoCounterpartBySource = new HashMap<>();
        Map<String, ResourceLocation> autoIdBySignature = new HashMap<>();
        List<LeatherworkingRecipe> auto = new ArrayList<>();
        for (RecipeHolder<CraftingRecipe> holder : crafting) {
            CraftingRecipe recipe = holder.value();
            try {
                if (recipe.isSpecial()) continue;
                ItemStack result = recipe.getResultItem(access);
                if (result.isEmpty()) continue;
                int leatherSlots = countLeather(recipe.getIngredients());
                if (leatherSlots > 0) leatherSlotsByRecipe.put(holder.id(), leatherSlots);
                if (leatherSlots == 0) continue;
                if (!ServerConfig.get(ServerConfig.AUTO_DETECT_LEATHER_EQUIPMENT)) {
                    if (isCandidate(result) && !explicitResults.contains(result.getItem())) {
                        keptRecipes.putIfAbsent(holder.id(), "autoDetectLeatherEquipment is false");
                    }
                    continue;
                }
                if (explicitResults.contains(result.getItem())) continue;
                if (recipeBlacklist.contains(holder.id().toString())) {
                    if (isCandidate(result)) keptRecipes.put(holder.id(), "in recipeBlacklist");
                    continue;
                }
                if (modBlacklist.contains(namespace(result.getItem()))) {
                    if (isCandidate(result)) keptRecipes.put(holder.id(), "mod is in modBlacklist");
                    continue;
                }
                if (GeneticAnimals.owns(result.getItem()) && !GeneticAnimals.tackAtBench()) {
                    keptRecipes.put(holder.id(), "Genetic Animals tackAtBench is false");
                    continue;
                }
                LeatherworkingRecipe detected = detect(holder.id(), recipe, result, notes, usedIds, keptRecipes);
                if (detected == null) continue;
                String sig = variantSignature(detected);
                ResourceLocation existingAuto = autoIdBySignature.get(sig);
                if (existingAuto != null) {
                    autoCounterpartBySource.put(holder.id(), existingAuto);
                    continue;
                }
                autoIdBySignature.put(sig, detected.getId());
                autoCounterpartBySource.put(holder.id(), detected.getId());
                usedIds.add(detected.getId());
                auto.add(detected);
            } catch (RuntimeException e) {
                ImmersiveTanning.LOGGER.debug("Could not analyse recipe {}: {}", holder.id(), e.toString());
            }
        }
        active.addAll(auto);

        // 3. Seams and work patterns travel with each recipe to the client.
        for (LeatherworkingRecipe r : active) {
            ResourceLocation seam = r.explicitSeam() != null ? r.explicitSeam() : EquipmentSeams.classify(r.result());
            r.resolveSeam(seam);
            WorkPatterns.Resolution resolution = WorkPatterns.resolve(r.workPattern(), seam);
            if (resolution.note() != null) {
                ImmersiveTanning.LOGGER.warn("Immersive Tanning: bench recipe {}: {}; it is worked with {} instead", r.getId(),
                        resolution.note(), resolution.pattern().id());
            }
            if (resolution.source() == WorkPatterns.Source.GENERIC && !SeamPatterns.has(seam)) {
                notes.add("No work pattern or seam " + seam + " for " + r.getId() + "; the generic wrap is used");
            }
            r.resolvePattern(resolution.pattern());
        }

        // 4. Disable crafting recipes for which a valid, reachable, materially equivalent bench path exists.
        Map<ResourceLocation, Item> suppressed = new LinkedHashMap<>();
        if (replaceEnabled) {
            Map<Item, List<LeatherworkingRecipe>> explicitByResult = new HashMap<>();
            for (LeatherworkingRecipe r : active) {
                if (!r.isAuto()) {
                    explicitByResult.computeIfAbsent(r.resultItem(), k -> new ArrayList<>()).add(r);
                }
            }
            for (RecipeHolder<CraftingRecipe> holder : crafting) {
                if (!leatherSlotsByRecipe.containsKey(holder.id())) continue;
                ItemStack result;
                try {
                    result = holder.value().getResultItem(access);
                } catch (RuntimeException e) {
                    continue;
                }
                if (result.isEmpty()) continue;
                if (recipeBlacklist.contains(holder.id().toString())) {
                    if (isCandidate(result)) keptRecipes.putIfAbsent(holder.id(), "in recipeBlacklist");
                    continue;
                }
                if (modBlacklist.contains(namespace(result.getItem()))) {
                    if (isCandidate(result)) keptRecipes.putIfAbsent(holder.id(), "mod is in modBlacklist");
                    continue;
                }
                ResourceLocation autoId = autoCounterpartBySource.get(holder.id());
                if (autoId != null) {
                    suppressed.put(holder.id(), result.getItem());
                    suppressedReasons.put(holder.id(), "routed to bench as " + autoId);
                    continue;
                }
                List<LeatherworkingRecipe> explicitCandidates = explicitByResult.get(result.getItem());
                if (explicitCandidates == null || explicitCandidates.isEmpty()) continue;
                if (!isStandardReplaceableCrafting(holder.value(), result)) {
                    keptRecipes.putIfAbsent(holder.id(), "non-standard or equipment-upgrading crafting recipe");
                    continue;
                }
                LeatherworkingRecipe matchingExplicit = null;
                for (LeatherworkingRecipe cand : explicitCandidates) {
                    if (sameResultVariant(cand.result(), result)) {
                        matchingExplicit = cand;
                        break;
                    }
                }
                if (matchingExplicit != null) {
                    suppressed.put(holder.id(), result.getItem());
                    suppressedReasons.put(holder.id(), "replaced by explicit bench recipe " + matchingExplicit.getId());
                } else {
                    keptRecipes.putIfAbsent(holder.id(), "result variant differs from active bench recipes");
                }
            }
            // 4b. Crafting recipes an active bench recipe names in "replaces".
            for (LeatherworkingRecipe r : active) {
                if (r.replaces().isEmpty()) continue;
                for (ResourceLocation id : r.replaces()) {
                    String refusal = replacementRefusal(r, id, loaded.get(id), recipeBlacklist, modBlacklist, access);
                    if (refusal != null) {
                        notes.add("Kept " + id + " (named by " + r.getId() + "): " + refusal);
                        keptRecipes.put(id, "named by " + r.getId() + ": " + refusal);
                    } else {
                        suppressed.put(id, r.resultItem());
                        suppressedReasons.put(id, "explicitly replaced by " + r.getId());
                    }
                }
            }
        } else {
            for (RecipeHolder<CraftingRecipe> holder : crafting) {
                if (leatherSlotsByRecipe.containsKey(holder.id())) {
                    try {
                        ItemStack res = holder.value().getResultItem(access);
                        if (!res.isEmpty() && isCandidate(res)) {
                            keptRecipes.putIfAbsent(holder.id(), "replaceLeatherEquipmentRecipes is false");
                        }
                    } catch (RuntimeException ignored) {}
                }
            }
        }

        // 5. Rewrite the recipe manager atomically: remove disabled and stale entries, add the automatic recipes.
        List<RecipeHolder<?>> next = new ArrayList<>(all.size() + auto.size());
        for (RecipeHolder<?> holder : all) {
            if (!removed.contains(holder.id()) && !suppressed.containsKey(holder.id())) next.add(holder);
        }
        for (LeatherworkingRecipe r : auto) next.add(new RecipeHolder<>(r.getId(), r));
        manager.replaceRecipes(next);

        TanningData data = new TanningData(
                active, suppressed, suppressedReasons, keptRecipes, rewrittenBinding, unsupportedBinding, disabledBench, notes, bindingResults);
        current = data;
        dirty = false;
        notes.forEach(n -> ImmersiveTanning.LOGGER.debug("Immersive Tanning: {}", n));
        ImmersiveTanning.LOGGER.info("Immersive Tanning: {} ({} ms)", data.summary(), (System.nanoTime() - start) / 1_000_000);
    }

    /** Why the bench recipe can never be made (an auxiliary that matches no item), or null when it can. */
    @Nullable
    static String unmakeable(LeatherworkingRecipe recipe) {
        for (int i = 0; i < recipe.auxiliary().size(); i++) {
            boolean any = false;
            // Empty tags may produce no items or a barrier placeholder, which no recipe means to ask for.
            for (ItemStack s : recipe.auxiliary().get(i).ingredient().getItems()) any |= !s.isEmpty() && !s.is(Items.BARRIER);
            if (!any) return "auxiliary " + (i + 1) + " matches no item";
        }
        return null;
    }

    /** Why the named recipe stays, or null when the bench recipe may replace it. */
    @Nullable
    static String replacementRefusal(LeatherworkingRecipe bench, ResourceLocation id, @Nullable Recipe<?> named,
                                     Set<String> recipeBlacklist, Set<String> modBlacklist, RegistryAccess access) {
        if (recipeBlacklist.contains(id.toString())) return "it is in recipeBlacklist";
        if (!(named instanceof CraftingRecipe) || named.getType() != RecipeType.CRAFTING) {
            return named == null ? "no such recipe is loaded" : "it is not a crafting recipe";
        }
        ItemStack made;
        try {
            made = named.getResultItem(access);
        } catch (RuntimeException e) {
            return "its result cannot be read (" + e + ")";
        }
        if (made == null || made.isEmpty() || made.getItem() != bench.resultItem()) {
            return "it makes " + (made == null || made.isEmpty() ? "nothing" : BuiltInRegistries.ITEM.getKey(made.getItem()))
                    + ", not " + BuiltInRegistries.ITEM.getKey(bench.resultItem());
        }
        if (made.getCount() != bench.result().getCount()) {
            return "it makes " + made.getCount() + ", not " + bench.result().getCount();
        }
        if (modBlacklist.contains(namespace(made.getItem()))) return "its mod is in modBlacklist";
        return null;
    }

    /**
     * The automatic bench recipe for one crafting recipe, or null when it is not leather equipment: the unstackable
     * result must be leather armor or tagged leatherwork equipment, at least one ingredient must be wholly leather, and
     * no ingredient may itself be equipment. Leather ingredients become the leather count, the rest auxiliaries.
     */
    @Nullable
    public static LeatherworkingRecipe detect(ResourceLocation recipeId, CraftingRecipe recipe, ItemStack result, List<String> notes) {
        return detect(recipeId, recipe, result, notes, Set.of(), new HashMap<>());
    }

    @Nullable
    public static LeatherworkingRecipe detect(
            ResourceLocation recipeId,
            CraftingRecipe recipe,
            ItemStack result,
            List<String> notes,
            Set<ResourceLocation> usedIds,
            Map<ResourceLocation, String> keptRecipes
    ) {
        if (!isCandidate(result)) return null;
        if (result.getCount() != 1) {
            keptRecipes.put(recipeId, "produces multiple items (" + result.getCount() + ")");
            return null;
        }
        int leatherSlots = countLeather(recipe.getIngredients());
        if (leatherSlots == 0) return null;
        Class<?> cls = recipe.getClass();
        if (cls != ShapedRecipe.class && cls != ShapelessRecipe.class) {
            notes.add("Skipped " + recipeId + ": custom crafting recipe (" + cls.getSimpleName() + ")");
            keptRecipes.put(recipeId, "custom crafting serializer (" + cls.getSimpleName() + ")");
            return null;
        }
        List<AuxiliaryIngredient> aux = auxiliaries(recipe.getIngredients());
        if (aux == null) {
            String reason = hasEmptyIngredient(recipe.getIngredients())
                    ? "ingredient matches no item"
                    : "uses equipment as an ingredient";
            notes.add("Skipped " + recipeId + ": " + reason);
            keptRecipes.put(recipeId, reason);
            return null;
        }
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(result.getItem());
        ResourceLocation baseId = ImmersiveTanning.id("auto/" + itemId.getNamespace() + "/" + itemId.getPath());
        ResourceLocation id = baseId;
        if (usedIds.contains(id)) {
            String suffix = recipeId.getNamespace() + "_" + recipeId.getPath().replace('/', '_');
            id = ImmersiveTanning.id("auto/" + itemId.getNamespace() + "/" + itemId.getPath() + "__" + suffix);
            int seq = 2;
            while (usedIds.contains(id)) {
                id = ImmersiveTanning.id("auto/" + itemId.getNamespace() + "/" + itemId.getPath() + "__" + suffix + "_" + (seq++));
            }
        }
        return new LeatherworkingRecipe(id, leatherSlots, aux, result.copyWithCount(1), null, true, recipeId);
    }

    private static boolean isStandardReplaceableCrafting(CraftingRecipe recipe, ItemStack result) {
        if (recipe.isSpecial() || result.getCount() != 1) return false;
        Class<?> cls = recipe.getClass();
        if (cls != ShapedRecipe.class && cls != ShapelessRecipe.class) return false;
        return auxiliaries(recipe.getIngredients()) != null;
    }

    private static boolean sameResultVariant(ItemStack benchResult, ItemStack craftingResult) {
        return ItemStack.isSameItemSameComponents(benchResult, craftingResult);
    }

    private static String variantSignature(LeatherworkingRecipe r) {
        StringBuilder sb = new StringBuilder();
        sb.append(BuiltInRegistries.ITEM.getKey(r.resultItem())).append('|')
                .append(r.result().getComponentsPatch()).append('|')
                .append(r.leather()).append('|');
        for (AuxiliaryIngredient a : r.auxiliary()) {
            sb.append(ingredientKey(a.ingredient())).append('x').append(a.count()).append(';');
        }
        return sb.toString();
    }

    /**
     * The same recipe with another result, for the vanilla recipe classes whose fields are all readable. Subclasses and
     * other recipe types are left alone (null), since they may carry behaviour a copy would lose.
     */
    @Nullable
    static Recipe<?> withBindingResult(Recipe<?> r, ItemStack result) {
        Class<?> type = r.getClass();
        if (type == ShapedRecipe.class) {
            ShapedRecipe s = (ShapedRecipe) r;
            return new ShapedRecipe(s.getGroup(), s.category(), s.pattern, result, s.showNotification());
        }
        if (type == ShapelessRecipe.class) {
            ShapelessRecipe s = (ShapelessRecipe) r;
            return new ShapelessRecipe(s.getGroup(), s.category(), result, s.getIngredients());
        }
        if (r instanceof AbstractCookingRecipe c && !c.getIngredients().isEmpty()) {
            Ingredient in = c.getIngredients().get(0);
            if (type == SmeltingRecipe.class) return new SmeltingRecipe(c.getGroup(), c.category(), in, result, c.getExperience(), c.getCookingTime());
            if (type == BlastingRecipe.class) return new BlastingRecipe(c.getGroup(), c.category(), in, result, c.getExperience(), c.getCookingTime());
            if (type == SmokingRecipe.class) return new SmokingRecipe(c.getGroup(), c.category(), in, result, c.getExperience(), c.getCookingTime());
            if (type == CampfireCookingRecipe.class) return new CampfireCookingRecipe(c.getGroup(), c.category(), in, result, c.getExperience(), c.getCookingTime());
        }
        if (type == StonecutterRecipe.class && !r.getIngredients().isEmpty()) {
            return new StonecutterRecipe(r.getGroup(), r.getIngredients().get(0), result);
        }
        return null;
    }

    static boolean isCandidate(ItemStack result) {
        if (result.getMaxStackSize() != 1 || result.is(ModTags.NON_LEATHERWORK_EQUIPMENT)) return false;
        return result.is(ModTags.LEATHERWORK_EQUIPMENT) || EquipmentSeams.isLeatherArmor(result);
    }

    /** Number of ingredients that accept only leather. */
    static int countLeather(List<Ingredient> ingredients) {
        int count = 0;
        for (Ingredient ingredient : ingredients) {
            if (isLeather(ingredient)) count++;
        }
        return count;
    }

    static boolean isLeather(Ingredient ingredient) {
        if (ingredient.isEmpty()) return false;
        ItemStack[] items = ingredient.getItems();
        if (items.length == 0) return false;
        int real = 0;
        for (ItemStack s : items) {
            if (s.isEmpty() || s.is(Items.BARRIER)) return false;
            if (!s.is(ModTags.LEATHER_INGREDIENTS)) return false;
            real++;
        }
        return real > 0;
    }

    private static boolean hasEmptyIngredient(List<Ingredient> ingredients) {
        for (Ingredient ingredient : ingredients) {
            if (ingredient.isEmpty()) continue;
            boolean any = false;
            for (ItemStack s : ingredient.getItems()) {
                if (!s.isEmpty() && !s.is(Items.BARRIER)) {
                    any = true;
                    break;
                }
            }
            if (!any) return true;
        }
        return false;
    }

    private static String ingredientKey(Ingredient ingredient) {
        StringBuilder key = new StringBuilder(ingredient.getClass().getName()).append(':');
        if (ingredient.isCustom()) {
            Object custom = ingredient.getCustomIngredient();
            if (custom != null) {
                key.append(custom.getClass().getName()).append('#').append(Objects.hashCode(custom)).append(':');
            }
        }
        for (ItemStack s : ingredient.getItems()) {
            if (s.isEmpty() || s.is(Items.BARRIER)) continue;
            key.append(BuiltInRegistries.ITEM.getKey(s.getItem()))
                    .append('#').append(s.getCount())
                    .append('@').append(s.getComponentsPatch())
                    .append(',');
        }
        return key.toString();
    }

    /**
     * The non-leather ingredients grouped by predicate identity, or null if any ingredient resolves to no items or is
     * itself equipment (every item it accepts is damageable or leatherwork equipment: an upgrade of an existing piece).
     */
    @Nullable
    static List<AuxiliaryIngredient> auxiliaries(List<Ingredient> ingredients) {
        Map<String, Ingredient> byKey = new LinkedHashMap<>();
        Map<String, Integer> counts = new HashMap<>();
        for (Ingredient ingredient : ingredients) {
            if (ingredient.isEmpty() || isLeather(ingredient)) continue;
            ItemStack[] items = ingredient.getItems();
            if (items.length == 0) return null;
            boolean equipment = true;
            int real = 0;
            for (ItemStack s : items) {
                if (s.isEmpty() || s.is(Items.BARRIER)) continue;
                real++;
                equipment &= (s.isDamageableItem() || isCandidate(s));
            }
            if (real == 0 || equipment) return null;
            String key = ingredientKey(ingredient);
            byKey.putIfAbsent(key, ingredient);
            counts.merge(key, 1, Integer::sum);
        }
        List<AuxiliaryIngredient> out = new ArrayList<>();
        byKey.forEach((k, ingredient) -> out.add(new AuxiliaryIngredient(ingredient, counts.get(k))));
        return out;
    }

    private static String namespace(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).getNamespace();
    }

    /** Clears state when the server stops, so a later world starts clean. */
    public static synchronized void reset() {
        current = EMPTY;
        dirty = true;
        pristine = null;
        pristineGeneration = -1;
    }
}
