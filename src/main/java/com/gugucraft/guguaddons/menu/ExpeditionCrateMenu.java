package com.gugucraft.guguaddons.menu;

import javax.annotation.Nullable;

import com.gugucraft.guguaddons.block.entity.ExpeditionCrateBlockEntity;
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
 * Searching an expedition container. Unrevealed slots look empty to the client (their items are never sent) and
 * cannot be taken; nothing can be put in. Data slots: pending mask (2 x 14 bits), slot being searched, progress.
 */
public class ExpeditionCrateMenu extends AbstractContainerMenu {
    public static final int DATA_COUNT = 4;
    private static final int ROWS = 3;

    private final Container container;
    private final ContainerData data;
    @Nullable
    private final ExpeditionCrateBlockEntity crate;

    /** Client side. */
    public ExpeditionCrateMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, inventory, new SimpleContainer(ExpeditionCrateBlockEntity.SIZE), new SimpleContainerData(DATA_COUNT),
                null);
    }

    /** Server side. */
    public ExpeditionCrateMenu(int id, Inventory inventory, ExpeditionCrateBlockEntity crate) {
        this(id, inventory, crate, crate.data(), crate);
    }

    private ExpeditionCrateMenu(int id, Inventory inventory, Container container, ContainerData data,
            @Nullable ExpeditionCrateBlockEntity crate) {
        super(ModMenus.EXPEDITION_CRATE.get(), id);
        this.container = container;
        this.data = data;
        this.crate = crate;
        if (crate != null) {
            crate.startOpen();
        }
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
        if (index >= ExpeditionCrateBlockEntity.SIZE || !slot.hasItem() || !slot.mayPickup(player)) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (!moveItemStackTo(stack, ExpeditionCrateBlockEntity.SIZE, slots.size(), true)) {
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
        if (crate != null) {
            crate.stopOpen();
        }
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
            return false;
        }
    }
}
