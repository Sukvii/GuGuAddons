package com.gugucraft.guguaddons.dungeon.gen;

import javax.annotation.Nullable;

import com.gugucraft.guguaddons.block.custom.expedition.MarkerBlock;
import com.gugucraft.guguaddons.registry.ModWorldgen;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * Replaces marker blocks while a run's templates are placed (D8). Created per piece with the run's layout; the
 * codec only exists for registration (a decoded processor has no layout and does nothing).
 */
public class MarkerProcessor extends StructureProcessor {
    public static final MapCodec<MarkerProcessor> CODEC = MapCodec.unit(() -> new MarkerProcessor(null, null,
            Rotation.NONE));

    @Nullable
    private final RunLayout layout;
    @Nullable
    private final RunLayout.Piece piece;
    /** Rotation of the template being placed (the piece's, or a decor piece's own). */
    private final Rotation rotation;

    public MarkerProcessor(@Nullable RunLayout layout, @Nullable RunLayout.Piece piece, Rotation rotation) {
        this.layout = layout;
        this.piece = piece;
        this.rotation = rotation;
    }

    @Nullable
    @Override
    public StructureTemplate.StructureBlockInfo processBlock(LevelReader level, BlockPos offset, BlockPos pos,
            StructureTemplate.StructureBlockInfo rawInfo, StructureTemplate.StructureBlockInfo info,
            StructurePlaceSettings settings) {
        if (layout == null || piece == null || !(info.state().getBlock() instanceof MarkerBlock marker)) {
            return info;
        }
        RandomSource random = RandomSource.create(layout.seed() ^ info.pos().asLong() * 31L);
        return MarkerContent.resolve(layout, piece, rotation, marker.type(), info, random);
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return ModWorldgen.MARKER_PROCESSOR.get();
    }
}
