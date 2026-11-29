package com.gugucraft.guguaddons.mixin.dungeon;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gugucraft.guguaddons.client.dungeon.DungeonClientState;

import net.minecraft.client.player.LocalPlayer;

/**
 * Overloaded players cannot sprint inside the expedition (D14). Sprinting is decided on the client; vanilla both
 * refuses to start and stops sprinting when this check fails (as with an empty hunger bar).
 */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerSprintMixin {
    @Inject(method = "hasEnoughFoodToStartSprinting", at = @At("HEAD"), cancellable = true)
    private void guguaddons$overloaded(CallbackInfoReturnable<Boolean> cir) {
        if (DungeonClientState.overloaded()) {
            cir.setReturnValue(false);
        }
    }
}
