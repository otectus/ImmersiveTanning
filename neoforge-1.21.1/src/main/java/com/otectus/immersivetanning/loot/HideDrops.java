package com.otectus.immersivetanning.loot;

import com.otectus.immersivetanning.ImmersiveTanning;
import com.otectus.immersivetanning.compat.geneticanimals.GeneticAnimals;
import com.otectus.immersivetanning.compat.geneticanimals.GeneticAnimalsDrops;
import com.otectus.immersivetanning.config.ServerConfig;
import com.otectus.immersivetanning.hide.HideSourceLoader;
import com.otectus.immersivetanning.leather.BindingLeather;
import com.otectus.immersivetanning.registry.ModItems;
import com.otectus.immersivetanning.registry.ModTags;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.GameRules;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.function.Predicate;

/**
 * The hide an entity drops, shared by the loot modifier (loot tables) and the drops fallback below (mods such as
 * Lycanites that hand out drops without a loot table and fire only {@link LivingDropsEvent}).
 *
 * <p>Carried inventory and worn equipment tracked by {@link DeathDrops} are never deleted, converted into Binding
 * Leather, or treated as proof of biological drops.</p>
 *
 * <p>A carcass kill - an observed spawned carcass, or a verified carcass tool/enchantment on a supported
 * {@code #immersive_tanning:carcass_animals} adult - drops no hide: the mod that butchers the carcass supplies the
 * skin, and the rack accepts that skin through a hide mounting recipe.</p>
 */
@EventBusSubscriber(modid = ImmersiveTanning.MOD_ID)
public final class HideDrops {
    private static final TagKey<Item> FD_KNIVES = ItemTags.create(ResourceLocation.fromNamespaceAndPath("farmersdelight", "tools/knives"));
    private static final TagKey<Item> BUTCHERY_CLEAVER = ItemTags.create(ResourceLocation.fromNamespaceAndPath("butchery", "cleaver"));

    /** Resolves the killer's Looting enchantment level from the data-driven enchantment registry. */
    public static int lootingLevel(LivingEntity victim, @Nullable Entity killer) {
        if (!(killer instanceof LivingEntity living)) return 0;
        var lookup = victim.level().registryAccess().lookup(Registries.ENCHANTMENT);
        if (lookup.isEmpty()) return 0;
        var looting = lookup.get().get(Enchantments.LOOTING);
        return looting.map(holder -> EnchantmentHelper.getEnchantmentLevel(holder, living)).orElse(0);
    }

    /** Replaces the leather in {@code loot} with the source's hides, or only removes it on a carcass kill. */
    public static void apply(List<ItemStack> loot, LivingEntity victim, HideSourceLoader.HideSource source, @Nullable Entity killer,
                             int looting, RandomSource random) {
        boolean carcass = butcheredAsCarcass(victim, killer);
        if (carcass || ServerConfig.get(ServerConfig.REPLACE_LEATHER_DROPS)) loot.removeIf(stack -> stack.is(ModTags.REPLACED_BY_HIDES));
        if (!carcass) loot.addAll(hides(source, looting, random));
    }

    /** The hide stacks one death yields. */
    public static List<ItemStack> hides(HideSourceLoader.HideSource source, int looting, RandomSource random) {
        int count = source.count();
        if (ServerConfig.get(ServerConfig.LOOTING_ADDS_HIDES) && looting > 0) count += random.nextInt(looting + 1);
        ItemStack hide = ModItems.rawHide(source.size()).create(source.traitRef());
        List<ItemStack> out = new ArrayList<>();
        while (count > 0) {
            int n = Math.min(count, hide.getMaxStackSize());
            out.add(hide.copyWithCount(n));
            count -= n;
        }
        return out;
    }

    public static boolean butcheredAsCarcass(LivingEntity victim, @Nullable Entity killer) {
        if (victim.isBaby()) return false;
        DeathDrops record = DeathDrops.of(victim);
        if (record != null && record.carcass()) return true;
        if (!victim.getType().is(ModTags.CARCASS_ANIMALS) || !(killer instanceof LivingEntity living)) return false;
        String namespace = EntityType.getKey(victim.getType()).getNamespace();
        if ("alexsmobs".equals(namespace)) {
            if (!ModList.get().isLoaded("alexsbutchery")) return false;
            if (victim instanceof TamableAnimal tame && tame.isTame()) return false;
        } else if ("iceandfire".equals(namespace) && !ModList.get().isLoaded("iceandfirebutchery")) {
            return false;
        }
        ItemStack weapon = living.getMainHandItem();
        if (weapon.isEmpty()) return false;
        if (hasCarcassEnchantment(weapon)) return true;
        if (!weapon.is(ModTags.CARCASS_TOOLS)) return false;
        if (ModList.get().isLoaded("butchery") && weapon.is(FD_KNIVES) && !weapon.is(BUTCHERY_CLEAVER)) return false;
        return true;
    }

