package com.gugucraft.guguaddons.menu;

import java.util.ArrayList;
import java.util.List;

import com.gugucraft.guguaddons.dungeon.permit.ExpeditionModifier;
import com.gugucraft.guguaddons.dungeon.permit.ExpeditionModifiers;
import com.gugucraft.guguaddons.item.ExpeditionPermitItem;
import com.gugucraft.guguaddons.registry.ModBlocks;
import com.gugucraft.guguaddons.registry.ModDataComponents;
import com.gugucraft.guguaddons.registry.ModMenus;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Permit workbench (D12): a permit slot and a material slot. Good modifiers take capacity and consume their
 * material; bad ones need nothing and add capacity. Modifiers can be removed again, as long as the permit stays
 * within capacity; a good modifier gives its material back. Items are returned when the screen closes.
 */
public class PermitWorkbenchMenu extends AbstractContainerMenu {
    public static final int PERMIT_SLOT = 0;
    public static final int MATERIAL_SLOT = 1;

    private final SimpleContainer container = new SimpleContainer(2) {
        @Override
        public void setChanged() {
            super.setChanged();
            slotsChanged(this);
        }
    };
    private final ContainerLevelAccess access;

    public PermitWorkbenchMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, inventory, ContainerLevelAccess.NULL);
    }

    public PermitWorkbenchMenu(int id, Inventory inventory, ContainerLevelAccess access) {
        super(ModMenus.PERMIT_WORKBENCH.get(), id);
        this.access = access;
        addSlot(new Slot(container, PERMIT_SLOT, 14, 22) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.getItem() instanceof ExpeditionPermitItem;
            }

            @Override
            public int getMaxStackSize() {
                return 1;
            }
        });
        addSlot(new Slot(container, MATERIAL_SLOT, 14, 58));
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9, 35 + col * 18, 140 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 35 + col * 18, 198));
        }
    }

    public ItemStack permit() {
        return container.getItem(PERMIT_SLOT);
    }

    public ItemStack material() {
        return container.getItem(MATERIAL_SLOT);
    }

    public int tier() {
        return permit().getItem() instanceof ExpeditionPermitItem item ? item.tier() : 0;
    }

    public List<ResourceLocation> applied() {
        return ExpeditionPermitItem.modifiers(permit());
    }

    /** Server side: apply a modifier to the permit. */
    public void apply(ServerPlayer player, ResourceLocation id) {
        ItemStack permit = permit();
        ExpeditionModifier modifier = ExpeditionModifiers.get(id);
        if (!(permit.getItem() instanceof ExpeditionPermitItem item) || modifier == null) {
            return;
        }
        List<ResourceLocation> applied = new ArrayList<>(applied());
        if (applied.contains(id)) {
            return;
        }
        if (item.tier() < modifier.minTier()) {
            deny(player, Component.translatable("message.guguaddons.permit.tier_too_low", modifier.minTier()));
            return;
        }
        applied.add(id);
        if (ExpeditionModifiers.freeCapacity(item.tier(), applied) < 0) {
            deny(player, Component.translatable("message.guguaddons.permit.no_capacity"));
            return;
        }
        if (modifier.isGood() && modifier.material() != null) {
            Item material = BuiltInRegistries.ITEM.get(modifier.material());
            ItemStack stack = material();
            if (!stack.is(material) || stack.getCount() < modifier.count()) {
                deny(player, Component.translatable("message.guguaddons.permit.need_material",
                        modifier.count(), material.getDescription()));
                return;
            }
            stack.shrink(modifier.count());
        }
        permit.set(ModDataComponents.PERMIT_MODIFIERS.get(), List.copyOf(applied));
        container.setChanged();
        broadcastChanges();
        player.level().playSound(null, player.blockPosition(), SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS,
                0.7F, 1.0F);
    }

    /** Server side: remove a modifier, giving back the material a good one consumed. */
    public void remove(ServerPlayer player, ResourceLocation id) {
        ItemStack permit = permit();
        if (!(permit.getItem() instanceof ExpeditionPermitItem item)) {
            return;
        }
        List<ResourceLocation> applied = new ArrayList<>(applied());
        if (!applied.remove(id)) {
            return;
        }
        if (ExpeditionModifiers.freeCapacity(item.tier(), applied) < 0) {
            deny(player, Component.translatable("message.guguaddons.permit.cannot_remove"));
            return;
        }
        if (applied.isEmpty()) {
            permit.remove(ModDataComponents.PERMIT_MODIFIERS.get());
        } else {
            permit.set(ModDataComponents.PERMIT_MODIFIERS.get(), List.copyOf(applied));
        }
        ExpeditionModifier modifier = ExpeditionModifiers.get(id);
        if (modifier != null && modifier.isGood() && modifier.material() != null && modifier.count() > 0) {
            refund(player, new ItemStack(BuiltInRegistries.ITEM.get(modifier.material()), modifier.count()));
        }
        container.setChanged();
        broadcastChanges();
    }

    /** Back into the material slot if it fits there, otherwise into the player's inventory (or at their feet). */
    private void refund(ServerPlayer player, ItemStack stack) {
        ItemStack slot = material();
        if (slot.isEmpty()) {
            container.setItem(MATERIAL_SLOT, stack);
            return;
        }
        if (ItemStack.isSameItemSameComponents(slot, stack)) {
            int moved = Math.min(stack.getCount(), slot.getMaxStackSize() - slot.getCount());
            slot.grow(moved);
            stack.shrink(moved);
        }
        if (!stack.isEmpty()) {
            player.getInventory().placeItemBackInInventory(stack);
        }
    }

    private static void deny(ServerPlayer player, Component message) {
        player.displayClientMessage(message.copy().withStyle(ChatFormatting.RED), true);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index < 2) {
            if (!moveItemStackTo(stack, 2, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (stack.getItem() instanceof ExpeditionPermitItem && !slots.get(PERMIT_SLOT).hasItem()) {
            if (!moveItemStackTo(stack, PERMIT_SLOT, PERMIT_SLOT + 1, false)) {
                return ItemStack.EMPTY;
            }
        } else if (!moveItemStackTo(stack, MATERIAL_SLOT, MATERIAL_SLOT + 1, false)) {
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
    public void removed(Player player) {
        super.removed(player);
        access.execute((level, pos) -> clearContainer(player, container));
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ModBlocks.PERMIT_WORKBENCH.get());
    }
}
