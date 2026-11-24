package com.gugucraft.guguaddons.dungeon;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;

/** One dungeon run: its slot, timer, parameters, roster and extraction points. */
public final class DungeonRun {
    private final int id;
    private final int slot;
    @Nullable
    private final UUID teamId;
    private final BlockPos origin;
    private final BlockPos spawn;
    private final long startTick;
    private long endTick;
    private final RunParams params;
    private final Map<UUID, RunMember> members = new LinkedHashMap<>();
    private final List<ExtractionPoint> extractionPoints = new ArrayList<>();

    /** Extraction channel progress per player, in ticks. Not saved: a restart settles the run anyway. */
    private final Map<UUID, Integer> channelTicks = new HashMap<>();

    public DungeonRun(int id, int slot, @Nullable UUID teamId, BlockPos origin, BlockPos spawn, long startTick,
            long endTick, RunParams params) {
        this.id = id;
        this.slot = slot;
        this.teamId = teamId;
        this.origin = origin;
        this.spawn = spawn;
        this.startTick = startTick;
        this.endTick = endTick;
        this.params = params;
    }

    public int id() {
        return id;
    }

    public int slot() {
        return slot;
    }

    @Nullable
    public UUID teamId() {
        return teamId;
    }

    public BlockPos origin() {
        return origin;
    }

    public BlockPos spawn() {
        return spawn;
    }

    public long startTick() {
        return startTick;
    }

    public long endTick() {
        return endTick;
    }

    void setEndTick(long endTick) {
        this.endTick = endTick;
    }

    public RunParams params() {
        return params;
    }

    public Collection<RunMember> members() {
        return Collections.unmodifiableCollection(members.values());
    }

    @Nullable
    public RunMember member(UUID playerId) {
        return members.get(playerId);
    }

    void addMember(RunMember member) {
        members.put(member.playerId(), member);
    }

    public boolean hasMemberInside() {
        for (RunMember member : members.values()) {
            if (member.isInside()) {
                return true;
            }
        }
        return false;
    }

    public List<ExtractionPoint> extractionPoints() {
        return Collections.unmodifiableList(extractionPoints);
    }

    void addExtractionPoint(ExtractionPoint point) {
        extractionPoints.add(point);
    }

    Map<UUID, Integer> channelTicks() {
        return channelTicks;
    }

    public int channelTicksOf(UUID playerId) {
        return channelTicks.getOrDefault(playerId, 0);
    }

    public int remainingTicks(long now) {
        return (int) Math.max(0L, Math.min(Integer.MAX_VALUE, endTick - now));
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Id", id);
        tag.putInt("Slot", slot);
        if (teamId != null) {
            tag.putUUID("Team", teamId);
        }
        tag.put("Origin", NbtUtils.writeBlockPos(origin));
        tag.put("Spawn", NbtUtils.writeBlockPos(spawn));
        tag.putLong("Start", startTick);
        tag.putLong("End", endTick);
        tag.put("Params", params.save());
        ListTag memberList = new ListTag();
        for (RunMember member : members.values()) {
            memberList.add(member.save());
        }
        tag.put("Members", memberList);
        ListTag pointList = new ListTag();
        for (ExtractionPoint point : extractionPoints) {
            pointList.add(point.save());
        }
        tag.put("ExtractionPoints", pointList);
        return tag;
    }

    public static DungeonRun load(CompoundTag tag) {
        DungeonRun run = new DungeonRun(
                tag.getInt("Id"),
                tag.getInt("Slot"),
                tag.hasUUID("Team") ? tag.getUUID("Team") : null,
                NbtUtils.readBlockPos(tag, "Origin").orElse(BlockPos.ZERO),
                NbtUtils.readBlockPos(tag, "Spawn").orElse(BlockPos.ZERO),
                tag.getLong("Start"),
                tag.getLong("End"),
                RunParams.load(tag.getCompound("Params")));
        for (Tag raw : tag.getList("Members", Tag.TAG_COMPOUND)) {
            RunMember member = RunMember.load((CompoundTag) raw);
            if (member != null) {
                run.addMember(member);
            }
        }
        for (Tag raw : tag.getList("ExtractionPoints", Tag.TAG_COMPOUND)) {
            run.addExtractionPoint(ExtractionPoint.load((CompoundTag) raw));
        }
        return run;
    }
}
