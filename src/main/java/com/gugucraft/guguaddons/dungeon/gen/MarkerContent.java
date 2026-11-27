package com.gugucraft.guguaddons.dungeon.gen;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import com.gugucraft.guguaddons.block.custom.expedition.ExtractionPointBlock;
import com.gugucraft.guguaddons.block.custom.expedition.MarkerBlock;
import com.gugucraft.guguaddons.dungeon.ExtractionPoint;
import com.gugucraft.guguaddons.dungeon.RunParams;
import com.gugucraft.guguaddons.dungeon.data.ExpeditionTheme;
import com.gugucraft.guguaddons.dungeon.loot.ExpeditionLoot;
import com.gugucraft.guguaddons.registry.ModBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/** What each marker turns into when a run's map is placed. */
public final class MarkerContent {
    private MarkerContent() {
    }

    @Nullable
    public static StructureTemplate.StructureBlockInfo resolve(RunLayout layout, RunLayout.Piece piece,
            Rotation rotation, MarkerBlock.Type type, StructureTemplate.StructureBlockInfo info, RandomSource random) {
        BlockPos pos = info.pos();
        RunParams params = layout.params();
        return switch (type) {
            case ORE -> {
                if (!layout.ores().isEmpty() && random.nextDouble() < params.get(RunParams.ORE_CHANCE)) {
                    yield new StructureTemplate.StructureBlockInfo(pos,
                            layout.ores().get(random.nextInt(layout.ores().size())), null);
                }
                yield new StructureTemplate.StructureBlockInfo(pos, layout.theme().oreFiller(), null);
            }
            case EXTRACTION -> {
                boolean open = false;
                for (ExtractionPoint point : layout.extractionPoints()) {
                    if (point.pos().equals(pos)) {
                        open = point.condition() == ExtractionPoint.Condition.NONE;
                    }
                }
                yield new StructureTemplate.StructureBlockInfo(pos,
                        ModBlocks.EXTRACTION_POINT.get().defaultBlockState().setValue(ExtractionPointBlock.OPEN, open),
                        null);
            }
            case SPAWNER -> spawner(layout, piece, pos);
            case VAULT -> vault(layout, pos);
            case CONTAINER -> ExpeditionContainerPlacement.resolve(layout, piece, rotation, info, random);
            case BOSS -> ExpeditionContainerPlacement.boss(layout, piece, info);
            // The slot's piece is stamped separately (DecorPlacement); the marker itself leaves nothing.
            case DECOR -> new StructureTemplate.StructureBlockInfo(pos, Blocks.AIR.defaultBlockState(), null);
        };
    }

    /** Mobs of the theme allowed in the given ring at the run's tier. */
    public static List<ExpeditionTheme.MobEntry> mobsFor(RunLayout layout, int ring) {
        List<ExpeditionTheme.MobEntry> mobs = new ArrayList<>();
        for (ExpeditionTheme.MobEntry mob : layout.theme().mobs()) {
            if (mob.minRing() <= Math.max(1, ring) && mob.minTier() <= layout.params().tier()
                    && BuiltInRegistries.ENTITY_TYPE.containsKey(mob.entity())) {
                mobs.add(mob);
            }
        }
        return mobs;
    }

    /** A vanilla trial spawner set up with the theme's mobs; it fires once per run (D10). */
    private static StructureTemplate.StructureBlockInfo spawner(RunLayout layout, RunLayout.Piece piece, BlockPos pos) {
        ExpeditionTheme theme = layout.theme();
        ListTag potentials = new ListTag();
        for (ExpeditionTheme.MobEntry mob : mobsFor(layout, piece.ring())) {
            CompoundTag entity = new CompoundTag();
            entity.putString("id", mob.entity().toString());
            CompoundTag data = new CompoundTag();
            data.put("entity", entity);
            CompoundTag weighted = new CompoundTag();
            weighted.put("data", data);
            weighted.putInt("weight", Math.max(1, mob.weight()));
            potentials.add(weighted);
        }
        if (potentials.isEmpty()) {
            return new StructureTemplate.StructureBlockInfo(pos, Blocks.AIR.defaultBlockState(), null);
        }
        CompoundTag config = new CompoundTag();
        config.putInt("spawn_range", 4);
        config.putFloat("total_mobs", theme.spawnerTotalMobs());
        config.putFloat("simultaneous_mobs", theme.spawnerSimultaneousMobs());
        config.putFloat("total_mobs_added_per_player", 2.0F);
        config.putFloat("simultaneous_mobs_added_per_player", 1.0F);
        config.putInt("ticks_between_spawn", 40);
        config.put("spawn_potentials", potentials);
        ListTag rewards = new ListTag();
        CompoundTag reward = new CompoundTag();
        reward.putString("data", ExpeditionLoot.tiered(theme.spawnerReward(), layout.params().tier()).toString());
        reward.putInt("weight", 1);
        rewards.add(reward);
        config.put("loot_tables_to_eject", rewards);

        CompoundTag nbt = new CompoundTag();
        nbt.put("normal_config", config);
        nbt.put("ominous_config", config.copy());
        nbt.putInt("required_player_range", 12);
        // Longer than any run: each spawner fires once.
        nbt.putInt("target_cooldown_length", 20 * 60 * 120);
        return new StructureTemplate.StructureBlockInfo(pos, Blocks.TRIAL_SPAWNER.defaultBlockState(), nbt);
    }

    /** A vanilla vault opened with the theme's key (D11 "上锁的宝库"; one opening per player). */
    private static StructureTemplate.StructureBlockInfo vault(RunLayout layout, BlockPos pos) {
        ExpeditionTheme theme = layout.theme();
        CompoundTag key = new CompoundTag();
        key.putString("id", theme.vaultKey().toString());
        key.putInt("count", 1);
        CompoundTag config = new CompoundTag();
        config.putString("loot_table", ExpeditionLoot.tiered(theme.vaultLoot(), layout.params().tier()).toString());
        config.put("key_item", key);
        config.putDouble("activation_range", 4.0D);
        config.putDouble("deactivation_range", 4.5D);
        CompoundTag nbt = new CompoundTag();
        nbt.put("config", config);
        BlockState state = Blocks.VAULT.defaultBlockState();
        return new StructureTemplate.StructureBlockInfo(pos, state, nbt);
    }
}
