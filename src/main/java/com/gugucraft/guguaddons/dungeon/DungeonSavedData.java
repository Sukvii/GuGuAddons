package com.gugucraft.guguaddons.dungeon;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.annotation.Nullable;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.dungeon.gen.ActiveLayouts;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Persistent dungeon state, stored with the overworld data (the dungeon dimension itself is wiped on start). */
public final class DungeonSavedData extends SavedData {
    private static final String DATA_NAME = "guguaddons_expedition";

    private int nextRunId = 1;
    /**
     * Slot numbering goes on across wipes. A player who logged out inside a run logs back in at that run's slot,
     * and the chunks loaded around them then are generated empty (no layout is active): the next run must not get
     * that slot.
     */
    private int nextSlot = 0;
    /** Slots handed out since the dimension was last wiped; their chunks may already be generated. */
    private int slotsSinceWipe = 0;
    private final Map<Integer, DungeonRun> runs = new LinkedHashMap<>();
    private final Map<UUID, PendingSettlement> pending = new HashMap<>();
    /** Player -> run they are INSIDE. Derived from {@link #runs}, not saved. */
    private final Map<UUID, Integer> insideIndex = new HashMap<>();

    public static SavedData.Factory<DungeonSavedData> factory() {
        return new SavedData.Factory<>(DungeonSavedData::new, DungeonSavedData::load, null);
    }

    public static DungeonSavedData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(factory(), DATA_NAME);
    }

    private static DungeonSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        DungeonSavedData data = new DungeonSavedData();
        data.nextRunId = Math.max(1, tag.getInt("NextRunId"));
        data.nextSlot = Math.floorMod(tag.getInt("NextSlot"), DungeonDimension.SLOT_COUNT);
        data.slotsSinceWipe = Math.max(0, tag.getInt("SlotsSinceWipe"));
        // Each record is read on its own: one broken record must not take the others (or the whole file) with it.
        ListTag runs = tag.getList("Runs", Tag.TAG_COMPOUND);
        for (int i = 0; i < runs.size(); i++) {
            try {
                DungeonRun run = DungeonRun.load(runs.getCompound(i));
                data.runs.put(run.id(), run);
            } catch (RuntimeException e) {
                GuGuAddons.LOGGER.error("Skipped dungeon run record #{} because it failed to load; players who were"
                        + " inside it are sent to the world spawn when they log in", i, e);
            }
        }
        ListTag pending = tag.getList("Pending", Tag.TAG_COMPOUND);
        for (int i = 0; i < pending.size(); i++) {
            CompoundTag entry = pending.getCompound(i);
            if (!entry.hasUUID("Player")) {
                continue;
            }
            try {
                PendingSettlement settlement = PendingSettlement.load(entry.getCompound("Settlement"));
                if (settlement != null) {
                    data.pending.put(entry.getUUID("Player"), settlement);
                }
            } catch (RuntimeException e) {
                GuGuAddons.LOGGER.error("Skipped pending dungeon settlement #{} because it failed to load", i, e);
            }
        }
        data.reindex();
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("NextRunId", nextRunId);
        tag.putInt("NextSlot", nextSlot);
        tag.putInt("SlotsSinceWipe", slotsSinceWipe);
        ListTag runList = new ListTag();
        for (DungeonRun run : runs.values()) {
            runList.add(run.save());
        }
        tag.put("Runs", runList);
        ListTag pendingList = new ListTag();
        for (Map.Entry<UUID, PendingSettlement> entry : pending.entrySet()) {
            CompoundTag item = new CompoundTag();
            item.putUUID("Player", entry.getKey());
            item.put("Settlement", entry.getValue().save());
            pendingList.add(item);
        }
        tag.put("Pending", pendingList);
        return tag;
    }

    public int allocateRunId() {
        int id = nextRunId++;
        setDirty();
        return id;
    }

    /**
     * Returns a slot in which no chunk has been generated since the dimension was last wiped, or -1 if every slot
     * was handed out since then. Chunks only get a run's rooms if its layout is active while they generate, and
     * they are never generated again, so a slot whose chunks were generated without a layout would leave holes.
     */
    public int allocateSlot() {
        while (slotsSinceWipe < DungeonDimension.SLOT_COUNT) {
            int slot = nextSlot;
            nextSlot = (nextSlot + 1) % DungeonDimension.SLOT_COUNT;
            slotsSinceWipe++;
            setDirty();
            if (!ActiveLayouts.generatedWithoutLayout(slot)) {
                return slot;
            }
        }
        return -1;
    }

    /** Called after the dungeon dimension was wiped: every slot is empty again (the numbering goes on). */
    public void onDimensionWiped() {
        slotsSinceWipe = 0;
        setDirty();
    }

    public Collection<DungeonRun> runs() {
        return runs.values();
    }

    public List<DungeonRun> runsSnapshot() {
        return new ArrayList<>(runs.values());
    }

    @Nullable
    public DungeonRun run(int id) {
        return runs.get(id);
    }

    @Nullable
    public DungeonRun runInSlot(int slot) {
        if (slot < 0) {
            return null;
        }
        for (DungeonRun run : runs.values()) {
            if (run.slot() == slot) {
                return run;
            }
        }
        return null;
    }

    public void addRun(DungeonRun run) {
        runs.put(run.id(), run);
        reindex();
        setDirty();
    }

    public void removeRun(int id) {
        runs.remove(id);
        reindex();
        setDirty();
    }

    /** The run the player is currently INSIDE, if any. */
    @Nullable
    public DungeonRun runOf(UUID playerId) {
        Integer id = insideIndex.get(playerId);
        return id == null ? null : runs.get(id);
    }

    public void setMemberState(DungeonRun run, RunMember member, RunMember.State state) {
        member.setState(state);
        reindex();
        setDirty();
    }

    public void putPending(UUID playerId, PendingSettlement settlement) {
        pending.put(playerId, settlement);
        setDirty();
    }

    @Nullable
    public PendingSettlement takePending(UUID playerId) {
        PendingSettlement settlement = pending.remove(playerId);
        if (settlement != null) {
            setDirty();
        }
        return settlement;
    }

    private void reindex() {
        insideIndex.clear();
        for (DungeonRun run : runs.values()) {
            for (RunMember member : run.members()) {
                if (member.isInside()) {
                    insideIndex.put(member.playerId(), run.id());
                }
            }
        }
    }
}
