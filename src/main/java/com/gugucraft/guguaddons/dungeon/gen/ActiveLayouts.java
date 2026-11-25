package com.gugucraft.guguaddons.dungeon.gen;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;

/**
 * Layouts of the runs in progress, by slot. Read by the chunk generator on worldgen threads. Not saved: after a
 * restart the dimension is wiped and every run settled.
 */
public final class ActiveLayouts {
    private static final Map<Integer, RunLayout> LAYOUTS = new ConcurrentHashMap<>();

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

    public static void clear() {
        LAYOUTS.clear();
    }
}
