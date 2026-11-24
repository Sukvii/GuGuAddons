package com.gugucraft.guguaddons.dungeon.gen;

import com.gugucraft.guguaddons.dungeon.RunParams;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** Entry point of map generation. Phase 1 builds a single test room; the room grid replaces it later. */
public final class DungeonLayouts {
    private DungeonLayouts() {
    }

    public static DungeonLayout generate(ServerLevel level, BlockPos origin, int runId, RunParams params) {
        return TestRoomBuilder.build(level, origin, runId);
    }
}
