package com.otectus.immersivetanning.recipe;

import com.otectus.immersivetanning.work.WorkRules;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Queue;

/**
 * Checks and removes auxiliary ingredients from a player's main inventory and offhand using a deterministic
 * bipartite flow allocation shared by preview ({@link #hasAll}) and atomic removal ({@link #take}), so overlapping
 * broad and narrow ingredient predicates never starve a valid assignment and protected tool/armor slots are untouched.
 */
public final class AuxInventory {
    private static final int OFFHAND_SLOT = 40;

    public static boolean hasAll(Player player, List<AuxiliaryIngredient> auxiliary, int protectedSlot) {
        return plan(player, auxiliary, protectedSlot) != null;
    }

    /** The first auxiliary ingredient that cannot be satisfied (accounting for shared slots), or null if all fit. */
    @Nullable
    public static AuxiliaryIngredient firstMissing(Player player, List<AuxiliaryIngredient> auxiliary, int protectedSlot) {
        if (plan(player, auxiliary, protectedSlot) != null) return null;
        for (int k = 1; k <= auxiliary.size(); k++) {
            if (plan(player, auxiliary.subList(0, k), protectedSlot) == null) {
                return auxiliary.get(k - 1);
            }
        }
        return auxiliary.isEmpty() ? null : auxiliary.get(0);
    }

    /** Removes the ingredients and returns them, or returns null (removing nothing) if any is missing. */
    @Nullable
    public static List<ItemStack> take(Player player, List<AuxiliaryIngredient> auxiliary, int protectedSlot) {
        int[] take = plan(player, auxiliary, protectedSlot);
        if (take == null) return null;
        Inventory inv = player.getInventory();
        List<ItemStack> taken = new ArrayList<>();
        for (int slot = 0; slot < take.length; slot++) {
            if (take[slot] > 0) {
                ItemStack removed = inv.removeItem(slot, take[slot]);
                if (!removed.isEmpty()) taken.add(removed);
            }
        }
        inv.setChanged();
        return taken;
    }

    @Nullable
    static int[] plan(Player player, List<AuxiliaryIngredient> auxiliary, int protectedSlot) {
        Inventory inv = player.getInventory();
        int size = inv.getContainerSize();
        if (auxiliary.isEmpty()) return new int[size];

        int protectedKnife = WorkRules.findTool(player, WorkRules::isKnife, -1);
        int protectedAwl = WorkRules.findTool(player, WorkRules::isAwl, -1);

        List<Integer> usableSlots = new ArrayList<>();
        for (int slot = 0; slot < size; slot++) {
            if (!usable(slot, protectedSlot, inv)) continue;
            if (slot == protectedKnife || slot == protectedAwl) continue;
            ItemStack stack = inv.getItem(slot);
            if (!stack.isEmpty() && stack.getCount() > 0) {
                usableSlots.add(slot);
            }
        }

        int m = auxiliary.size();
        int u = usableSlots.size();
        int totalNeed = 0;
        for (AuxiliaryIngredient aux : auxiliary) {
            if (aux.count() > 0) totalNeed += aux.count();
        }
        if (totalNeed == 0) return new int[size];
        if (u == 0) return null;

        // Node layout: 0 = Source, 1..m = Aux[i], m+1..m+u = UsableSlot[j], m+u+1 = Sink
        int source = 0;
        int sink = m + u + 1;
        int nodeCount = sink + 1;
        int[][] cap = new int[nodeCount][nodeCount];

        for (int i = 0; i < m; i++) {
            AuxiliaryIngredient aux = auxiliary.get(i);
            int need = Math.max(0, aux.count());
            cap[source][1 + i] = need;
            for (int j = 0; j < u; j++) {
                ItemStack stack = inv.getItem(usableSlots.get(j));
                if (aux.ingredient().test(stack)) {
                    cap[1 + i][1 + m + j] = need;
                }
            }
        }
        for (int j = 0; j < u; j++) {
            cap[1 + m + j][sink] = inv.getItem(usableSlots.get(j)).getCount();
        }

        // Deterministic Edmonds-Karp augmenting-path max flow
        int flow = 0;
        int[] parent = new int[nodeCount];
        Queue<Integer> queue = new ArrayDeque<>(nodeCount);
        while (flow < totalNeed) {
            Arrays.fill(parent, -1);
            parent[source] = source;
            queue.clear();
            queue.add(source);
            while (!queue.isEmpty() && parent[sink] == -1) {
                int cur = queue.poll();
                for (int nxt = 0; nxt < nodeCount; nxt++) {
                    if (parent[nxt] == -1 && cap[cur][nxt] > 0) {
                        parent[nxt] = cur;
                        if (nxt == sink) break;
                        queue.add(nxt);
                    }
                }
            }
            if (parent[sink] == -1) return null;
            int push = Integer.MAX_VALUE;
            for (int v = sink; v != source; v = parent[v]) {
                push = Math.min(push, cap[parent[v]][v]);
            }
            for (int v = sink; v != source; v = parent[v]) {
                int p = parent[v];
                cap[p][v] -= push;
                cap[v][p] += push;
            }
            flow += push;
        }

        int[] take = new int[size];
        for (int j = 0; j < u; j++) {
            int slotNode = 1 + m + j;
            // Reverse residual capacity on (slotNode -> sink) equals total units consumed from that slot.
            int used = cap[sink][slotNode];
            if (used > 0) take[usableSlots.get(j)] = used;
        }
        return take;
    }

    static boolean usable(int slot, int protectedSlot, Inventory inv) {
        if (slot == protectedSlot) return false;
        return slot < inv.items.size() || slot == OFFHAND_SLOT;
    }

    /** The inventory slot of the hand's item, which recipes must never consume. */
    public static int protectedSlot(Player player, net.minecraft.world.InteractionHand hand) {
        return hand == net.minecraft.world.InteractionHand.MAIN_HAND ? player.getInventory().selected : OFFHAND_SLOT;
    }

    private AuxInventory() {}
}
