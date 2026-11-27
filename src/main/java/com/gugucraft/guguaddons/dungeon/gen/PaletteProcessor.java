package com.gugucraft.guguaddons.dungeon.gen;

import java.util.List;

import javax.annotation.Nullable;

import com.gugucraft.guguaddons.dungeon.data.ExpeditionTheme;
import com.gugucraft.guguaddons.registry.ModWorldgen;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * Turns the theme's placeholder blocks into real ones while a run's templates are placed (see
 * {@link ExpeditionTheme#palette()}). The pick depends only on the run seed and the block's world position, so a
 * template stamped chunk by chunk looks the same across chunk borders. Created per piece; the codec only exists
 * for registration.
 */
public class PaletteProcessor extends StructureProcessor {
    public static final MapCodec<PaletteProcessor> CODEC = MapCodec.unit(() -> new PaletteProcessor(null, 0));

    @Nullable
    private final RunLayout layout;
    private final int ring;

    public PaletteProcessor(@Nullable RunLayout layout, int ring) {
        this.layout = layout;
        this.ring = ring;
    }

    @Nullable
    @Override
    public StructureTemplate.StructureBlockInfo processBlock(LevelReader level, BlockPos offset, BlockPos pos,
            StructureTemplate.StructureBlockInfo rawInfo, StructureTemplate.StructureBlockInfo info,
            StructurePlaceSettings settings) {
        if (layout == null) {
            return info;
        }
        ExpeditionTheme.PaletteRule rule = layout.theme().palette().get(info.state().getBlock());
        if (rule == null) {
            return info;
        }
        List<ExpeditionTheme.WeightedBlock> outputs = rule.outputFor(ring);
        RandomSource random = RandomSource.create(layout.seed() ^ info.pos().asLong() * 0x9E3779B97F4A7C15L);
        ExpeditionTheme.WeightedBlock pick = ExpeditionTheme.pick(outputs, ExpeditionTheme.WeightedBlock::weight,
                random);
        if (pick == null || pick.block() == info.state().getBlock()) {
            return info;
        }
        return new StructureTemplate.StructureBlockInfo(info.pos(), copyProperties(info.state(),
                pick.block().defaultBlockState()), null);
    }

    /** Keeps whatever properties the two states share (facing, half, axis, waterlogged...). */
    private static BlockState copyProperties(BlockState from, BlockState to) {
        BlockState result = to;
        for (Property<?> property : from.getProperties()) {
            if (result.hasProperty(property)) {
                result = copy(from, result, property);
            }
        }
        return result;
    }

    private static <T extends Comparable<T>> BlockState copy(BlockState from, BlockState to, Property<T> property) {
        return to.setValue(property, from.getValue(property));
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return ModWorldgen.PALETTE_PROCESSOR.get();
    }
}
