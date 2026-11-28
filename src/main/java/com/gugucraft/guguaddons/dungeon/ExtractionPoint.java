package com.gugucraft.guguaddons.dungeon;

import java.util.Locale;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;

/**
 * An extraction point of a run (D7). {@code pos} is the extraction block the player stands on.
 *
 * <ul>
 * <li>{@link Condition#NONE}: always open.</li>
 * <li>{@link Condition#SWITCH}: opens once an extraction switch in the same room is pulled.</li>
 * <li>{@link Condition#KEYCARD}: opens once someone uses the extraction keycard on it.</li>
 * <li>{@link Condition#TIMED}: open in a recurring window ({@code timed_open_seconds} out of every
 * {@code timed_cycle_seconds}, shifted by {@code timedOffset}).</li>
 * </ul>
 */
public final class ExtractionPoint {
    public enum Condition {
        NONE,
        SWITCH,
        KEYCARD,
        TIMED;

        public static Condition parse(String name) {
            try {
                return valueOf(name.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return NONE;
            }
        }
    }

    private final BlockPos pos;
    private final Condition condition;
    private final int timedOffset;
    private boolean unlocked;
    // Extraction waves (D7) and the last open state seen. Not saved: a server restart settles every run anyway.
    private long waveStart = Long.MIN_VALUE;
    private boolean secondWave;
    @Nullable
    private Boolean lastOpen;

    public ExtractionPoint(BlockPos pos, Condition condition, int timedOffset) {
        this.pos = pos.immutable();
        this.condition = condition;
        this.timedOffset = timedOffset;
    }

    public BlockPos pos() {
        return pos;
    }

    public Condition condition() {
        return condition;
    }

    public boolean unlocked() {
        return unlocked;
    }

    void unlock() {
        unlocked = true;
    }

    /** Records the point's current open state; true if it changed since the last call. */
    boolean updateOpen(boolean open) {
        boolean changed = lastOpen != null && lastOpen != open;
        lastOpen = open;
        return changed;
    }

    /** Starts a wave cycle at game time {@code now}, unless the last one began less than {@code cooldown} ago. */
    boolean tryStartWave(long now, long cooldown) {
        if (waveStart != Long.MIN_VALUE && now - waveStart < cooldown) {
            return false;
        }
        waveStart = now;
        secondWave = false;
        return true;
    }

    /** The current cycle's second (halfway) wave: once per cycle, and only while the cycle lasts. */
    boolean trySecondWave(long now, long cooldown) {
        if (waveStart == Long.MIN_VALUE || secondWave || now - waveStart >= cooldown) {
            return false;
        }
        secondWave = true;
        return true;
    }

    /** Whether the point accepts extraction at the given run time (ticks since start). */
    public boolean isOpen(long runTicks, RunParams params) {
        return switch (condition) {
            case NONE -> true;
            case SWITCH, KEYCARD -> unlocked;
            case TIMED -> {
                long cycle = Math.max(20L, (long) (params.get(RunParams.TIMED_CYCLE_SECONDS) * 20.0D));
                long open = Math.max(20L, (long) (params.get(RunParams.TIMED_OPEN_SECONDS) * 20.0D));
                long phase = Math.floorMod(runTicks + timedOffset, cycle);
                yield phase >= cycle - open;
            }
        };
    }

    /** Ticks until a timed point opens (0 if open or not timed). */
    public int ticksUntilOpen(long runTicks, RunParams params) {
        if (condition != Condition.TIMED || isOpen(runTicks, params)) {
            return 0;
        }
        long cycle = Math.max(20L, (long) (params.get(RunParams.TIMED_CYCLE_SECONDS) * 20.0D));
        long open = Math.max(20L, (long) (params.get(RunParams.TIMED_OPEN_SECONDS) * 20.0D));
        long phase = Math.floorMod(runTicks + timedOffset, cycle);
        return (int) (cycle - open - phase);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.put("Pos", NbtUtils.writeBlockPos(pos));
        tag.putString("Condition", condition.name());
        tag.putInt("TimedOffset", timedOffset);
        tag.putBoolean("Unlocked", unlocked);
        return tag;
    }

    public static ExtractionPoint load(CompoundTag tag) {
        ExtractionPoint point = new ExtractionPoint(NbtUtils.readBlockPos(tag, "Pos").orElse(BlockPos.ZERO),
                Condition.parse(tag.getString("Condition")), tag.getInt("TimedOffset"));
        point.unlocked = tag.getBoolean("Unlocked");
        return point;
    }

    /** True if a player at the given position stands on this point. */
    public boolean contains(double x, double y, double z, double radius) {
        double dx = x - (pos.getX() + 0.5D);
        double dz = z - (pos.getZ() + 0.5D);
        double dy = y - (pos.getY() + 1.0D);
        return dx * dx + dz * dz <= radius * radius && dy > -1.0D && dy < 3.0D;
    }
}
