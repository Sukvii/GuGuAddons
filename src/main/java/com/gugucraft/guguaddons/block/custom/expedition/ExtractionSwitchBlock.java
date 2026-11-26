package com.gugucraft.guguaddons.block.custom.expedition;

import com.gugucraft.guguaddons.dungeon.DungeonExtraction;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.BlockGetter;
import com.mojang.serialization.MapCodec;

/** Pulling it opens the switch-conditioned extraction points of the same room (D7). One-way. */
public class ExtractionSwitchBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<ExtractionSwitchBlock> CODEC = simpleCodec(ExtractionSwitchBlock::new);
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
    /** Wall box plus handle; the box sits on the side opposite to {@code facing}. */
    private static final VoxelShape SHAPE_NORTH = Block.box(3.0D, 2.0D, 9.0D, 13.0D, 14.0D, 16.0D);
    private static final VoxelShape SHAPE_SOUTH = Block.box(3.0D, 2.0D, 0.0D, 13.0D, 14.0D, 7.0D);
    private static final VoxelShape SHAPE_EAST = Block.box(0.0D, 2.0D, 3.0D, 7.0D, 14.0D, 13.0D);
    private static final VoxelShape SHAPE_WEST = Block.box(9.0D, 2.0D, 3.0D, 16.0D, 14.0D, 13.0D);

    public ExtractionSwitchBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(POWERED, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, POWERED);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case SOUTH -> SHAPE_SOUTH;
            case EAST -> SHAPE_EAST;
            case WEST -> SHAPE_WEST;
            default -> SHAPE_NORTH;
        };
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hitResult) {
        if (state.getValue(POWERED)) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
            if (DungeonExtraction.pullSwitch(serverPlayer, pos)) {
                level.setBlock(pos, state.setValue(POWERED, true), Block.UPDATE_ALL);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
