package com.gugucraft.guguaddons.dungeon.gen;

import java.util.List;

import com.gugucraft.guguaddons.dungeon.loot.LootMarks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

/**
 * Phase 1 stand-in for map generation: one closed box room with a few loot chests and an extraction pad, built
 * directly with block updates. Replaced by the room grid generator.
 */
final class TestRoomBuilder {
    private static final int HALF = 12;
    private static final int HEIGHT = 8;
    private static final List<String> CHEST_LOOT = List.of(
            "minecraft:chests/simple_dungeon",
            "minecraft:chests/abandoned_mineshaft",
            "minecraft:chests/village/village_weaponsmith",
            "minecraft:chests/ruined_portal");

    private TestRoomBuilder() {
    }

    static DungeonLayout build(ServerLevel level, BlockPos origin, int runId) {
        int flags = Block.UPDATE_CLIENTS;
        int floorY = origin.getY() - 1;
        int ceilingY = floorY + HEIGHT;
        BlockState floor = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
        BlockState wall = Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState();
        BlockState ceiling = Blocks.SMOOTH_STONE.defaultBlockState();
        BlockState lamp = Blocks.SEA_LANTERN.defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();

        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -HALF; dx <= HALF; dx++) {
            for (int dz = -HALF; dz <= HALF; dz++) {
                boolean edge = Math.abs(dx) == HALF || Math.abs(dz) == HALF;
                for (int y = floorY; y <= ceilingY; y++) {
                    pos.set(origin.getX() + dx, y, origin.getZ() + dz);
                    BlockState state;
                    if (y == floorY) {
                        state = floor;
                    } else if (y == ceilingY) {
                        state = (!edge && dx % 4 == 0 && dz % 4 == 0) ? lamp : ceiling;
                    } else {
                        state = edge ? wall : air;
                    }
                    level.setBlock(pos, state, flags);
                }
            }
        }

        // Extraction pad on the +X side.
        BlockPos pad = new BlockPos(origin.getX() + HALF - 3, floorY, origin.getZ());
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                boolean border = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                BlockState state = dx == 0 && dz == 0 ? Blocks.SEA_LANTERN.defaultBlockState()
                        : border ? Blocks.YELLOW_CONCRETE.defaultBlockState() : Blocks.LIME_CONCRETE.defaultBlockState();
                level.setBlock(pad.offset(dx, 0, dz), state, flags);
            }
        }

        // Loot chests along the -X wall, facing into the room.
        BlockState chest = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.EAST);
        for (int i = 0; i < CHEST_LOOT.size(); i++) {
            BlockPos chestPos = new BlockPos(origin.getX() - HALF + 1, origin.getY(), origin.getZ() - 6 + i * 4);
            level.setBlock(chestPos, chest, flags);
            fillChest(level, chestPos, CHEST_LOOT.get(i), runId);
        }

        return new DungeonLayout(origin, List.of(pad));
    }

    private static void fillChest(ServerLevel level, BlockPos pos, String lootTable, int runId) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (!(blockEntity instanceof Container container)) {
            return;
        }
        LootTable table = level.getServer().reloadableRegistries().getLootTable(
                ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.parse(lootTable)));
        LootParams params = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos))
                .create(LootContextParamSets.CHEST);
        table.fill(container, params, level.getRandom().nextLong());
        // The run is not registered yet, so the global loot modifier could not mark these.
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            LootMarks.mark(container.getItem(slot), runId);
        }
        container.setChanged();
    }
}
