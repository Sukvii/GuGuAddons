package com.gugucraft.guguaddons.dungeon.loot;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.gugucraft.guguaddons.GuGuAddons;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * Reads the upgrades installed in a Sophisticated Backpacks backpack (they are not part of its item handler
 * capability). Reflection keeps Sophisticated Backpacks an optional dependency.
 */
public final class BackpackUpgrades {
    private static final String WRAPPER_CLASS = "net.p3pp3rf1y.sophisticatedbackpacks.backpack.wrapper.BackpackWrapper";
    private static Method fromExistingData;
    private static Method getUpgradeHandler;
    private static boolean failed;

    private BackpackUpgrades() {
    }

    /** The installed upgrade stacks, or an empty list if the item is not a backpack (or has no data yet). */
    public static List<ItemStack> of(ItemStack backpack) {
        if (!resolve()) {
            return List.of();
        }
        try {
            Optional<?> wrapper = (Optional<?>) fromExistingData.invoke(null, backpack);
            if (wrapper.isEmpty()) {
                return List.of();
            }
            Object handler = getUpgradeHandler.invoke(wrapper.get());
            if (!(handler instanceof IItemHandler upgrades)) {
                return List.of();
            }
            List<ItemStack> result = new ArrayList<>();
            for (int slot = 0; slot < upgrades.getSlots(); slot++) {
                ItemStack stack = upgrades.getStackInSlot(slot);
                if (!stack.isEmpty()) {
                    result.add(stack);
                }
            }
            return result;
        } catch (ReflectiveOperationException | ClassCastException e) {
            GuGuAddons.LOGGER.warn("Failed to read backpack upgrades", e);
            return List.of();
        }
    }

    private static synchronized boolean resolve() {
        if (fromExistingData != null) {
            return true;
        }
        if (failed) {
            return false;
        }
        try {
            Method fromData = Class.forName(WRAPPER_CLASS).getMethod("fromExistingData", ItemStack.class);
            Method upgrades = Class.forName("net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper")
                    .getMethod("getUpgradeHandler");
            getUpgradeHandler = upgrades;
            fromExistingData = fromData;
            return true;
        } catch (ReflectiveOperationException | LinkageError e) {
            failed = true;
            GuGuAddons.LOGGER.info("Sophisticated Backpacks not found; backpack upgrade checks disabled");
            return false;
        }
    }
}
