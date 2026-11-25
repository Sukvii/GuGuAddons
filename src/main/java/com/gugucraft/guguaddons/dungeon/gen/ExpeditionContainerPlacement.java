package com.gugucraft.guguaddons.dungeon.gen;

import java.util.ArrayList;
import java.util.List;

import com.gugucraft.guguaddons.block.custom.expedition.ContainerMarkerBlock;
import com.gugucraft.guguaddons.block.entity.ExpeditionCrateBlockEntity;
import com.gugucraft.guguaddons.dungeon.RunParams;
import com.gugucraft.guguaddons.registry.ModBlocks;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/** Container and boss markers (D10, D11). */
final class ExpeditionContainerPlacement {
    private static final ContainerMarkerBlock.Kind[] KINDS = { ContainerMarkerBlock.Kind.SUPPLY,
            ContainerMarkerBlock.Kind.ARMORY, ContainerMarkerBlock.Kind.VALUABLES, ContainerMarkerBlock.Kind.SAFE };
    private static final ExpeditionCrateBlockEntity.Trap[] TRAPS = { ExpeditionCrateBlockEntity.Trap.EXPLOSION,
            ExpeditionCrateBlockEntity.Trap.MOBS, ExpeditionCrateBlockEntity.Trap.POISON };

    private ExpeditionContainerPlacement() {
    }

    static StructureTemplate.StructureBlockInfo resolve(RunLayout layout, RunLayout.Piece piece,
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
        ResourceLocation loot = layout.theme().containerLootPrefix().withSuffix("/" + kind.getSerializedName());
        var nbt = ExpeditionCrateBlockEntity.settings(layout.runId(), params.tier(), loot,
                (float) params.get(RunParams.REVEAL_TIME), random.nextLong(), trap);
        return new StructureTemplate.StructureBlockInfo(info.pos(), crate(kind).defaultBlockState(), nbt);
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
