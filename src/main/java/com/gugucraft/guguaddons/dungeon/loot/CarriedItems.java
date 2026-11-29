package com.gugucraft.guguaddons.dungeon.loot;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.EntityCapability;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/**
 * Walks everything a player carries: the vanilla inventory, Curios slots, and the contents of carried containers
 * (Sophisticated Backpacks, Tinkers' storage modifiers; anything exposing an item handler capability).
 */
public final class CarriedItems {
    /** Containers nested deeper than this are not inspected. */
    private static final int MAX_DEPTH = 3;
    /** Same instance as Curios' {@code CuriosCapability.ITEM_HANDLER}; capabilities are interned by name. */
    public static final EntityCapability<IItemHandler, Void> CURIOS_ITEM_HANDLER = EntityCapability.createVoid(
            ResourceLocation.fromNamespaceAndPath("curios", "item_handler"), IItemHandler.class);

    public enum Action {
        KEEP,
        /** Keep the item but remove its loot mark. */
        CLEAR,
        /** Take the item out (it is handed to the removal sink). */
        REMOVE
    }

    private CarriedItems() {
    }

    /** Policy: clear every loot mark. Used when a run ends successfully. */
    public static Action clearAll(ItemStack stack) {
        return LootMarks.isMarked(stack) ? Action.CLEAR : Action.KEEP;
    }

    /** Policy: take out the loot of the given run, clear stale marks of other runs. Used on death. */
    public static Function<ItemStack, Action> takeLootOf(int runId) {
        return stack -> LootMarks.isLootOf(stack, runId) ? Action.REMOVE
                : LootMarks.isMarked(stack) ? Action.CLEAR : Action.KEEP;
    }

    /**
     * Applies the policy to everything the player carries.
     *
     * @param removed receives every removed stack
     */
    public static void processPlayer(ServerPlayer player, Function<ItemStack, Action> policy,
            Consumer<ItemStack> removed) {
        Consumer<ItemStack> overflow = stack -> player.getInventory().placeItemBackInInventory(stack);
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            Action action = policy.apply(stack);
            if (action == Action.REMOVE) {
                inventory.setItem(i, ItemStack.EMPTY);
                removed.accept(stack);
                continue;
            }
            if (action == Action.CLEAR) {
                LootMarks.clear(stack);
            }
            processContents(stack, policy, removed, overflow, 1);
        }
        inventory.setChanged();

        IItemHandler curios = player.getCapability(CURIOS_ITEM_HANDLER);
        if (curios != null) {
            processHandler(curios, policy, removed, overflow, 1);
        }
    }

    /** Visits every stack the player carries, containers' contents included, without changing anything. */
    public static void forEach(ServerPlayer player, Consumer<ItemStack> visitor) {
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            visit(inventory.getItem(i), visitor, 1);
        }
        IItemHandler curios = player.getCapability(CURIOS_ITEM_HANDLER);
        if (curios != null) {
            for (int slot = 0; slot < curios.getSlots(); slot++) {
                visit(curios.getStackInSlot(slot), visitor, 1);
            }
        }
    }

    private static void visit(ItemStack stack, Consumer<ItemStack> visitor, int depth) {
        if (stack.isEmpty()) {
            return;
        }
        visitor.accept(stack);
        if (depth > MAX_DEPTH) {
            return;
        }
        IItemHandler handler = stack.getCapability(Capabilities.ItemHandler.ITEM);
        if (handler != null) {
            for (int slot = 0; slot < handler.getSlots(); slot++) {
                visit(handler.getStackInSlot(slot), visitor, depth + 1);
            }
        }
    }

    /**
     * Applies the policy to the contents of a container item (not to the item itself). The stack may be modified in
     * place.
     *
     * @return true if anything changed
     */
    public static boolean processContents(ItemStack container, Function<ItemStack, Action> policy,
            Consumer<ItemStack> removed, Consumer<ItemStack> overflow, int depth) {
        if (depth > MAX_DEPTH || container.isEmpty()) {
            return false;
        }
        IItemHandler handler = container.getCapability(Capabilities.ItemHandler.ITEM);
        if (handler == null) {
            return false;
        }
        return processHandler(handler, policy, removed, overflow, depth);
    }

    private static boolean processHandler(IItemHandler handler, Function<ItemStack, Action> policy,
            Consumer<ItemStack> removed, Consumer<ItemStack> overflow, int depth) {
        boolean changed = false;
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack inSlot = handler.getStackInSlot(slot);
            if (inSlot.isEmpty()) {
                continue;
            }
            Action action = policy.apply(inSlot);
            if (action == Action.REMOVE) {
                removeAll(handler, slot, removed);
                changed = true;
                continue;
            }
            ItemStack copy = inSlot.copy();
            boolean slotChanged = action == Action.CLEAR && LootMarks.clear(copy);
            slotChanged |= processContents(copy, policy, removed, overflow, depth + 1);
            if (slotChanged) {
                replace(handler, slot, copy, overflow);
                changed = true;
            }
        }
        return changed;
    }

    private static void removeAll(IItemHandler handler, int slot, Consumer<ItemStack> removed) {
        if (handler instanceof IItemHandlerModifiable modifiable) {
            ItemStack stack = handler.getStackInSlot(slot).copy();
            modifiable.setStackInSlot(slot, ItemStack.EMPTY);
            removed.accept(stack);
            return;
        }
        for (int guard = 0; guard < 256; guard++) {
            ItemStack inSlot = handler.getStackInSlot(slot);
            if (inSlot.isEmpty()) {
                return;
            }
            ItemStack extracted = handler.extractItem(slot, inSlot.getCount(), false);
            if (extracted.isEmpty()) {
                return;
            }
            removed.accept(extracted);
        }
    }

    private static void replace(IItemHandler handler, int slot, ItemStack replacement, Consumer<ItemStack> overflow) {
        if (handler instanceof IItemHandlerModifiable modifiable) {
            modifiable.setStackInSlot(slot, replacement);
            return;
        }
        // Not modifiable: take the old stack out and put the replacement back. What came out is dropped, the
        // replacement stands for it; if the slot cannot be emptied, put everything back and give up.
        List<ItemStack> taken = new ArrayList<>();
        removeAll(handler, slot, taken::add);
        if (!handler.getStackInSlot(slot).isEmpty()) {
            for (ItemStack stack : taken) {
                ItemStack back = handler.insertItem(slot, stack, false);
                if (!back.isEmpty()) {
                    overflow.accept(back);
                }
            }
            return;
        }
        ItemStack rest = handler.insertItem(slot, replacement, false);
        if (!rest.isEmpty()) {
            rest = ItemHandlerHelper.insertItem(handler, rest, false);
        }
        if (!rest.isEmpty()) {
            overflow.accept(rest);
        }
    }
}
