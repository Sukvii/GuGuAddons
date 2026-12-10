package com.gugucraft.guguaddons.dungeon;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.compat.curios.SafePocketSlot;
import com.gugucraft.guguaddons.compat.tconstruct.TinkersBridge;
import com.gugucraft.guguaddons.dungeon.loot.CarriedItems;
import com.gugucraft.guguaddons.dungeon.loot.LootMarks;
import com.gugucraft.guguaddons.dungeon.net.DungeonNetwork;
import com.gugucraft.guguaddons.registry.ModDataMaps;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * Carrying inside a run (D14): loot weight and the safe pocket.
 * <ul>
 * <li>Only the run's loot weighs anything (items with its mark), wherever the player carries it: the same places
 * the settlement walks ({@link CarriedItems}). Weights come from the {@code expedition_weight} data map; capacity
 * from the run's parameters plus the load-bearing armor modifier. Past {@code load_slow_start} of the capacity the
 * player slows down; over the capacity they slow down more and cannot sprint.</li>
 * <li>The safe pocket is a Curios slot opened for the run ({@link SafePocketSlot}). What is in it is kept on death
 * and, like everything else, belongs to the player once they are out: every way of leaving a run empties the
 * pocket into the player's hands with its loot marks cleared, before the run's loot is taken away.</li>
 * </ul>
 */
