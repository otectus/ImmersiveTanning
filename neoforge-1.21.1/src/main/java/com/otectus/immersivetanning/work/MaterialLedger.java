package com.otectus.immersivetanning.work;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * The exact stacks a bench job took from a player, each with its role. While a job holds them they exist nowhere else:
 * not in the player's inventory, not in a display copy. They leave the ledger exactly once - returned whole when an
 * unstarted job is cancelled or a job is recovered, carried inside an unfinished workpiece, or consumed when the
 * piece is committed (crafting remainders, such as an emptied bucket, come back then).
 */
public final class MaterialLedger {
    public enum Role { LEATHER, AUXILIARY, WORKPIECE, SCRAP }

    public record Entry(Role role, ItemStack stack) {}

    private final List<Entry> entries = new ArrayList<>();

    public void add(Role role, ItemStack stack) {
        if (!stack.isEmpty()) entries.add(new Entry(role, stack.copy()));
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    public List<Entry> entries() {
        return List.copyOf(entries);
    }

    /** Copies of every stack of a role. */
    public List<ItemStack> stacks(Role role) {
        List<ItemStack> out = new ArrayList<>();
        for (Entry e : entries) if (e.role() == role) out.add(e.stack().copy());
        return out;
    }

    public int count(Role role) {
        int n = 0;
        for (Entry e : entries) if (e.role() == role) n += e.stack().getCount();
        return n;
    }

    /** Removes everything and returns it (the one exit of the ledger). */
    public List<ItemStack> drain() {
        List<ItemStack> out = new ArrayList<>();
        for (Entry e : entries) out.add(e.stack().copy());
        entries.clear();
        return out;
    }

    /** Consumes the materials and returns their crafting remainders (merged by item/components up to max stack size). */
    public List<ItemStack> consume() {
        List<ItemStack> remainders = new ArrayList<>();
        for (Entry e : entries) {
            ItemStack stack = e.stack();
            if (e.role() == Role.AUXILIARY && stack.hasCraftingRemainingItem()) {
                for (int i = 0; i < stack.getCount(); i++) {
                    ItemStack remainder = stack.getCraftingRemainingItem();
                    if (!remainder.isEmpty()) addMerged(remainders, remainder.copy());
                }
            }
        }
        entries.clear();
        return remainders;
    }

    private static void addMerged(List<ItemStack> list, ItemStack stack) {
        for (ItemStack existing : list) {
            if (stack.isEmpty()) return;
            if (ItemStack.isSameItemSameComponents(existing, stack) && existing.getCount() < existing.getMaxStackSize()) {
                int move = Math.min(stack.getCount(), existing.getMaxStackSize() - existing.getCount());
                existing.grow(move);
                stack.shrink(move);
            }
        }
        if (!stack.isEmpty()) list.add(stack);
    }

    public ListTag save(HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Entry e : entries) {
            if (e.stack().isEmpty()) continue;
            CompoundTag t = new CompoundTag();
            t.put("Stack", e.stack().save(registries));
            t.putString("LedgerRole", e.role().name());
            list.add(t);
        }
        return list;
    }

    public static MaterialLedger load(ListTag list, HolderLookup.Provider registries) {
        MaterialLedger ledger = new MaterialLedger();
        for (Tag t : list) {
            if (!(t instanceof CompoundTag c)) continue;
            Role role;
            try {
                role = Role.valueOf(c.getString("LedgerRole"));
            } catch (IllegalArgumentException e) {
                role = Role.AUXILIARY;
            }
            CompoundTag stackTag = c.contains("Stack", Tag.TAG_COMPOUND) ? c.getCompound("Stack") : c;
            ItemStack stack = ItemStack.parseOptional(registries, stackTag);
            if (!stack.isEmpty()) ledger.entries.add(new Entry(role, stack));
        }
        return ledger;
    }

    public MaterialLedger copy() {
        MaterialLedger copy = new MaterialLedger();
        for (Entry e : entries) copy.add(e.role(), e.stack());
        return copy;
    }
}
