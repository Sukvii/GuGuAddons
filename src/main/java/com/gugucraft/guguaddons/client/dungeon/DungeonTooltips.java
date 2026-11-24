package com.gugucraft.guguaddons.client.dungeon;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.dungeon.loot.LootMarks;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** Shows the "not yet extracted" line on run loot. */
@EventBusSubscriber(modid = GuGuAddons.MODID, value = Dist.CLIENT)
public final class DungeonTooltips {
    private DungeonTooltips() {
    }

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        if (LootMarks.isMarked(event.getItemStack())) {
            event.getToolTip().add(Math.min(1, event.getToolTip().size()), Component.translatable("tooltip.guguaddons.expedition_loot")
                    .withStyle(ChatFormatting.RED));
        }
    }
}
