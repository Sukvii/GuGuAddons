package com.gugucraft.guguaddons.dungeon.loot;

import java.util.function.Predicate;
import java.util.stream.IntStream;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The slots of a searchable expedition container: crates and elite corpses (D10, D11). The items present when the
 * search begins are revealed one by one, rarer ones taking longer, while at least one player has it open; progress
 * is kept when closed and shared by everyone using it. Unrevealed slots can be neither taken from nor put into.
 * Revealed slots work like a chest, so players can put things back while sorting their inventory.
 */
public class SearchContainer extends SimpleContainer {
    public static final int SIZE = 27;
    /** Menu data slots: pending mask (2 x 14 bits), slot being searched (-1 when done), progress (0..1000). */
    public static final int DATA_COUNT = 4;
    private static final int MIN_REVEAL_TICKS = 4;

    private final Predicate<Player> validity;
    /** Slots holding items when the search began, in reveal order; those from {@link #revealed} on are pending. */
    private int[] order = new int[0];
    private int revealed;
    private int progress;
    private float revealMultiplier = 1.0F;
    private int openCount;

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> pendingMask() & 0x3FFF;
                case 1 -> (pendingMask() >> 14) & 0x3FFF;
                case 2 -> revealed < order.length ? order[revealed] : -1;
                case 3 -> revealed < order.length
                        ? Mth.clamp(progress * 1000 / Math.max(1, requiredTicks()), 0, 1000)
                        : 0;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return DATA_COUNT;
        }
    };

    /** @param validity whether a player may keep using it (in reach, source still there) */
    public SearchContainer(Predicate<Player> validity) {
        super(SIZE);
        this.validity = validity;
    }

    /** Starts searching whatever the slots hold now, in slot order. */
    public void beginSearch(float revealMultiplier) {
        this.revealMultiplier = revealMultiplier;
        order = IntStream.range(0, SIZE).filter(slot -> !getItem(slot).isEmpty()).toArray();
        revealed = 0;
        progress = 0;
        setChanged();
    }

    /** Advances the search; call every server tick. Revealing plays a chime at {@code pos}. */
    public void tick(Level level, Vec3 pos) {
        if (openCount <= 0 || revealed >= order.length) {
            return;
        }
        ItemStack current = getItem(order[revealed]);
        if (current.isEmpty()) {
            revealed++;
            progress = 0;
            return;
        }
        if (++progress >= requiredTicks()) {
            revealed++;
            progress = 0;
            setChanged();
            ExpeditionRarity rarity = ExpeditionRarity.of(current);
            level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.4F,
                    0.8F + rarity.ordinal() * 0.15F);
        }
    }

    public boolean isPending(int slot) {
        return (pendingMask() & (1 << slot)) != 0;
    }

    public ContainerData data() {
        return data;
    }

    private int requiredTicks() {
        if (revealed >= order.length) {
            return 1;
        }
        ExpeditionRarity rarity = ExpeditionRarity.of(getItem(order[revealed]));
        return Math.max(MIN_REVEAL_TICKS, Mth.floor(rarity.revealSeconds() * 20.0F * revealMultiplier));
    }

    private int pendingMask() {
        int mask = 0;
        for (int i = revealed; i < order.length; i++) {
            mask |= 1 << order[i];
        }
        return mask;
    }

    /* ---------------------------------------------------------------- container rules */

    @Override
    public ItemStack removeItem(int slot, int amount) {
        return isPending(slot) ? ItemStack.EMPTY : super.removeItem(slot, amount);
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return isPending(slot) ? ItemStack.EMPTY : super.removeItemNoUpdate(slot);
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return !isPending(slot);
    }

    @Override
    public boolean canTakeItem(Container target, int slot, ItemStack stack) {
        return !isPending(slot);
    }

    @Override
    public boolean stillValid(Player player) {
        return validity.test(player);
    }

    @Override
    public void startOpen(Player player) {
        openCount++;
    }

    @Override
    public void stopOpen(Player player) {
        openCount = Math.max(0, openCount - 1);
    }

    /* ---------------------------------------------------------------- saving */

    public void save(CompoundTag tag, HolderLookup.Provider registries) {
        ContainerHelper.saveAllItems(tag, getItems(), registries);
        tag.putIntArray("Order", order);
        tag.putInt("Revealed", revealed);
        tag.putInt("Progress", progress);
        tag.putFloat("RevealTime", revealMultiplier);
    }

    public void load(CompoundTag tag, HolderLookup.Provider registries) {
        getItems().clear();
        ContainerHelper.loadAllItems(tag, getItems(), registries);
        order = IntStream.of(tag.getIntArray("Order")).filter(slot -> slot >= 0 && slot < SIZE).toArray();
        revealed = Mth.clamp(tag.getInt("Revealed"), 0, order.length);
        progress = Math.max(0, tag.getInt("Progress"));
        revealMultiplier = tag.contains("RevealTime") ? tag.getFloat("RevealTime") : 1.0F;
    }
}
