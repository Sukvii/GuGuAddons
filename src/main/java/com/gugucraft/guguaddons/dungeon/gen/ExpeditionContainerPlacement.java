package com.gugucraft.guguaddons.dungeon.gen;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/** Container and boss markers. Phase 3 placeholder: empty barrels, no bosses. */
final class ExpeditionContainerPlacement {
    private ExpeditionContainerPlacement() {
    }

    static StructureTemplate.StructureBlockInfo resolve(RunLayout layout, RunLayout.Piece piece,
            StructureTemplate.StructureBlockInfo info, RandomSource random) {
        return new StructureTemplate.StructureBlockInfo(info.pos(), Blocks.BARREL.defaultBlockState(), null);
    }

    static StructureTemplate.StructureBlockInfo boss(RunLayout layout, RunLayout.Piece piece,
            StructureTemplate.StructureBlockInfo info) {
        return new StructureTemplate.StructureBlockInfo(info.pos(), Blocks.AIR.defaultBlockState(), null);
    }
}
