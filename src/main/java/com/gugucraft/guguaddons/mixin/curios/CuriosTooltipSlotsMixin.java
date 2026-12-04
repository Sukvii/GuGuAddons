package com.gugucraft.guguaddons.mixin.curios;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gugucraft.guguaddons.compat.curios.SafePocketSlot;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Keeps the expedition safe pocket out of Curios' "Slot:" item tooltip. The pocket takes almost any single item,
 * so Curios would list it on every item, in and out of the dungeon. Only the tooltip list changes; placing items in
 * the pocket still goes through the slot validator.
 */
@Pseudo
@Mixin(targets = "top.theillusivec4.curios.client.ClientEventHandler", remap = false)
public abstract class CuriosTooltipSlotsMixin {
    @Inject(method = "getItemStackSlots(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;)Ljava/util/List;",
            at = @At("RETURN"))
    private static void guguaddons$hideSafePocket(ItemStack stack, Player player,
            CallbackInfoReturnable<List<String>> cir) {
        // Curios returns a fresh ArrayList here.
        cir.getReturnValue().remove(SafePocketSlot.SLOT);
    }
}
