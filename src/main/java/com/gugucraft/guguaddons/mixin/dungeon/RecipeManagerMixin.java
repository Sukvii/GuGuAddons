package com.gugucraft.guguaddons.mixin.dungeon;

import java.util.List;
import java.util.Optional;

import javax.annotation.Nullable;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gugucraft.guguaddons.dungeon.DungeonDimension;

import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/**
 * No crafting inside the expedition dimension (D1): crafting recipe lookups made with the dungeon level find
 * nothing. This covers the 2x2 inventory grid, crafting tables and modded crafting that looks recipes up the same
 * way (backpack crafting upgrade, Tinkers' crafting station).
 */
@Mixin(RecipeManager.class)
public abstract class RecipeManagerMixin {

    @Inject(method = "getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/crafting/RecipeHolder;)Ljava/util/Optional;",
            at = @At("HEAD"), cancellable = true)
    private void guguaddons$noExpeditionCrafting(RecipeType<?> type, RecipeInput input, Level level,
            @Nullable RecipeHolder<?> lastRecipe, CallbackInfoReturnable<Optional<?>> cir) {
        if (type == RecipeType.CRAFTING && DungeonDimension.is(level)) {
            cir.setReturnValue(Optional.empty());
        }
    }

    @Inject(method = "getRecipesFor", at = @At("HEAD"), cancellable = true)
    private void guguaddons$noExpeditionCraftingList(RecipeType<?> type, RecipeInput input, Level level,
            CallbackInfoReturnable<List<?>> cir) {
        if (type == RecipeType.CRAFTING && DungeonDimension.is(level)) {
            cir.setReturnValue(List.of());
        }
    }
}
