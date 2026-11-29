package com.gugucraft.guguaddons.compat.curios;

import java.util.ArrayList;
import java.util.List;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.dungeon.DungeonCarry;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

/**
 * The expedition safe pocket (D14) as the Curios slot {@code safe_pocket}
 * ({@code data/guguaddons/curios/slots/safe_pocket.json}): no slots normally, widened by a slot modifier while the
 * player is in a run. Its validator ({@code guguaddons:safe_pocket}) leaves the rules to {@link DungeonCarry}.
 * Only touch this class when Curios is loaded.
 */
public final class SafePocketSlot {
    public static final String SLOT = "safe_pocket";
    private static final ResourceLocation VALIDATOR = ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID,
            "safe_pocket");
    private static final ResourceLocation MODIFIER = ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID,
            "expedition_safe_pocket");

    private SafePocketSlot() {
    }

    public static void registerValidator() {
        CuriosApi.registerCurioPredicate(VALIDATOR, result -> DungeonCarry.pocketAccepts(result.stack()));
    }

    /** Gives the player this many pocket slots (replacing an earlier modifier); saved with the player. */
    public static void open(ServerPlayer player, int slots) {
        CuriosApi.getCuriosInventory(player).ifPresent(inventory -> {
            inventory.removeSlotModifier(SLOT, MODIFIER);
            if (slots > 0) {
                inventory.addPermanentSlotModifier(SLOT, MODIFIER, slots, AttributeModifier.Operation.ADD_VALUE);
            }
        });
    }

    public static boolean isOpen(ServerPlayer player) {
        return CuriosApi.getCuriosInventory(player)
                .map(inventory -> inventory.getModifiers().get(SLOT).stream()
                        .anyMatch(modifier -> modifier.id().equals(MODIFIER)))
                .orElse(false);
    }

    /** Takes everything out of the pocket and closes it. */
    public static List<ItemStack> takeAllAndClose(ServerPlayer player) {
        List<ItemStack> taken = new ArrayList<>();
        CuriosApi.getCuriosInventory(player).ifPresent(inventory -> {
            IDynamicStackHandler stacks = stacks(inventory);
            if (stacks != null) {
                for (int i = 0; i < stacks.getSlots(); i++) {
                    ItemStack stack = stacks.getStackInSlot(i);
                    if (!stack.isEmpty()) {
                        taken.add(stack.copy());
                        stacks.setStackInSlot(i, ItemStack.EMPTY);
                    }
                }
            }
            inventory.removeSlotModifier(SLOT, MODIFIER);
        });
        return taken;
    }

    /**
     * One item per pocket slot. The validator refuses whole stacks, but an item dropped onto an equal one in the
     * pocket merges with it; the extra items go back to the inventory.
     */
    public static void trimStacks(ServerPlayer player) {
        CuriosApi.getCuriosInventory(player).ifPresent(inventory -> {
            IDynamicStackHandler stacks = stacks(inventory);
            if (stacks == null) {
                return;
            }
            for (int i = 0; i < stacks.getSlots(); i++) {
                ItemStack stack = stacks.getStackInSlot(i);
                if (stack.getCount() > 1) {
                    ItemStack extra = stack.copyWithCount(stack.getCount() - 1);
                    stacks.setStackInSlot(i, stack.copyWithCount(1));
                    player.getInventory().placeItemBackInInventory(extra);
                }
            }
        });
    }

    private static IDynamicStackHandler stacks(ICuriosItemHandler inventory) {
        return inventory.getStacksHandler(SLOT).map(handler -> handler.getStacks()).orElse(null);
    }
}
