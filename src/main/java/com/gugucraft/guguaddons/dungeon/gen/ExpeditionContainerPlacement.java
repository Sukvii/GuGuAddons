package com.gugucraft.guguaddons.dungeon.gen;

import java.util.ArrayList;
import java.util.List;

import com.gugucraft.guguaddons.block.custom.expedition.ContainerMarkerBlock;
import com.gugucraft.guguaddons.block.custom.expedition.ExpeditionCrateBlock;
import com.gugucraft.guguaddons.block.entity.ExpeditionCrateBlockEntity;
import com.gugucraft.guguaddons.dungeon.RunParams;
import com.gugucraft.guguaddons.dungeon.loot.ExpeditionLoot;
import com.gugucraft.guguaddons.registry.ModBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/** Container and boss markers (D10, D11). */
final class ExpeditionContainerPlacement {
    private static final ContainerMarkerBlock.Kind[] KINDS = { ContainerMarkerBlock.Kind.SUPPLY,
            ContainerMarkerBlock.Kind.ARMORY, ContainerMarkerBlock.Kind.VALUABLES, ContainerMarkerBlock.Kind.SAFE };
    private static final ExpeditionCrateBlockEntity.Trap[] TRAPS = { ExpeditionCrateBlockEntity.Trap.EXPLOSION,
            ExpeditionCrateBlockEntity.Trap.MOBS, ExpeditionCrateBlockEntity.Trap.POISON };

    private ExpeditionContainerPlacement() {
    }

    static StructureTemplate.StructureBlockInfo resolve(RunLayout layout, RunLayout.Piece piece, Rotation rotation,
            StructureTemplate.StructureBlockInfo info, RandomSource random) {
        RunParams params = layout.params();
        if (random.nextDouble() >= params.get(RunParams.CONTAINER_CHANCE)) {
            return new StructureTemplate.StructureBlockInfo(info.pos(), Blocks.AIR.defaultBlockState(), null);
        }
        ContainerMarkerBlock.Kind kind = info.state().hasProperty(ContainerMarkerBlock.KIND)
                ? info.state().getValue(ContainerMarkerBlock.KIND) : ContainerMarkerBlock.Kind.RANDOM;
        if (kind == ContainerMarkerBlock.Kind.RANDOM) {
            kind = pickKind(params, piece.ring(), random);
        }
        ExpeditionCrateBlockEntity.Trap trap = random.nextDouble() < params.trapChance(piece.ring())
                ? TRAPS[random.nextInt(TRAPS.length)] : ExpeditionCrateBlockEntity.Trap.NONE;
        ResourceLocation loot = loot(layout, piece, kind);
        var nbt = ExpeditionCrateBlockEntity.settings(layout.runId(), params.tier(), loot,
                (float) params.get(RunParams.REVEAL_TIME), random.nextLong(), trap);
        BlockState state = crate(kind).defaultBlockState().setValue(ExpeditionCrateBlock.FACING,
                templateFacing(rotation, facingCenter(piece, info.pos(), random)));
        return new StructureTemplate.StructureBlockInfo(info.pos(), state, nbt);
    }

    /**
     * The container's loot table. Valuables boxes take the table of their room's valuables category (D20) when
     * the pack has one, so a room mostly yields its own kind of valuables.
     */
    private static ResourceLocation loot(RunLayout layout, RunLayout.Piece piece, ContainerMarkerBlock.Kind kind) {
        ResourceLocation table = layout.theme().containerLootPrefix().withSuffix("/" + kind.getSerializedName());
        if (kind == ContainerMarkerBlock.Kind.VALUABLES && !piece.valuables().isEmpty()) {
            ResourceLocation category = table.withSuffix("/" + piece.valuables());
            if (ExpeditionLoot.exists(category, layout.params().tier())) {
                return category;
            }
        }
        return table;
    }

    /** The horizontal direction from {@code pos} towards the middle of its room. */
    private static Direction facingCenter(RunLayout.Piece piece, BlockPos pos, RandomSource random) {
        BlockPos center = piece.box().getCenter();
        int dx = center.getX() - pos.getX();
        int dz = center.getZ() - pos.getZ();
        if (dx == 0 && dz == 0) {
            return Direction.Plane.HORIZONTAL.getRandomDirection(random);
        }
        if (Math.abs(dx) >= Math.abs(dz)) {
            return dx > 0 ? Direction.EAST : Direction.WEST;
        }
        return dz > 0 ? Direction.SOUTH : Direction.NORTH;
    }

    /** Template placement rotates states after processing; undo that so {@code world} is the final facing. */
    private static Direction templateFacing(Rotation rotation, Direction world) {
        Rotation inverse = switch (rotation) {
            case CLOCKWISE_90 -> Rotation.COUNTERCLOCKWISE_90;
            case COUNTERCLOCKWISE_90 -> Rotation.CLOCKWISE_90;
            default -> rotation;
        };
        return inverse.rotate(world);
    }

    static StructureTemplate.StructureBlockInfo boss(RunLayout layout, RunLayout.Piece piece,
            StructureTemplate.StructureBlockInfo info) {
        return new StructureTemplate.StructureBlockInfo(info.pos(),
                ModBlocks.EXPEDITION_BOSS_ALTAR.get().defaultBlockState(), null);
    }

    private static ContainerMarkerBlock.Kind pickKind(RunParams params, int ring, RandomSource random) {
        List<ContainerMarkerBlock.Kind> kinds = new ArrayList<>(List.of(KINDS));
        double total = 0.0D;
        for (ContainerMarkerBlock.Kind kind : kinds) {
            total += Math.max(0.0D, params.containerWeight(ring, kind.getSerializedName()));
        }
        if (total <= 0.0D) {
            return ContainerMarkerBlock.Kind.SUPPLY;
        }
        double roll = random.nextDouble() * total;
        for (ContainerMarkerBlock.Kind kind : kinds) {
            roll -= Math.max(0.0D, params.containerWeight(ring, kind.getSerializedName()));
            if (roll < 0.0D) {
                return kind;
            }
        }
        return ContainerMarkerBlock.Kind.SUPPLY;
    }

    private static Block crate(ContainerMarkerBlock.Kind kind) {
        return switch (kind) {
            case ARMORY -> ModBlocks.EXPEDITION_CRATE_ARMORY.get();
            case VALUABLES -> ModBlocks.EXPEDITION_CRATE_VALUABLES.get();
            case SAFE -> ModBlocks.EXPEDITION_SAFE.get();
            default -> ModBlocks.EXPEDITION_CRATE_SUPPLY.get();
        };
    }
}
