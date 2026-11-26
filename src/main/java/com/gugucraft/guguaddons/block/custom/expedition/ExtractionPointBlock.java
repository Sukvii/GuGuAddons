package com.gugucraft.guguaddons.block.custom.expedition;

import com.gugucraft.guguaddons.dungeon.DungeonExtraction;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The block a player stands on to extract (D7). {@code open} shows whether the point currently accepts extraction;
 * keycard points are unlocked by using the extraction keycard on them.
 */
public class ExtractionPointBlock extends Block {
    public static final BooleanProperty OPEN = BooleanProperty.create("open");
    /** On while someone is channelling extraction on this point. */
    public static final BooleanProperty EXTRACTING = BooleanProperty.create("extracting");

    public ExtractionPointBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(OPEN, false).setValue(EXTRACTING, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(OPEN, EXTRACTING);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (level.isClientSide) {
            return ItemInteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer serverPlayer && DungeonExtraction.useKeycard(serverPlayer, pos, stack)) {
            return ItemInteractionResult.CONSUME;
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }
}
