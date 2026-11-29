package com.gugucraft.guguaddons.dungeon;

import javax.annotation.Nullable;

import com.gugucraft.guguaddons.GuGuAddons;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorStandItem;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.EndCrystalItem;
import net.minecraft.world.item.HangingEntityItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MinecartItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.EntityMobGriefingEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.BonemealEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;

/**
 * Rules inside the expedition dimension (D2, D9): no player damage to players, only expedition ores can be broken
 * (with a Tinkers' tool), only light sources can be placed, no terrain changes by tools, explosions or mobs, and
 * no entity-placing items or wrenches. Creative-mode operators are exempt so rooms can be edited and inspected.
 * Crafting is blocked in {@code RecipeManagerMixin}; teleports in {@link DungeonEvents}.
 */
@EventBusSubscriber(modid = GuGuAddons.MODID)
public final class DungeonRules {
    private DungeonRules() {
    }

    private static boolean inDungeon(@Nullable LevelAccessor level) {
        return level instanceof Level real && DungeonDimension.is(real);
    }

    /** Creative operators may edit the dungeon. */
    static boolean exempt(@Nullable Entity entity) {
        return entity instanceof Player player && player.isCreative() && player.hasPermissions(2);
    }

    private static void deny(Player player, String key) {
        if (!player.level().isClientSide) {
            player.displayClientMessage(Component.translatable(key).withStyle(ChatFormatting.RED), true);
        }
    }

    /* ---------------------------------------------------------------- combat */

    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof Player victim) || !inDungeon(victim.level())) {
            return;
        }
        if (event.getSource().getEntity() instanceof Player attacker && attacker != victim) {
            event.setCanceled(true);
        }
    }

    /* ---------------------------------------------------------------- blocks */

    private static boolean canBreak(Player player, BlockState state) {
        return state.is(DungeonTags.BREAKABLE) && player.getMainHandItem().is(DungeonTags.TINKERS_MODIFIABLE);
    }

    @SubscribeEvent
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        Player player = event.getEntity();
        if (inDungeon(player.level()) && !exempt(player) && !canBreak(player, event.getState())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        Player player = event.getPlayer();
        if (inDungeon(event.getLevel()) && !exempt(player) && !canBreak(player, event.getState())) {
            event.setCanceled(true);
            deny(player, "message.guguaddons.expedition.rule.break");
        }
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!inDungeon(event.getLevel()) || exempt(event.getEntity())) {
            return;
        }
        if (!event.getPlacedBlock().is(DungeonTags.PLACEABLE)) {
            event.setCanceled(true);
            if (event.getEntity() instanceof Player player) {
                deny(player, "message.guguaddons.expedition.rule.place");
            }
        }
    }

    @SubscribeEvent
    public static void onToolModification(BlockEvent.BlockToolModificationEvent event) {
        if (inDungeon(event.getLevel()) && !exempt(event.getPlayer())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onFarmlandTrample(BlockEvent.FarmlandTrampleEvent event) {
        if (inDungeon(event.getLevel())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (inDungeon(event.getLevel())) {
            event.getAffectedBlocks().clear();
        }
    }

    @SubscribeEvent
    public static void onMobGriefing(EntityMobGriefingEvent event) {
        if (inDungeon(event.getEntity().level())) {
            event.setCanGrief(false);
        }
    }

    @SubscribeEvent
    public static void onBonemeal(BonemealEvent event) {
        if (inDungeon(event.getLevel()) && !exempt(event.getPlayer())) {
            event.setCanceled(true);
        }
    }

    /* ---------------------------------------------------------------- items */

    /** Items that create entities or move fluids. */
    public static boolean isRestrictedItem(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        if (stack.is(DungeonTags.UNUSABLE)) {
            return true;
        }
        Item item = stack.getItem();
        return item instanceof BucketItem || item instanceof HangingEntityItem || item instanceof ArmorStandItem
                || item instanceof BoatItem || item instanceof MinecartItem || item instanceof SpawnEggItem
                || item instanceof EndCrystalItem;
    }

    /**
     * Wrenches are not used on blocks at all. Create's wrench turns and dismantles blocks, and some of it never asks
     * the break rules: sneak-wrenching a block in {@code create:wrench_pickup} (Create's bars, industrial iron,
     * redstone lamps...) puts the drops into the inventory first, and NeoForge only rolls the block back afterwards,
     * which duplicated the block. Runs first so Create's handler for other mods' wrenches never sees the click.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onWrenchBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (inDungeon(player.level()) && !exempt(player) && event.getItemStack().is(Tags.Items.TOOLS_WRENCH)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            deny(player, "message.guguaddons.expedition.rule.item");
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (inDungeon(player.level()) && !exempt(player) && isRestrictedItem(event.getItemStack())) {
            event.setUseItem(TriState.FALSE);
            deny(player, "message.guguaddons.expedition.rule.item");
        }
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        if (inDungeon(player.level()) && !exempt(player) && isRestrictedItem(event.getItemStack())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            deny(player, "message.guguaddons.expedition.rule.item");
        }
    }
}
