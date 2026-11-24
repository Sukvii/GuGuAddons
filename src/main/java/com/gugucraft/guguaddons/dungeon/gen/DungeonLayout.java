package com.gugucraft.guguaddons.dungeon.gen;

import java.util.List;

import net.minecraft.core.BlockPos;

/**
 * The result of generating a run's map.
 *
 * @param spawn            where players arrive (feet position)
 * @param extractionPoints pad centres (players stand on top of them)
 */
public record DungeonLayout(BlockPos spawn, List<BlockPos> extractionPoints) {
}