    private static boolean hasCarcassEnchantment(ItemStack weapon) {
        ItemEnchantments enchantments = weapon.getTagEnchantments();
        if (enchantments.isEmpty()) return false;
        for (String id : ServerConfig.list(ServerConfig.CARCASS_ENCHANTMENTS)) {
            ResourceLocation key = ResourceLocation.tryParse(id);
            if (key == null) continue;
            ResourceKey<Enchantment> enchKey = ResourceKey.create(Registries.ENCHANTMENT, key);
            for (Holder<Enchantment> holder : enchantments.keySet()) {
                if (holder.is(enchKey) && enchantments.getLevel(holder) > 0) return true;
            }
        }
        return false;
    }

    /**
     * Drops that never went through a loot table: natural leather an adult entity with a hide source drops becomes its
     * hide (or, when its loot table already gave the hide, simply goes), and natural vanilla leather in any mob's drops
     * becomes Binding Leather. Carried cargo and worn equipment are strictly preserved untouched.
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLivingDrops(LivingDropsEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim instanceof Player || victim.level().isClientSide) return;
        if (GeneticAnimals.owns(victim.getType())) {
            GeneticAnimalsDrops.handle(event);
            return;
        }
        DeathDrops record = DeathDrops.of(victim);
        Predicate<ItemEntity> eligible = drop -> record == null || !record.isCarried(drop);
        HideSourceLoader.HideSource source = HideSourceLoader.forEntity(victim.getType());
        boolean mobLoot = victim.level().getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT);
        if (source != null && mobLoot && !victim.isBaby() && contains(event, true, eligible) && (record == null || record.claim())) {
            List<ItemStack> stacks = new ArrayList<>();
            for (ItemEntity drop : event.getDrops()) {
                if (eligible.test(drop)) stacks.add(drop.getItem());
            }
            Entity killer = event.getSource().getEntity();
            if (!contains(event, false, eligible)) {
                apply(stacks, victim, source, killer, lootingLevel(victim, killer), victim.getRandom());
            } else if (ServerConfig.get(ServerConfig.REPLACE_LEATHER_DROPS) || butcheredAsCarcass(victim, killer)) {
                stacks.removeIf(stack -> stack.is(ModTags.REPLACED_BY_HIDES));
            }
            for (Iterator<ItemEntity> it = event.getDrops().iterator(); it.hasNext(); ) {
                ItemEntity drop = it.next();
                if (!eligible.test(drop)) continue;
                if (!stacks.removeIf(s -> s == drop.getItem())) it.remove();
            }
            for (ItemStack hide : stacks) {
                ItemEntity drop = new ItemEntity(victim.level(), victim.getX(), victim.getY() + 0.5, victim.getZ(), hide);
                drop.setDefaultPickUpDelay();
                event.getDrops().add(drop);
            }
        }
        toBindingLeather(event.getDrops(), eligible);
    }

    /** Vanilla leather among the eligible drops becomes Binding Leather, when {@code replaceLeatherLoot} is on. */
    public static void toBindingLeather(Collection<ItemEntity> drops, Predicate<ItemEntity> eligible) {
        if (!ServerConfig.get(ServerConfig.REPLACE_LEATHER_LOOT)) return;
        for (ItemEntity drop : drops) {
            if (!eligible.test(drop)) continue;
            ItemStack replaced = BindingLeather.replace(drop.getItem());
            if (replaced != drop.getItem()) drop.setItem(replaced);
        }
    }

    /** Whether eligible drops hold leather replaced by hides ({@code replaced}) or a raw hide already ({@code !replaced}). */
    private static boolean contains(LivingDropsEvent event, boolean replaced, Predicate<ItemEntity> eligible) {
        for (ItemEntity drop : event.getDrops()) {
            if (!eligible.test(drop)) continue;
            if (drop.getItem().is(replaced ? ModTags.REPLACED_BY_HIDES : ModTags.RAW_HIDES)) return true;
        }
        return false;
    }

    private HideDrops() {}
}
