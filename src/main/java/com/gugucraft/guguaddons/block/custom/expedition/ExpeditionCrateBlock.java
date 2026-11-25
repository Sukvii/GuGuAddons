package com.gugucraft.guguaddons.block.custom.expedition;

import com.gugucraft.guguaddons.block.entity.ExpeditionCrateBlockEntity;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * An expedition container (D11): supply crate, armory crate, valuables case or safe. Its loot is rolled on first
 * opening and revealed item by item while someone has it open.
 */
public class ExpeditionCrateBlock extends BaseEntityBlock {
    private final ContainerMarkerBlock.Kind kind;
    private final MapCodec<ExpeditionCrateBlock> codec;

    public ExpeditionCrateBlock(ContainerMarkerBlock.Kind kind, Properties properties) {
        super(properties);
        this.kind = kind;
        this.codec = simpleCodec(p -> new ExpeditionCrateBlock(kind, p));
    }

    public ContainerMarkerBlock.Kind kind() {
        return kind;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return codec;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ExpeditionCrateBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
            BlockEntityType<T> type) {
        return level.isClientSide ? null : (lvl, pos, st, be) -> {
            if (be instanceof ExpeditionCrateBlockEntity crate) {
                crate.serverTick();
            }
        };
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hitResult) {
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof ExpeditionCrateBlockEntity crate) {
            crate.open(serverPlayer);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
