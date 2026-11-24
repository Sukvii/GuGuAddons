package com.gugucraft.guguaddons.dungeon.loot;

import com.gugucraft.guguaddons.registry.ModDataComponents;

import net.minecraft.world.item.ItemStack;

/** Helpers for the "not yet extracted" loot mark ({@link ModDataComponents#DUNGEON_LOOT}). */
public final class LootMarks {
    private LootMarks() {
    }

    public static boolean isMarked(ItemStack stack) {
        return !stack.isEmpty() && stack.has(ModDataComponents.DUNGEON_LOOT.get());
    }

    /** The run id stored in the mark, or 0. */
    public static int runOf(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        Integer runId = stack.get(ModDataComponents.DUNGEON_LOOT.get());
        return runId == null ? 0 : runId;
    }

    /** True if the stack is loot of the given run. Marks of other (finished) runs do not count. */
    public static boolean isLootOf(ItemStack stack, int runId) {
        return runId > 0 && runOf(stack) == runId;
    }

    public static void mark(ItemStack stack, int runId) {
        if (!stack.isEmpty() && runId > 0) {
            stack.set(ModDataComponents.DUNGEON_LOOT.get(), runId);
        }
    }

    /** Removes the mark. Returns true if there was one. */
    public static boolean clear(ItemStack stack) {
        if (isMarked(stack)) {
            stack.remove(ModDataComponents.DUNGEON_LOOT.get());
            return true;
        }
        return false;
    }
}
