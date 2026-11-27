package com.gugucraft.guguaddons.block.custom.expedition;

import java.util.Locale;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Decor slot in a room template: when the map is generated, a random piece of the theme's decor pool of this size
 * is placed here (or nothing, if the pool says so). The marker is the bottom centre of the piece; decor pieces are
 * built with their front facing north and turned so that the front faces {@link #FACING}.
 */
public class DecorMarkerBlock extends MarkerBlock {
    public enum Size implements StringRepresentable {
        SMALL(3),
        MEDIUM(5),
        LARGE(7);

        private final int footprint;

        Size(int footprint) {
            this.footprint = footprint;
        }

        /** Largest width and depth of a piece in this pool. */
        public int footprint() {
            return footprint;
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final EnumProperty<Size> SIZE = EnumProperty.create("size", Size.class);

    public DecorMarkerBlock(Properties properties) {
        super(Type.DECOR, properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(SIZE, Size.SMALL));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, SIZE);
    }

    /** The piece's front faces the builder who placed the marker. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    /** Creative builders cycle the size by using the marker. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hitResult) {
        if (!player.getAbilities().mayBuild) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            Size[] sizes = Size.values();
            Size next = sizes[(state.getValue(SIZE).ordinal() + 1) % sizes.length];
            level.setBlock(pos, state.setValue(SIZE, next), Block.UPDATE_CLIENTS);
            player.displayClientMessage(Component.translatable("message.guguaddons.expedition.decor_size",
                    Component.translatable("decor_size.guguaddons." + next.getSerializedName())), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }
}
