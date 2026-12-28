package com.otectus.immersivetanning.client.station;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Tells apart pattern results whose items share a display name (Ice and Fire's twelve dragon-scale chestplates are all
 * "Dragon Scale Chestplate"; vanilla's music discs are all "Music Disc"): each such item gets a short label from the
 * words of its registry id that the others lack ("Red", "Cat"), prefixed by its mod's name when the items come from
 * different mods. An item with a name of its own gets none.
 */
public final class VariantLabels {

    public static Map<Item, Component> of(List<ItemStack> results) {
        Map<String, List<Item>> byName = new LinkedHashMap<>();
        for (ItemStack stack : results) {
            if (stack.isEmpty()) continue;
            List<Item> items = byName.computeIfAbsent(stack.getHoverName().getString(), k -> new ArrayList<>());
            if (!items.contains(stack.getItem())) items.add(stack.getItem());
        }
        Map<Item, Component> out = new HashMap<>();
        for (List<Item> items : byName.values()) {
            if (items.size() < 2) continue;
            List<ResourceLocation> ids = new ArrayList<>();
            for (Item item : items) ids.add(ForgeRegistries.ITEMS.getKey(item));
            Set<String> common = null;
            Set<String> namespaces = new HashSet<>();
            for (ResourceLocation id : ids) {
                if (id == null) continue;
                namespaces.add(id.getNamespace());
                Set<String> words = new HashSet<>(Arrays.asList(id.getPath().split("[_/]")));
                if (common == null) common = words;
                else common.retainAll(words);
            }
            Map<Item, String> labels = new LinkedHashMap<>();
            for (int i = 0; i < items.size(); i++) {
                ResourceLocation id = ids.get(i);
                if (id == null) continue;
                StringBuilder label = new StringBuilder();
                if (namespaces.size() > 1) label.append(modName(id.getNamespace()));
                for (String word : id.getPath().split("[_/]")) {
                    if (word.isEmpty() || common != null && common.contains(word)) continue;
                    if (!label.isEmpty()) label.append(' ');
                    label.append(capitalise(word));
                }
                labels.put(items.get(i), label.isEmpty() ? id.toString() : label.toString());
            }
            // Ids that differ only in word order (or not at all) still need telling apart: use the whole id.
            Set<String> seen = new HashSet<>();
            Set<String> repeated = new HashSet<>();
            for (String label : labels.values()) if (!seen.add(label)) repeated.add(label);
            for (int i = 0; i < items.size(); i++) {
                String label = labels.get(items.get(i));
                if (label == null) continue;
                out.put(items.get(i), Component.literal(repeated.contains(label) ? ids.get(i).toString() : label));
            }
        }
        return out;
    }

    /**
     * Variant labels keyed by recipe ID: distinguishes both different items sharing a hover name and multiple bench
     * recipes producing the same item with distinct costs or auxiliary ingredients.
     */
    public static Map<ResourceLocation, Component> byEntry(List<com.otectus.immersivetanning.network.packet.BenchOffersPacket.Entry> entries) {
        Map<Item, Component> itemLabels = of(entries.stream().map(com.otectus.immersivetanning.network.packet.BenchOffersPacket.Entry::result).toList());
        Map<Item, List<com.otectus.immersivetanning.network.packet.BenchOffersPacket.Entry>> byItem = new LinkedHashMap<>();
        for (var e : entries) {
            byItem.computeIfAbsent(e.result().getItem(), k -> new ArrayList<>()).add(e);
        }
        Map<ResourceLocation, Component> out = new HashMap<>();
        for (var e : entries) {
            var siblings = byItem.get(e.result().getItem());
            Component base = itemLabels.get(e.result().getItem());
            if (siblings == null || siblings.size() < 2) {
                if (base != null) out.put(e.recipe(), base);
                continue;
            }
            String sub;
            if (!e.auxiliary().isEmpty()) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < Math.min(2, e.auxiliary().size()); i++) {
                    if (i > 0) sb.append(" + ");
                    ItemStack aux = e.auxiliary().get(i);
                    sb.append(aux.getHoverName().getString());
                    if (aux.getCount() > 1) sb.append(" x").append(aux.getCount());
                }
                sub = sb.toString();
            } else {
                sub = e.leather() + " leather";
            }
            String full = base != null ? base.getString() + ", " + sub : sub;
            out.put(e.recipe(), Component.literal(full));
        }
        // Disambiguate if two same-item entries still produced identical summary strings
        Map<String, Integer> freq = new HashMap<>();
        for (var e : entries) {
            Component c = out.get(e.recipe());
            if (c != null) freq.merge(e.result().getHoverName().getString() + "|" + c.getString(), 1, Integer::sum);
        }
        for (var e : entries) {
            Component c = out.get(e.recipe());
            if (c != null && freq.getOrDefault(e.result().getHoverName().getString() + "|" + c.getString(), 0) > 1) {
                out.put(e.recipe(), Component.literal(e.recipe().toString()));
            }
        }
        return out;
    }

    private static String modName(String namespace) {
        return ModList.get().getModContainerById(namespace).map(c -> c.getModInfo().getDisplayName()).orElse(namespace);
    }

    private static String capitalise(String word) {
        return word.substring(0, 1).toUpperCase(Locale.ROOT) + word.substring(1);
    }

    private VariantLabels() {}
}
