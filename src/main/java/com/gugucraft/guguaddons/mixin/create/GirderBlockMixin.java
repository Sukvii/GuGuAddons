package com.gugucraft.guguaddons.mixin.create;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.simibubi.create.content.decoration.girder.GirderBlock;

import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Fixes Create's girder rotation (6.0.10): on a quarter turn it copies Z into X and keeps Z instead of swapping
 * them, so a girder running along X loses its arms and one running along Z gets a cross. Every rotated expedition
 * room and east-west tunnel showed broken girder runs; schematics and Bits 'n' Bobs' weathered girders (a
 * subclass) get the same fix.
 */
@Mixin(GirderBlock.class)
public abstract class GirderBlockMixin {
    @Inject(method = "rotate", at = @At("RETURN"), cancellable = true)
    private void guguaddons$swapArms(BlockState state, Rotation rotation, CallbackInfoReturnable<BlockState> cir) {
        if (rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90) {
            cir.setReturnValue(cir.getReturnValue()
                    .setValue(GirderBlock.X, state.getValue(GirderBlock.Z))
                    .setValue(GirderBlock.Z, state.getValue(GirderBlock.X)));
        }
    }
}
