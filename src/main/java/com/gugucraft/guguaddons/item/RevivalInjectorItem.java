package com.gugucraft.guguaddons.item;

import java.util.List;

import com.gugucraft.guguaddons.dungeon.DungeonDowned;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/**
 * Revival injector (D15): held down while downed, it stands the player up after {@link #USE_TICKS}. Found only in
 * expedition containers and may be brought into later runs; one use per run. Carrying one also lets a player go down
 * instead of dying when no teammate is standing. The channel length is fixed here rather than a run parameter, since
 * the client runs the use animation by it.
 */
public class RevivalInjectorItem extends Item {
    public static final int USE_TICKS = 200;

    public RevivalInjectorItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return USE_TICKS;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!DungeonDowned.isDowned(player)) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable("message.guguaddons.expedition.injector.not_down")
                        .withStyle(ChatFormatting.YELLOW), true);
            }
            return InteractionResultHolder.fail(stack);
        }
        if (player instanceof ServerPlayer serverPlayer && !DungeonDowned.canSelfRescue(serverPlayer)) {
            return InteractionResultHolder.fail(stack);
        }
        if (!level.isClientSide) {
            level.playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_CHAIN.value(), SoundSource.PLAYERS,
                    0.8F, 1.4F);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (entity instanceof ServerPlayer player && DungeonDowned.selfRescue(player)) {
            stack.consume(1, player);
        }
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.guguaddons.revival_injector.use").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.guguaddons.revival_injector.solo").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.guguaddons.revival_injector.limit")
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