@EventBusSubscriber(modid = GuGuAddons.MODID)
public final class DungeonCarry {
    public static final ResourceLocation LOAD_BEARING = ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID,
            "load_bearing");
    /** Armor modifier that sews extra safe pocket slots into the armor (D14): +1 slot per level, pieces add up. */
    public static final ResourceLocation POCKET_LINING = ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID,
            "pocket_lining");
    private static final ResourceLocation SLOWDOWN = ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID,
            "expedition_load");
    /** Corpse Curios Compat marks curios with their slot on death; pocket items leave the pocket for good. */
    private static final ResourceLocation CORPSE_SLOT_DATA = ResourceLocation.fromNamespaceAndPath(
            "corpsecurioscompat", "curio_slot_data");
    private static final EquipmentSlot[] ARMOR = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET };
    /** Last load and capacity sent to each player (tenths), to send only changes. */
    private static final Map<UUID, Long> SENT = new HashMap<>();

    private DungeonCarry() {
    }

    private static boolean curios() {
        return ModList.get().isLoaded("curios");
    }

    /* ---------------------------------------------------------------- load */

    /** Called by {@link DungeonManager} for every member inside a run, twice a second. */
    static void tick(ServerPlayer player, DungeonRun run) {
        RunParams params = run.params();
        float load = load(player, run.id(), params);
        float capacity = capacity(player, params);
        applySlowdown(player, load, capacity, params);
        if (load > capacity && player.isSprinting()) {
            player.setSprinting(false);
        }
        sync(player, load, capacity);
        if (curios()) {
            SafePocketSlot.trimStacks(player);
        }
    }

    /** Total weight of the run's loot the player carries. */
    public static float load(ServerPlayer player, int runId, RunParams params) {
        float defaultWeight = (float) params.get(RunParams.LOOT_WEIGHT_DEFAULT);
        float[] total = { 0.0F };
        CarriedItems.forEach(player, stack -> {
            if (LootMarks.isLootOf(stack, runId)) {
                ModDataMaps.LootWeight weight = stack.getItemHolder().getData(ModDataMaps.EXPEDITION_WEIGHT);
                total[0] += (weight != null ? weight.weight() : defaultWeight) * stack.getCount();
            }
        });
        return total[0];
    }

    public static float capacity(ServerPlayer player, RunParams params) {
        return (float) (params.get(RunParams.CARRY_CAPACITY)
                + armorLevels(player, LOAD_BEARING) * params.get(RunParams.CARRY_CAPACITY_PER_LEVEL));
    }

    /** Levels of a Tinkers' modifier on all worn armor pieces, added up. */
    private static int armorLevels(ServerPlayer player, ResourceLocation modifier) {
        int levels = 0;
        for (EquipmentSlot slot : ARMOR) {
            levels += TinkersBridge.modifierLevel(player.getItemBySlot(slot), modifier);
        }
        return levels;
    }

    /**
     * Safe pocket slots for a player entering a run (D14): the run's {@code safe_pocket_slots} (permit modifiers
     * included) plus the pocket-lining levels of the armor worn on entry, at most {@code safe_pocket_max}.
     */
    public static int pocketSlots(ServerPlayer player, RunParams params) {
        int slots = params.getInt(RunParams.SAFE_POCKET_SLOTS) + armorLevels(player, POCKET_LINING);
        return Math.max(0, Math.min(params.getInt(RunParams.SAFE_POCKET_MAX), slots));
    }

    private static void applySlowdown(ServerPlayer player, float load, float capacity, RunParams params) {
        double ratio = capacity > 0.0F ? load / capacity : load > 0.0F ? 2.0D : 0.0D;
        double start = Math.min(params.get(RunParams.LOAD_SLOW_START), 0.99D);
        double slow;
        if (ratio > 1.0D) {
            slow = params.get(RunParams.LOAD_SLOW_OVERLOADED);
        } else if (ratio <= start) {
            slow = 0.0D;
        } else {
            slow = params.get(RunParams.LOAD_SLOW_FULL) * (ratio - start) / (1.0D - start);
        }
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        if (slow <= 0.0D) {
            speed.removeModifier(SLOWDOWN);
        } else {
            speed.addOrUpdateTransientModifier(new AttributeModifier(SLOWDOWN, -Math.min(slow, 0.95D),
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    private static void sync(ServerPlayer player, float load, float capacity) {
        long key = ((long) Math.round(load * 10.0F) << 32) | (Math.round(capacity * 10.0F) & 0xFFFFFFFFL);
        Long sent = SENT.put(player.getUUID(), key);
        if (sent == null || sent != key) {
            DungeonNetwork.sendLoad(player, load, capacity);
        }
    }

    private static void clearLoad(ServerPlayer player) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(SLOWDOWN);
        }
        if (SENT.remove(player.getUUID()) != null) {
            DungeonNetwork.sendLoad(player, 0.0F, 0.0F);
        }
    }

    /* ---------------------------------------------------------------- safe pocket */

    /**
     * What the pocket takes: single items, but no backpacks or other containers (anything with an inventory). Also
     * checked on the client, by Curios' slot validator.
     */
    public static boolean pocketAccepts(ItemStack stack) {
        if (stack.isEmpty() || stack.getCount() > 1 || stack.is(DungeonTags.BACKPACKS)
                || stack.has(DataComponents.CONTAINER) || stack.has(DataComponents.BUNDLE_CONTENTS)) {
            return false;
        }
        IItemHandler handler = stack.getCapability(Capabilities.ItemHandler.ITEM);
        return handler == null || handler.getSlots() == 0;
    }

    /** Opens the pocket at the start of a run. */
    static void enter(ServerPlayer player, DungeonRun run) {
        if (curios()) {
            SafePocketSlot.open(player, pocketSlots(player, run.params()));
        }
    }

    /**
     * Empties and closes the pocket; the items are the player's now (loot marks cleared). Call before the run's
     * loot is taken away, so the pocket's content is not taken with it, and hand the items over afterwards.
     */
    static List<ItemStack> takePocket(ServerPlayer player) {
        // Every way out of a run passes here: what the run put on the player ends with it.
        clearLoad(player);
        DungeonDowned.clearPenalty(player);
        if (!curios()) {
            return List.of();
        }
        List<ItemStack> items = SafePocketSlot.takeAllAndClose(player);
        DataComponentType<?> slotData = BuiltInRegistries.DATA_COMPONENT_TYPE.get(CORPSE_SLOT_DATA);
        for (ItemStack stack : items) {
            LootMarks.clear(stack);
            if (slotData != null) {
                stack.remove(slotData);
            }
        }
        return items;
    }

    static void give(ServerPlayer player, List<ItemStack> items) {
        for (ItemStack stack : items) {
            player.getInventory().placeItemBackInInventory(stack);
        }
    }

    /** Leaving the run where the player now stands: the pocket's content into the inventory. */
    static void leave(ServerPlayer player) {
        give(player, takePocket(player));
    }

    /** Safety net: a player who is not inside a run keeps neither a pocket, a slowdown nor a revive penalty. */
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer
                || player.tickCount % 40 != 0 || player.isDeadOrDying() || DungeonManager.runOf(player) != null) {
            return;
        }
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        boolean slowed = speed != null && speed.getModifier(SLOWDOWN) != null;
        if (slowed || SENT.containsKey(player.getUUID()) || DungeonDowned.hasPenalty(player)
                || curios() && SafePocketSlot.isOpen(player)) {
            leave(player);
        }
    }

    @SubscribeEvent
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        SENT.remove(event.getEntity().getUUID());
    }
}
