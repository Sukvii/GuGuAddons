package com.gugucraft.guguaddons.dungeon;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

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
    /** Permit modifiers the run was opened with, in the order they were applied (for the run record, D17). */
    private final List<ResourceLocation> modifiers;
    /** Wall-clock start (epoch millis), for the run record (D17). */
    private final long startedAt;
    private final Map<UUID, RunMember> members = new LinkedHashMap<>();
    private final List<ExtractionPoint> extractionPoints = new ArrayList<>();

    /** Extraction channel progress per player, in ticks. Not saved: a restart settles the run anyway. */
    private final Map<UUID, Integer> channelTicks = new HashMap<>();
    /** Times each player stood up again after being downed (D15). Not saved, like the channels. */
    private final Map<UUID, Integer> revives = new HashMap<>();
    /** Players who used their one self-rescue of the run (D15). Not saved. */
    private final Set<UUID> selfRescued = new HashSet<>();

    public DungeonRun(int id, int slot, @Nullable UUID teamId, BlockPos origin, BlockPos spawn, long startTick,
            long endTick, RunParams params, List<ResourceLocation> modifiers, long startedAt) {
        this.id = id;
        this.slot = slot;
        this.teamId = teamId;
        this.origin = origin;
        this.spawn = spawn;
        this.startTick = startTick;
        this.endTick = endTick;
        this.params = params;
        this.modifiers = List.copyOf(modifiers);
        this.startedAt = startedAt;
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

    public List<ResourceLocation> modifiers() {
        return modifiers;
    }

    public long startedAt() {
        return startedAt;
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

    /** Counts one more revive of the player and returns the new count. */
    int addRevive(UUID playerId) {
        return revives.merge(playerId, 1, Integer::sum);
    }

    public boolean hasSelfRescued(UUID playerId) {
        return selfRescued.contains(playerId);
    }

    void markSelfRescued(UUID playerId) {
        selfRescued.add(playerId);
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
        ListTag modifierList = new ListTag();
        for (ResourceLocation modifier : modifiers) {
            modifierList.add(StringTag.valueOf(modifier.toString()));
        }
        tag.put("Modifiers", modifierList);
        tag.putLong("StartedAt", startedAt);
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
        List<ResourceLocation> modifiers = new ArrayList<>();
        for (Tag raw : tag.getList("Modifiers", Tag.TAG_STRING)) {
            ResourceLocation modifier = ResourceLocation.tryParse(raw.getAsString());
            if (modifier != null) {
                modifiers.add(modifier);
            }
        }
        DungeonRun run = new DungeonRun(
                tag.getInt("Id"),
                tag.getInt("Slot"),
                tag.hasUUID("Team") ? tag.getUUID("Team") : null,
                NbtUtils.readBlockPos(tag, "Origin").orElse(BlockPos.ZERO),
                NbtUtils.readBlockPos(tag, "Spawn").orElse(BlockPos.ZERO),
                tag.getLong("Start"),
                tag.getLong("End"),
                RunParams.load(tag.getCompound("Params")),
                modifiers,
                tag.getLong("StartedAt"));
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
