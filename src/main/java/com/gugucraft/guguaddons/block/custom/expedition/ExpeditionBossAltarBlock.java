package com.gugucraft.guguaddons.block.custom.expedition;

import com.gugucraft.guguaddons.block.entity.ExpeditionBossAltarBlockEntity;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Where an objective room's boss appears once a player comes close (D10). */
public class ExpeditionBossAltarBlock extends BaseEntityBlock {
    public static final MapCodec<ExpeditionBossAltarBlock> CODEC = simpleCodec(ExpeditionBossAltarBlock::new);

    public ExpeditionBossAltarBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ExpeditionBossAltarBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
            BlockEntityType<T> type) {
        return level.isClientSide ? null : (lvl, pos, st, be) -> {
            if (be instanceof ExpeditionBossAltarBlockEntity altar) {
                altar.serverTick();
            }
        };
    }
}
