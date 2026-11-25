package com.gugucraft.guguaddons.block.entity;

import com.gugucraft.guguaddons.dungeon.DungeonMobs;
import com.gugucraft.guguaddons.registry.ModBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Spawns the boss once, when a survival player comes within range. */
public class ExpeditionBossAltarBlockEntity extends BlockEntity {
    private static final double RANGE = 12.0D;
    private boolean spawned;

    public ExpeditionBossAltarBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.EXPEDITION_BOSS_ALTAR.get(), pos, state);
    }

    public void serverTick() {
        if (spawned || !(level instanceof ServerLevel serverLevel) || serverLevel.getGameTime() % 20L != 0L) {
            return;
        }
        boolean near = !serverLevel.getEntitiesOfClass(net.minecraft.world.entity.player.Player.class,
                new AABB(worldPosition).inflate(RANGE),
                player -> !player.isSpectator() && !player.isCreative()).isEmpty();
        if (!near) {
            return;
        }
        spawned = true;
        setChanged();
        Mob boss = DungeonMobs.spawnBoss(serverLevel, worldPosition);
        serverLevel.playSound(null, worldPosition, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 0.6F, 1.2F);
        serverLevel.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, worldPosition.getX() + 0.5D,
                worldPosition.getY() + 1.2D, worldPosition.getZ() + 0.5D, 40, 0.6D, 0.8D, 0.6D, 0.02D);
        if (boss == null) {
            return;
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        spawned = tag.getBoolean("Spawned");
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("Spawned", spawned);
    }
}
