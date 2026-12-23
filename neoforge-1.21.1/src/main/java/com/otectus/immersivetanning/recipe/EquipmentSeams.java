package com.otectus.immersivetanning.recipe;

import com.otectus.immersivetanning.ImmersiveTanning;
import com.otectus.immersivetanning.minigame.SeamPatterns;
import com.otectus.immersivetanning.minigame.StitchPattern;
import com.otectus.immersivetanning.work.WorkPatterns;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.AnimalArmorItem;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SaddleItem;

import java.util.Locale;

/**
 * Picks a seam / work pattern for a result that does not name one: an item tag {@code <namespace>:seams/<path>}
 * naming the pattern/seam {@code <namespace>:<path>} (so modded saddles can take the saddle pattern), then equipment
 * slot, horse gear, item-id category heuristics, or the generic wrap.
 */
public final class EquipmentSeams {

    public static ResourceLocation classify(ItemStack stack) {
        for (ResourceLocation pattern : WorkPatterns.ids()) {
            if (stack.is(ItemTags.create(ResourceLocation.fromNamespaceAndPath(pattern.getNamespace(), "seams/" + pattern.getPath())))) return pattern;
        }
        for (ResourceLocation seam : SeamPatterns.ids()) {
            if (stack.is(ItemTags.create(ResourceLocation.fromNamespaceAndPath(seam.getNamespace(), "seams/" + seam.getPath())))) return seam;
        }
        if (stack.getItem() instanceof SaddleItem) return ImmersiveTanning.id("saddle");
        if (stack.getItem() instanceof AnimalArmorItem) return ImmersiveTanning.id("horse_armor");
        Equipable equipable = Equipable.get(stack);
        if (stack.getItem() instanceof ArmorItem || equipable != null) {
            if (equipable != null) {
                return switch (equipable.getEquipmentSlot()) {
                    case HEAD -> ImmersiveTanning.id("helmet");
                    case CHEST -> ImmersiveTanning.id("chestplate");
                    case LEGS -> ImmersiveTanning.id("leggings");
                    case FEET -> ImmersiveTanning.id("boots");
                    default -> classifyByPath(stack);
                };
            }
        }
        return classifyByPath(stack);
    }

    private static ResourceLocation classifyByPath(ItemStack stack) {
        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().toLowerCase(Locale.ROOT);
        if (path.contains("saddle")) return ImmersiveTanning.id("saddle");
        if (path.contains("horse_armor") || path.contains("barding")) return ImmersiveTanning.id("horse_armor");
        if (path.contains("collar") || path.contains("bridle") || path.contains("halter") || path.contains("rein")
                || path.contains("harness") || path.contains("belt") || path.contains("strap")
                || path.contains("leash") || path.contains("lead")) return ImmersiveTanning.id("strap");
        if (path.contains("boot") || path.contains("shoe") || path.contains("greave")) return ImmersiveTanning.id("boots");
        if (path.contains("helmet") || path.contains("cap") || path.contains("hood")
                || path.contains("hat") || path.contains("cowl")) return ImmersiveTanning.id("helmet");
        if (path.contains("chestplate") || path.contains("tunic") || path.contains("jerkin")
                || path.contains("vest") || path.contains("cloak") || path.contains("cuirass")
                || path.contains("coat")) return ImmersiveTanning.id("chestplate");
        if (path.contains("legging") || path.contains("pants") || path.contains("trouser")
                || path.contains("chaps") || path.contains("breech")) return ImmersiveTanning.id("leggings");
        return StitchPattern.GENERIC;
    }

    /** Vanilla-style leather armor and dyeable leather gear, which are leatherwork even without a tag. */
    public static boolean isLeatherArmor(ItemStack stack) {
        if (stack.getItem() instanceof ArmorItem armor && armor.getMaterial().is(ArmorMaterials.LEATHER)) return true;
        return stack.is(ItemTags.DYEABLE);
    }

    private EquipmentSeams() {}
}
