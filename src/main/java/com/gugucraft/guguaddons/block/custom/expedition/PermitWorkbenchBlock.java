package com.gugucraft.guguaddons.block.custom.expedition;

import com.gugucraft.guguaddons.menu.PermitWorkbenchMenu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Applies modifiers to expedition permits (D12). */
public class PermitWorkbenchBlock extends Block {
    public PermitWorkbenchBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hitResult) {
        if (!level.isClientSide) {
            player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new PermitWorkbenchMenu(id, inventory,
                    ContainerLevelAccess.create(level, pos)), Component.translatable("block.guguaddons.permit_workbench")));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
