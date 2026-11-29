package com.gugucraft.guguaddons.dungeon;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.config.Config;
import com.gugucraft.guguaddons.dungeon.loot.CarriedItems;
import com.gugucraft.guguaddons.dungeon.loot.LootMarks;
import com.gugucraft.guguaddons.dungeon.net.DungeonNetwork;
import com.gugucraft.guguaddons.registry.ModAttachments;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Death inside a run: only the run's loot is lost. The loot (including loot inside carried containers) stays as
 * the drops, which the Corpse mod (LivingDropsEvent, LOWEST) turns into a body teammates can loot. Everything the
 * player brought in is taken out of the drops and given back on respawn.
 */
@EventBusSubscriber(modid = GuGuAddons.MODID)
public final class DungeonDeaths {
    /** Death in progress: from LivingDeathEvent to LivingDropsEvent of the same player. */
    private record Pending(int runId, Map<ItemStack, Integer> slots, boolean timeout, List<ItemStack> pocket) {
    }

    private static final Map<ServerPlayer, Pending> PENDING = new WeakHashMap<>();

    private DungeonDeaths() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !DungeonDimension.is(player.level())) {
            return;
        }
        DungeonRun run = DungeonManager.runOf(player);
        if (run == null) {
            return;
        }
        InventoryBackups.create(player, InventoryBackups.Kind.DEATH);
        // Remember the slot of every stack; the drops reference the same instances.
        Map<ItemStack, Integer> slots = new IdentityHashMap<>();
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty()) {
                slots.put(stack, i);
            }
        }
        boolean timeout = event.getSource().is(DungeonDimension.TIMEOUT_DAMAGE);
        // The safe pocket is kept: out before Curios and the body see it, back with the brought-in items.
        List<ItemStack> pocket = DungeonCarry.takePocket(player);
        PENDING.put(player, new Pending(run.id(), slots, timeout, pocket));
    }

    @SubscribeEvent
    public static void onExperienceDrop(LivingExperienceDropEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && PENDING.containsKey(player)
                && Config.isDungeonKeepExperienceOnDeath()) {
            event.setDroppedExperience(0);
        }
    }

    /** Runs after Curios (HIGHEST) added its drops and before Corpse (LOWEST) builds the body. */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onLivingDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Pending pending = PENDING.remove(player);
        if (pending == null) {
            return;
        }
        DeathStash stash = DeathStash.empty();
        for (ItemStack kept : pending.pocket()) {
            stash.add(-1, kept);
        }
        DungeonRun run = DungeonSavedData.get(player.server).run(pending.runId());
        RunMember member = run == null ? null : run.member(player.getUUID());
        if (member == null || !member.isInside()) {
            if (!stash.isEmpty()) {
                player.setData(ModAttachments.DUNGEON_DEATH_STASH.get(), stash);
            }
            return;
        }

        List<ItemStack> extraLoot = new ArrayList<>();
        Iterator<ItemEntity> it = event.getDrops().iterator();
        while (it.hasNext()) {
            ItemEntity drop = it.next();
            ItemStack stack = drop.getItem();
            if (LootMarks.isLootOf(stack, pending.runId())) {
                continue;
            }
            it.remove();
            // A brought-in container keeps its brought-in contents; loot inside it goes to the body.
            CarriedItems.processContents(stack, CarriedItems.takeLootOf(pending.runId()), extraLoot::add,
                    extraLoot::add, 1);
            LootMarks.clear(stack);
            stash.add(pending.slots().getOrDefault(stack, -1), stack);
        }
        // With keepInventory nothing was dropped: pull the loot out of the kept inventory.
        CarriedItems.processPlayer(player, CarriedItems.takeLootOf(pending.runId()), extraLoot::add);
        for (ItemStack loot : extraLoot) {
            event.getDrops().add(new ItemEntity(player.level(), player.getX(), player.getY(), player.getZ(), loot));
        }

        if (Config.isDungeonKeepExperienceOnDeath()) {
            stash.keepExperience(player.experienceLevel, player.experienceProgress, player.totalExperience,
                    player.getScore());
        }
        if (!stash.isEmpty()) {
            player.setData(ModAttachments.DUNGEON_DEATH_STASH.get(), stash);
        }
        DungeonManager.onMemberDied(run, member, player, pending.timeout());
        player.sendSystemMessage(Component.translatable(pending.timeout()
                ? "message.guguaddons.expedition.death.timeout"
                : "message.guguaddons.expedition.death.self").withStyle(ChatFormatting.RED));
    }

    /** Gives the brought-in items (and experience) back after respawning. */
    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.isEndConquered()) {
            return;
        }
        if (!player.hasData(ModAttachments.DUNGEON_DEATH_STASH.get())) {
            return;
        }
        DeathStash stash = player.getData(ModAttachments.DUNGEON_DEATH_STASH.get());
        player.removeData(ModAttachments.DUNGEON_DEATH_STASH.get());
        Inventory inventory = player.getInventory();
        List<ItemStack> unplaced = new ArrayList<>();
        for (DeathStash.Entry entry : stash.entries()) {
            int slot = entry.slot();
            if (slot >= 0 && slot < inventory.getContainerSize() && inventory.getItem(slot).isEmpty()) {
                inventory.setItem(slot, entry.stack());
            } else {
                unplaced.add(entry.stack());
            }
        }
        for (ItemStack stack : unplaced) {
            inventory.placeItemBackInInventory(stack);
        }
        if (stash.keepsExperience()) {
            player.experienceLevel = stash.experienceLevel();
            player.experienceProgress = stash.experienceProgress();
            player.totalExperience = stash.totalExperience();
            player.setScore(stash.score());
        }
        DungeonNetwork.sendClear(player);
    }

    /** Copies the stash to the respawned player entity (the attachment is not copied on death by default). */
    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        if (!event.isWasDeath() || !event.getOriginal().hasData(ModAttachments.DUNGEON_DEATH_STASH.get())) {
            return;
        }
        DeathStash stash = event.getOriginal().getData(ModAttachments.DUNGEON_DEATH_STASH.get());
        if (!stash.isEmpty()) {
            event.getEntity().setData(ModAttachments.DUNGEON_DEATH_STASH.get(), stash);
        }
    }
}
