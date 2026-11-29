package com.gugucraft.guguaddons.dungeon.gen;

import java.util.ArrayList;
import java.util.List;

import com.gugucraft.guguaddons.block.custom.expedition.DecorMarkerBlock;
import com.gugucraft.guguaddons.dungeon.data.ExpeditionTheme;
import com.gugucraft.guguaddons.registry.ModBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * Fills the decor slots of a placed piece ({@link DecorMarkerBlock}) with pieces from the theme's decor pools.
 * Every chunk the piece overlaps works out the same choices from the run seed and the slot position, and stamps
 * the part of each decor piece inside the chunk, so pieces crossing chunk borders come out whole.
 */
public final class DecorPlacement {
    private DecorPlacement() {
    }

    public static void place(WorldGenLevel level, RunLayout layout, RunLayout.Piece piece, StructureTemplate template,
            BoundingBox chunkBox) {
        StructurePlaceSettings find = new StructurePlaceSettings().setRotation(piece.rotation());
        List<StructureTemplate.StructureBlockInfo> slots = template.filterBlocks(piece.zero(), find,
                ModBlocks.MARKER_DECOR.get());
        for (StructureTemplate.StructureBlockInfo slot : slots) {
            if (!(slot.state().getBlock() instanceof DecorMarkerBlock)) {
                continue;
            }
            DecorMarkerBlock.Size size = slot.state().getValue(DecorMarkerBlock.SIZE);
            Direction facing = piece.rotation().rotate(slot.state().getValue(DecorMarkerBlock.FACING));
            RandomSource random = RandomSource.create(layout.seed() ^ slot.pos().asLong() * 0x5DEECE66DL);
            ExpeditionTheme.DecorEntry entry = choose(layout.theme(), size, piece.ring(), random);
            if (entry == null || entry.template() == null) {
                continue;
            }
            StructureTemplate decor = layout.templates().get(entry.template());
            if (decor == null) {
                continue;
            }
            Rotation rotation = entry.randomRotation() ? Rotation.getRandom(random) : fromNorth(facing);
            Vec3i rotated = decor.getSize(rotation);
            BlockPos min = slot.pos().offset(-(rotated.getX() - 1) / 2, 0, -(rotated.getZ() - 1) / 2);
            BoundingBox box = BoundingBox.fromCorners(min, min.offset(rotated.getX() - 1, rotated.getY() - 1,
                    rotated.getZ() - 1));
            if (!box.intersects(chunkBox)) {
                continue;
            }
            BlockPos zero = decor.getZeroPositionWithTransform(min, Mirror.NONE, rotation);
            RandomSource placeRandom = RandomSource.create(layout.seed() ^ zero.asLong());
            StructurePlaceSettings settings = new StructurePlaceSettings()
                    .setRotation(rotation)
                    .setMirror(Mirror.NONE)
                    .setBoundingBox(chunkBox)
                    .setRandom(placeRandom)
                    .setKnownShape(true)
                    .setFinalizeEntities(true)
                    .addProcessor(new PaletteProcessor(layout, piece.ring()))
                    .addProcessor(new MarkerProcessor(layout, piece, rotation))
                    .addProcessor(RotationFixProcessor.INSTANCE);
            decor.placeInWorld(level, zero, zero, settings, placeRandom, Block.UPDATE_CLIENTS);
        }
    }

    private static ExpeditionTheme.DecorEntry choose(ExpeditionTheme theme, DecorMarkerBlock.Size size, int ring,
            RandomSource random) {
        List<ExpeditionTheme.DecorEntry> allowed = new ArrayList<>();
        for (ExpeditionTheme.DecorEntry entry : theme.decor().getOrDefault(size, List.of())) {
            if (entry.allows(ring)) {
                allowed.add(entry);
            }
        }
        return ExpeditionTheme.pick(allowed, ExpeditionTheme.DecorEntry::weight, random);
    }

    /** Decor pieces are built facing north; the rotation that turns their front to {@code facing}. */
    private static Rotation fromNorth(Direction facing) {
        return switch (facing) {
            case EAST -> Rotation.CLOCKWISE_90;
            case SOUTH -> Rotation.CLOCKWISE_180;
            case WEST -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
    }
}
