package com.gugucraft.guguaddons.mixin;

import com.gugucraft.guguaddons.block.entity.QuestInterfaceBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
public abstract class QuestStructureChangeMixin {
    // BreakEvent fires before removal. Observe committed state changes instead,
    // including explosions, piston moves and non-player placements.
    @Inject(method = "onBlockStateChange", at = @At("TAIL"))
    private void guguaddons$invalidateTerminal(BlockPos pos, BlockState before, BlockState after, CallbackInfo ci) {
        if (before != after) {
            QuestInterfaceBlockEntity.markStructureDirtyAround((ServerLevel) (Object) this, pos);
        }
    }
}
