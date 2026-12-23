package com.otectus.immersivetanning.effect;

import com.otectus.immersivetanning.ImmersiveTanning;
import com.otectus.immersivetanning.api.TraitEffect;
import com.otectus.immersivetanning.leather.Finish;
import com.otectus.immersivetanning.leather.LeatherworkData;
import com.otectus.immersivetanning.registry.ModDataComponents;
import com.otectus.immersivetanning.trait.TraitEffects;
import com.otectus.immersivetanning.trait.TraitRef;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.gameevent.GameEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import net.neoforged.neoforge.event.VanillaGameEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * What finished leatherwork does when worn. Every effect is per piece, so each piece contributes and a full set only
 * stacks the contributions (no set threshold). Workmanship scales armor and the finish's own effect; Integrity scales
 * durability (see {@link #adjustDamage}). How much each is worth is the piece's {@link LeatherworkPolicy}: ordinary
 * leather, or the moderate scale-backed values for another mod's armor stitched over a leather backing.
 * <ul>
 *     <li>Supple - movement speed, a smaller detection range, and boots that keep footsteps from sculk.</li>
 *     <li>Harness - much more durability, and the best field repair (see FieldRepair).</li>
 *     <li>Hardened - extra armor and some toughness: a share of the piece's own armor on leather, a flat amount on
 *     scale-backed pieces.</li>
 * </ul>
 */
@EventBusSubscriber(modid = ImmersiveTanning.MOD_ID)
public final class LeatherworkEffects {
    private static final Map<EquipmentSlot, ResourceLocation> ARMOR_IDS = ids("armor");
    private static final Map<EquipmentSlot, ResourceLocation> TOUGHNESS_IDS = ids("armor_toughness");
    private static final Map<EquipmentSlot, ResourceLocation> SPEED_IDS = ids("movement_speed");
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private static Map<EquipmentSlot, ResourceLocation> ids(String attribute) {
        Map<EquipmentSlot, ResourceLocation> map = new EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            map.put(slot, ImmersiveTanning.id(attribute + "/" + slot.getName()));
        }
        return map;
    }

    /** Workmanship as a multiplier of armor and finish effects, by the piece's policy. */
    public static double efficacy(ItemStack stack, LeatherworkData data) {
        return LeatherworkPolicy.of(stack).efficacy(data);
    }

    /** Integrity, finish and trait as one durability multiplier, by the piece's policy. */
    public static double durability(ItemStack stack, LeatherworkData data) {
        return LeatherworkPolicy.of(stack).durability(data);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onAttributeModifiers(ItemAttributeModifierEvent event) {
        ItemStack stack = event.getItemStack();
        Optional<LeatherworkData> found = LeatherworkData.get(stack);
        if (found.isEmpty()) return;
        Equipable equipable = Equipable.get(stack);
        if (equipable == null) return;
        EquipmentSlot slot = equipable.getEquipmentSlot();
        if (!slot.isArmor()) return;
        EquipmentSlotGroup slotGroup = EquipmentSlotGroup.bySlot(slot);
        LeatherworkData data = found.get();
        try {
            LeatherworkPolicy policy = LeatherworkPolicy.of(stack);
            double efficacy = policy.efficacy(data);
            boolean hardened = data.finish() == Finish.HARDENED;
            ItemAttributeModifiers original = event.getDefaultModifiers();
            double armorMultiplier = efficacy;
            if (hardened) armorMultiplier += policy.hardenedArmorShare() * efficacy;
            double flatArmor = hardened ? policy.hardenedArmor() * efficacy : 0;
            double baseAdditions = additions(original, Attributes.ARMOR, slot);
            boolean rescale = baseAdditions > 0 && Math.abs(armorMultiplier - 1.0) > 1.0E-6;
            boolean flatAdded = false;
            if (baseAdditions > 0 && (rescale || flatArmor > 0)) {
                // Rescale the piece's own armor modifiers in place (same ids), so the tooltip shows one armor line;
                // a flat Hardened bonus joins the first of them.
                for (ItemAttributeModifiers.Entry entry : List.copyOf(event.getModifiers())) {
                    if (!entry.attribute().equals(Attributes.ARMOR) || !entry.slot().test(slot)) continue;
                    AttributeModifier m = entry.modifier();
                    if (m.operation() != AttributeModifier.Operation.ADD_VALUE || !hasDefaultEntry(original, entry)) continue;
                    double amount = rescale ? m.amount() * armorMultiplier : m.amount();
                    if (!flatAdded) amount += flatArmor;
                    flatAdded = true;
                    event.replaceModifier(Attributes.ARMOR, new AttributeModifier(m.id(), amount, m.operation()), entry.slot());
                }
            }
            if (!flatAdded && flatArmor > 0) {
                event.addModifier(Attributes.ARMOR, new AttributeModifier(ARMOR_IDS.get(slot), flatArmor, AttributeModifier.Operation.ADD_VALUE), slotGroup);
            }
            if (hardened) {
                double toughness = policy.hardenedToughness() * efficacy;
                if (toughness > 0) {
                    event.addModifier(Attributes.ARMOR_TOUGHNESS,
                            new AttributeModifier(TOUGHNESS_IDS.get(slot), toughness, AttributeModifier.Operation.ADD_VALUE), slotGroup);
                }
            }
            if (data.finish() == Finish.SUPPLE) {
                double speed = policy.suppleSpeed() * efficacy;
                if (speed > 0) {
                    event.addModifier(Attributes.MOVEMENT_SPEED,
                            new AttributeModifier(SPEED_IDS.get(slot), speed, AttributeModifier.Operation.ADD_MULTIPLIED_BASE), slotGroup);
                }
            }
            TraitEffect effect = traitEffect(data.trait());
            if (effect != null) effect.addModifiers(event, data.trait());
        } catch (RuntimeException e) {
            ImmersiveTanning.LOGGER.debug("Could not apply leatherwork effects to {}: {}", stack, e.toString());
        }
    }

    /** Supple pieces shrink the range at which mobs notice the wearer. */
    @SubscribeEvent
    public static void onVisibility(LivingEvent.LivingVisibilityEvent event) {
        double multiplier = 1.0;
        for (EquipmentSlot slot : ARMOR) {
            ItemStack stack = event.getEntity().getItemBySlot(slot);
            Optional<LeatherworkData> data = LeatherworkData.get(stack);
            if (data.isEmpty() || data.get().finish() != Finish.SUPPLE) continue;
            LeatherworkPolicy policy = LeatherworkPolicy.of(stack);
            if (policy.suppleVisibility() > 0) multiplier *= 1.0 - Mth.clamp(policy.suppleVisibility() * policy.efficacy(data.get()), 0.0, 0.5);
        }
        if (multiplier < 1.0) event.modifyVisibility(multiplier);
    }

    /** Supple boots keep footsteps and landings from reaching sculk sensors and wardens, like wool. */
    @SubscribeEvent
    public static void onGameEvent(VanillaGameEvent event) {
        Holder<GameEvent> type = event.getVanillaEvent();
        if (!type.is(GameEvent.STEP) && !type.is(GameEvent.HIT_GROUND) && !type.is(GameEvent.SWIM)) return;
        Entity cause = event.getCause();
        if (!(cause instanceof LivingEntity living)) return;
        ItemStack bootsStack = living.getItemBySlot(EquipmentSlot.FEET);
        Optional<LeatherworkData> boots = LeatherworkData.get(bootsStack);
        if (boots.isPresent() && boots.get().finish() == Finish.SUPPLE && LeatherworkPolicy.of(bootsStack).suppleMuffle()) event.setCanceled(true);
    }

    /** Innate hide traits reduce the damage types they resist, per piece. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onDamage(LivingDamageEvent.Pre event) {
        float multiplier = 1F;
        for (EquipmentSlot slot : ARMOR) {
            Optional<LeatherworkData> data = LeatherworkData.get(event.getEntity().getItemBySlot(slot));
            if (data.isEmpty() || data.get().trait() == null) continue;
            TraitEffect effect = traitEffect(data.get().trait());
            if (effect != null) multiplier *= effect.damageMultiplier(event.getSource(), data.get().trait());
        }
        if (multiplier < 1F) event.setNewDamage(event.getNewDamage() * Math.max(0F, multiplier));
    }

    /**
     * Durability conversion: rather than changing an item's maximum durability (which arbitrary items may read
     * directly), each incoming damage point is scaled by 1 / multiplier, keeping the fractional remainder in
     * {@link ModDataComponents#DURABILITY_CARRY} so the conversion is deterministic. Unbreaking and Mending run
     * unchanged on top. Called from ItemStackMixin before EnchantmentHelper durability processing in {@code hurtAndBreak}.
     */
    public static int adjustDamage(ItemStack stack, int amount) {
        if (amount <= 0) return amount;
        Optional<LeatherworkData> data = LeatherworkData.get(stack);
        if (data.isEmpty()) return amount;
        double multiplier = Math.max(0.01, LeatherworkPolicy.of(stack).durability(data.get()));
        if (Math.abs(multiplier - 1.0) < 1.0E-6) return amount;
        double existing = stack.getOrDefault(ModDataComponents.DURABILITY_CARRY.get(), 0.0);
        double carry = existing + amount / multiplier;
        int applied = (int) Math.floor(carry);
        stack.set(ModDataComponents.DURABILITY_CARRY.get(), carry - applied);
        return applied;
    }

    private static TraitEffect traitEffect(TraitRef trait) {
        return trait == null ? null : TraitEffects.get(trait.effect());
    }

    private static boolean hasDefaultEntry(ItemAttributeModifiers defaults, ItemAttributeModifiers.Entry candidate) {
        for (ItemAttributeModifiers.Entry e : defaults.modifiers()) {
            if (e.attribute().equals(candidate.attribute()) && e.modifier().id().equals(candidate.modifier().id()) && e.slot() == candidate.slot()) {
                return true;
            }
        }
        return false;
    }

    private static double additions(ItemAttributeModifiers modifiers, Holder<Attribute> attribute, EquipmentSlot slot) {
        double sum = 0;
        for (ItemAttributeModifiers.Entry entry : modifiers.modifiers()) {
            if (entry.attribute().equals(attribute) && entry.slot().test(slot)
                    && entry.modifier().operation() == AttributeModifier.Operation.ADD_VALUE) {
                sum += entry.modifier().amount();
            }
        }
        return sum;
    }

    public static double lerp(double min, double max, int score) {
        return LeatherworkPolicy.lerp(min, max, score);
    }

    private LeatherworkEffects() {}
}
