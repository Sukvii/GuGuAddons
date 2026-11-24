package com.gugucraft.guguaddons.dungeon;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;

/**
 * What a player brought into a run and lost from the death drops: given back when they respawn (see
 * {@link DungeonDeaths}). Stored on the dead player entity, so it survives a logout on the death screen.
 */
public final class DeathStash {
    /** Inventory slot index, or -1 for items without a known slot (Curios etc.). */
    public record Entry(int slot, ItemStack stack) {
    }

    private final List<Entry> entries = new ArrayList<>();
    private boolean keepExperience;
    private int experienceLevel;
    private float experienceProgress;
    private int totalExperience;
    private int score;

    public static DeathStash empty() {
        return new DeathStash();
    }

    public boolean isEmpty() {
        return entries.isEmpty() && !keepExperience;
    }

    public void add(int slot, ItemStack stack) {
        if (!stack.isEmpty()) {
            entries.add(new Entry(slot, stack));
        }
    }

    public List<Entry> entries() {
        return Collections.unmodifiableList(entries);
    }

    public void keepExperience(int level, float progress, int total, int score) {
        this.keepExperience = true;
        this.experienceLevel = level;
        this.experienceProgress = progress;
        this.totalExperience = total;
        this.score = score;
    }

    public boolean keepsExperience() {
        return keepExperience;
    }

    public int experienceLevel() {
        return experienceLevel;
    }

    public float experienceProgress() {
        return experienceProgress;
    }

    public int totalExperience() {
        return totalExperience;
    }

    public int score() {
        return score;
    }

    public static final IAttachmentSerializer<CompoundTag, DeathStash> SERIALIZER = new IAttachmentSerializer<>() {
        @Override
        public DeathStash read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider provider) {
            DeathStash stash = new DeathStash();
            for (Tag raw : tag.getList("Items", Tag.TAG_COMPOUND)) {
                CompoundTag entry = (CompoundTag) raw;
                ItemStack stack = ItemStack.parseOptional(provider, entry.getCompound("Item"));
                stash.add(entry.getInt("Slot"), stack);
            }
            if (tag.getBoolean("KeepXp")) {
                stash.keepExperience(tag.getInt("XpLevel"), tag.getFloat("XpProgress"), tag.getInt("XpTotal"),
                        tag.getInt("Score"));
            }
            return stash;
        }

        @Nullable
        @Override
        public CompoundTag write(DeathStash stash, HolderLookup.Provider provider) {
            if (stash.isEmpty()) {
                return null;
            }
            CompoundTag tag = new CompoundTag();
            ListTag items = new ListTag();
            for (Entry entry : stash.entries) {
                CompoundTag item = new CompoundTag();
                item.putInt("Slot", entry.slot());
                item.put("Item", entry.stack().save(provider));
                items.add(item);
            }
            tag.put("Items", items);
            if (stash.keepExperience) {
                tag.putBoolean("KeepXp", true);
                tag.putInt("XpLevel", stash.experienceLevel);
                tag.putFloat("XpProgress", stash.experienceProgress);
                tag.putInt("XpTotal", stash.totalExperience);
                tag.putInt("Score", stash.score);
            }
            return tag;
        }
    };
}
