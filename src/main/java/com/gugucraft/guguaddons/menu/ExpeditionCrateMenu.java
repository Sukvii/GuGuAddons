package com.gugucraft.guguaddons.menu;

import javax.annotation.Nullable;

import com.gugucraft.guguaddons.dungeon.loot.SearchContainer;
import com.gugucraft.guguaddons.registry.ModMenus;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Searching an expedition container: a crate or an elite corpse ({@link SearchContainer}). Unrevealed slots look
 * empty to the client (their items are never sent) and can be neither taken from nor put into; revealed slots work
 * like a chest, so items can be put back. Data slots: see {@link SearchContainer#DATA_COUNT}.
 */
public class ExpeditionCrateMenu extends AbstractContainerMenu {
    private static final int ROWS = 3;
    private static final int SIZE = SearchContainer.SIZE;

    private final Container container;
    private final ContainerData data;

    /** Client side. */
    public ExpeditionCrateMenu(int id, Inventory inventory, @Nullable RegistryFriendlyByteBuf buf) {
        this(id, inventory, new SimpleContainer(SIZE), new SimpleContainerData(SearchContainer.DATA_COUNT));
    }

    /** Server side. */
    public ExpeditionCrateMenu(int id, Inventory inventory, SearchContainer container) {
        this(id, inventory, container, container.data());
    }

    private ExpeditionCrateMenu(int id, Inventory inventory, Container container, ContainerData data) {
        super(ModMenus.EXPEDITION_CRATE.get(), id);
        this.container = container;
        this.data = data;
        container.startOpen(inventory.player);
        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new SearchSlot(container, col + row * 9, 8 + col * 18, 18 + row * 18));
            }
        }
        // Standard 176x166 layout, matching the expedition_container texture.
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, 84 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 8 + col * 18, 142));
        }
        addDataSlots(data);
    }

    public boolean isPending(int slot) {
        int mask = (data.get(0) & 0x3FFF) | ((data.get(1) & 0x3FFF) << 14);
        return (mask & (1 << slot)) != 0;
    }

    /** Slot being searched, or -1. */
    public int searchingSlot() {
        return data.get(2);
    }

    /** Search progress of the current slot, 0..1. */
    public float searchProgress() {
        return data.get(3) / 1000.0F;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        boolean moved = index < SIZE
                ? moveItemStackTo(stack, SIZE, slots.size(), true)
                // Into the container: unrevealed slots refuse items, so only revealed ones fill up.
                : moveItemStackTo(stack, 0, SIZE, false);
        if (!moved) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return original;
    }

    @Override
    public boolean stillValid(Player player) {
        return container.stillValid(player);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        container.stopOpen(player);
    }

    private class SearchSlot extends Slot {
        SearchSlot(Container container, int index, int x, int y) {
            super(container, index, x, y);
        }

        @Override
        public ItemStack getItem() {
            return isPending(getContainerSlot()) ? ItemStack.EMPTY : super.getItem();
        }

        @Override
        public boolean hasItem() {
            return !getItem().isEmpty();
        }

        @Override
        public boolean mayPickup(Player player) {
            return !isPending(getContainerSlot());
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return !isPending(getContainerSlot()) && super.mayPlace(stack);
        }
    }
}
