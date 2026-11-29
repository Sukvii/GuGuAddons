package com.gugucraft.guguaddons.dungeon.gen;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;

/**
 * Layouts of the runs in progress, by slot. Read by the chunk generator on worldgen threads. Not saved: after a
 * restart the dimension is wiped and every run settled.
 */
public final class ActiveLayouts {
    private static final Map<Integer, RunLayout> LAYOUTS = new ConcurrentHashMap<>();
    /** Slots in which chunks were generated while no layout was active (empty, for good) this session. */
    private static final Set<Integer> WITHOUT_LAYOUT = ConcurrentHashMap.newKeySet();

    private ActiveLayouts() {
    }

    public static void put(RunLayout layout) {
        LAYOUTS.put(layout.slot(), layout);
    }

    @Nullable
    public static RunLayout get(int slot) {
        return slot < 0 ? null : LAYOUTS.get(slot);
    }

    public static void remove(int slot) {
        LAYOUTS.remove(slot);
    }

    /** Called by the chunk generator for a chunk it had to leave empty. */
    public static void markGeneratedWithoutLayout(int slot) {
        if (slot >= 0) {
            WITHOUT_LAYOUT.add(slot);
        }
    }

    public static boolean generatedWithoutLayout(int slot) {
        return WITHOUT_LAYOUT.contains(slot);
    }

    public static void clear() {
        LAYOUTS.clear();
        WITHOUT_LAYOUT.clear();
    }
}
