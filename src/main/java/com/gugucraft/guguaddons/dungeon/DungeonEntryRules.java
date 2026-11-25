package com.gugucraft.guguaddons.dungeon;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.gugucraft.guguaddons.dungeon.loot.BackpackUpgrades;
import com.gugucraft.guguaddons.dungeon.loot.CarriedItems;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ElytraItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.TridentItem;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * What a player may bring into a run (D1, D3, D11): weapons, tools and armor only from Tinkers', nothing from
 * {@link DungeonTags#BANNED}, no containers except backpacks and Tinkers' storage modifiers, at most one backpack
 * and no stack or inception upgrades in it. Everything carried is checked, including container contents.
 */
public final class DungeonEntryRules {
    private static final int MAX_DEPTH = 3;
    private static final int MAX_LISTED = 5;

    private DungeonEntryRules() {
    }

    /** Returns why the player cannot enter with what they carry, or empty. */
    public static Optional<Component> check(ServerPlayer player) {
        Scan scan = new Scan();
        Inventory inventory = player.getInventory();
        for (ItemStack stack : inventory.items) {
            scan.visit(stack, 0, false);
        }
        for (ItemStack stack : inventory.offhand) {
            scan.visit(stack, 0, false);
        }
        for (ItemStack stack : inventory.armor) {
            scan.visit(stack, 0, true);
        }
        IItemHandler curios = player.getCapability(CarriedItems.CURIOS_ITEM_HANDLER);
        if (curios != null) {
            for (int slot = 0; slot < curios.getSlots(); slot++) {
                scan.visit(curios.getStackInSlot(slot), 0, false);
            }
        }
        return scan.result();
    }

    /** True for weapons, tools and armor of any mod (tagged or recognised by class). */
    public static boolean isEquipment(ItemStack stack) {
        if (stack.is(DungeonTags.EQUIPMENT)) {
            return true;
        }
        Item item = stack.getItem();
        return item instanceof TieredItem || item instanceof ProjectileWeaponItem || item instanceof TridentItem
                || item instanceof MaceItem || item instanceof ShieldItem || item instanceof ArmorItem
                || item instanceof ElytraItem;
    }

    /** True for items that hold other items. */
    public static boolean isContainer(ItemStack stack) {
        return stack.has(DataComponents.CONTAINER) || stack.has(DataComponents.BUNDLE_CONTENTS)
                || stack.getCapability(Capabilities.ItemHandler.ITEM) != null;
    }

    private static final class Scan {
        private final Map<Item, ItemStack> forbidden = new LinkedHashMap<>();
        private final Map<Item, ItemStack> forbiddenUpgrades = new LinkedHashMap<>();
        private int backpacks;

        private void visit(ItemStack stack, int depth, boolean worn) {
            if (stack.isEmpty()) {
                return;
            }
            boolean tinkers = stack.is(DungeonTags.TINKERS_MODIFIABLE);
            if (stack.is(DungeonTags.BANNED) || (!tinkers && (worn || isEquipment(stack)))) {
                forbidden.putIfAbsent(stack.getItem(), stack);
            }
            if (!isContainer(stack)) {
                return;
            }
            if (!stack.is(DungeonTags.ALLOWED_CONTAINERS)) {
                forbidden.putIfAbsent(stack.getItem(), stack);
                return;
            }
            if (stack.is(DungeonTags.BACKPACKS)) {
                backpacks++;
                for (ItemStack upgrade : BackpackUpgrades.of(stack)) {
                    if (upgrade.is(DungeonTags.BACKPACK_BANNED_UPGRADES)) {
                        forbiddenUpgrades.putIfAbsent(upgrade.getItem(), upgrade);
                    }
                }
            }
            if (depth >= MAX_DEPTH) {
                return;
            }
            IItemHandler handler = stack.getCapability(Capabilities.ItemHandler.ITEM);
            if (handler == null) {
                return;
            }
            for (int slot = 0; slot < handler.getSlots(); slot++) {
                visit(handler.getStackInSlot(slot), depth + 1, false);
            }
        }

        private Optional<Component> result() {
            List<Component> lines = new ArrayList<>();
            if (!forbidden.isEmpty()) {
                lines.add(Component.translatable("message.guguaddons.expedition.entry.forbidden_items",
                        names(forbidden)));
            }
            if (backpacks > 1) {
                lines.add(Component.translatable("message.guguaddons.expedition.entry.too_many_backpacks"));
            }
            if (!forbiddenUpgrades.isEmpty()) {
                lines.add(Component.translatable("message.guguaddons.expedition.entry.forbidden_upgrades",
                        names(forbiddenUpgrades)));
            }
            if (lines.isEmpty()) {
                return Optional.empty();
            }
            MutableComponent message = Component.empty();
            for (int i = 0; i < lines.size(); i++) {
                if (i > 0) {
                    message.append("\n");
                }
                message.append(lines.get(i));
            }
            return Optional.of(message);
        }

        private static Component names(Map<Item, ItemStack> stacks) {
            MutableComponent names = Component.empty();
            int index = 0;
            for (ItemStack stack : stacks.values()) {
                if (index == MAX_LISTED) {
                    names.append(Component.translatable("message.guguaddons.expedition.entry.and_more",
                            stacks.size() - MAX_LISTED));
                    break;
                }
                if (index > 0) {
                    names.append(Component.translatable("message.guguaddons.expedition.entry.separator"));
                }
                names.append(stack.getHoverName());
                index++;
            }
            return names;
        }
    }
}
