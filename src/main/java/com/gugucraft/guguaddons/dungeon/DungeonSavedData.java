package com.gugucraft.guguaddons.dungeon;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.annotation.Nullable;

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
    private int nextSlot = 0;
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
        data.nextSlot = Math.max(0, tag.getInt("NextSlot"));
        for (Tag raw : tag.getList("Runs", Tag.TAG_COMPOUND)) {
            DungeonRun run = DungeonRun.load((CompoundTag) raw);
            data.runs.put(run.id(), run);
        }
        for (Tag raw : tag.getList("Pending", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) raw;
            if (!entry.hasUUID("Player")) {
                continue;
            }
            PendingSettlement settlement = PendingSettlement.load(entry.getCompound("Settlement"));
            if (settlement != null) {
                data.pending.put(entry.getUUID("Player"), settlement);
            }
        }
        data.reindex();
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("NextRunId", nextRunId);
        tag.putInt("NextSlot", nextSlot);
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

    /** Returns a fresh slot, or -1 if every slot of this server session is used. */
    public int allocateSlot() {
        if (nextSlot >= DungeonDimension.SLOT_COUNT) {
            return -1;
        }
        int slot = nextSlot++;
        setDirty();
        return slot;
    }

    /** Called after the dungeon dimension was wiped: all slots are free again. */
    public void resetSlots() {
        nextSlot = 0;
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
