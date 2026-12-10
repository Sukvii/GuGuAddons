package com.gugucraft.guguaddons.mixin.ftbquests;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.gugucraft.guguaddons.stats.CurrencyLog;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import dev.ftb.mods.ftbquests.quest.Chapter;
import dev.ftb.mods.ftbquests.quest.reward.ItemReward;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Coins handed out by quest item rewards go into the currency log (D17); the farm market is the "shop" chapter. */
@Mixin(value = ItemReward.class, remap = false)
public abstract class ItemRewardMixin {
    private static final String FARM_MARKET_CHAPTER = "shop.snbt";

    @WrapOperation(method = "claim", at = @At(value = "INVOKE",
            target = "Ldev/architectury/hooks/item/ItemStackHooks;giveItem(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/item/ItemStack;)V"))
    private void guguaddons$logCoins(ServerPlayer player, ItemStack stack, Operation<Void> original) {
        // Valued before giving: the stack is emptied once it lands in the inventory.
        long value = CurrencyLog.coinValue(stack);
        original.call(player, stack);
        if (value > 0L) {
            Chapter chapter = ((ItemReward) (Object) this).getQuestChapter();
            boolean farmMarket = chapter != null && chapter.getPath()
                    .map(path -> FARM_MARKET_CHAPTER.equals(path.getFileName().toString())).orElse(false);
            CurrencyLog.record(player, farmMarket ? CurrencyLog.FARM_MARKET : CurrencyLog.QUEST_REWARD, value);
        }
    }
}
