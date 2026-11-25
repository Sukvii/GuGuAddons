package com.gugucraft.guguaddons.mixin.ftbquests;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gugucraft.guguaddons.dungeon.loot.LootMarks;

import dev.ftb.mods.ftbquests.quest.task.ItemTask;
import net.minecraft.world.item.ItemStack;

/** Expedition loot that has not been extracted yet never counts for item tasks (D1). */
@Mixin(value = ItemTask.class, remap = false)
public abstract class ItemTaskMixin {

    @Inject(method = "test", at = @At("HEAD"), cancellable = true)
    private void guguaddons$rejectUnextractedLoot(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (LootMarks.isMarked(stack)) {
            cir.setReturnValue(false);
        }
    }
}
