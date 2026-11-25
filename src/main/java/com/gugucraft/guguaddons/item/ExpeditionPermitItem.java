package com.gugucraft.guguaddons.item;

import java.util.List;

import com.gugucraft.guguaddons.dungeon.permit.ExpeditionModifier;
import com.gugucraft.guguaddons.dungeon.permit.ExpeditionModifiers;
import com.gugucraft.guguaddons.registry.ModDataComponents;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * Expedition entry permit (D5): consumed by the expedition gate; its tier sets the run's tier, its modifiers
 * (applied at the permit workbench, D12) adjust the run's parameters.
 */
public class ExpeditionPermitItem extends Item {
    private final int tier;

    public ExpeditionPermitItem(int tier, Properties properties) {
        super(properties);
        this.tier = tier;
    }

    public int tier() {
        return tier;
    }

    public static List<ResourceLocation> modifiers(ItemStack stack) {
        return stack.getOrDefault(ModDataComponents.PERMIT_MODIFIERS.get(), List.of());
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return !modifiers(stack).isEmpty();
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.guguaddons.expedition_permit.tier", tier)
                .withStyle(ChatFormatting.GOLD));
        List<ResourceLocation> applied = modifiers(stack);
        for (ResourceLocation id : applied) {
            ExpeditionModifier.Summary modifier = ExpeditionModifiers.summary(id);
            boolean good = modifier == null || modifier.cost() > 0;
            tooltip.add(Component.literal(good ? " + " : " - ")
                    .append(Component.translatable(ExpeditionModifierNames.nameKey(id)))
                    .withStyle(good ? ChatFormatting.GREEN : ChatFormatting.RED));
        }
        if (applied.isEmpty()) {
            tooltip.add(Component.translatable("tooltip.guguaddons.expedition_permit.no_modifiers")
                    .withStyle(ChatFormatting.GRAY));
        }
    }
}
