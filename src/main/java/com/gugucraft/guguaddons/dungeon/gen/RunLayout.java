package com.gugucraft.guguaddons.dungeon.gen;

import java.util.List;
import java.util.Map;

import com.gugucraft.guguaddons.dungeon.ExtractionPoint;
import com.gugucraft.guguaddons.dungeon.RunParams;
import com.gugucraft.guguaddons.dungeon.data.ExpeditionTheme;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * The generated map of one run. Built once when the run starts; the chunk generator stamps it into chunks as they
 * are generated (see {@link ExpeditionChunkGenerator}).
 */
public record RunLayout(
        int runId,
        int slot,
        long seed,
        ExpeditionTheme theme,
        RunParams params,
        BlockPos spawn,
        List<Piece> pieces,
        List<BoundingBox> seals,
        List<ExtractionPoint> extractionPoints,
        List<BlockState> ores,
        Map<ResourceLocation, StructureTemplate> templates) {

    /** Ring of the piece containing the position (0 start .. 3 outer), or -1 outside the map. */
    public int ringAt(BlockPos pos) {
        for (Piece piece : pieces) {
            if (piece.box().isInside(pos)) {
                return piece.ring();
            }
        }
        return -1;
    }

    public enum Kind {
        START,
        ROOM,
        EXTRACTION,
        OBJECTIVE,
        TUNNEL
    }

    /**
     * One placed template.
     *
     * @param zero  template origin to place at (already adjusted for the rotation)
     * @param box   world area the piece covers
     * @param ring  0 start, 1 inner, 2 middle, 3 outer
     * @param valuables valuables category of the room (D20, {@link ExpeditionTheme.RoomEntry#valuables()}), empty
     *                  for none
     */
    public record Piece(ResourceLocation template, BlockPos zero, Rotation rotation, BoundingBox box, int ring,
            Kind kind, String valuables) {
    }
}
