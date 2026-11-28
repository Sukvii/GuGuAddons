package com.gugucraft.guguaddons.mixin.dungeon;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.gugucraft.guguaddons.compat.tconstruct.TinkersBridge;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.client.model.SkeletonModel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Skeletons hold a Tinkers' longbow (given to expedition mobs, see LauncherAttackGoal) the way they hold a bow:
 * the model only checks for {@code Items.BOW}, so it would show the melee arm swing instead of drawing.
 */
@Mixin(SkeletonModel.class)
public abstract class SkeletonModelMixin {
    @WrapOperation(method = { "prepareMobModel(Lnet/minecraft/world/entity/Mob;FFF)V",
            "setupAnim(Lnet/minecraft/world/entity/Mob;FFFFF)V" }, at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/world/item/Item;)Z"))
    private boolean guguaddons$tinkersBowIsBow(ItemStack stack, Item item, Operation<Boolean> original) {
        return original.call(stack, item)
                || (item == Items.BOW && TinkersBridge.launcher(stack) == TinkersBridge.Launcher.BOW);
    }
}
