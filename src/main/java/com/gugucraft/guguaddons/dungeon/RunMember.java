package com.gugucraft.guguaddons.dungeon;

import java.util.Locale;
import java.util.UUID;

import javax.annotation.Nullable;

import net.minecraft.nbt.CompoundTag;

/** One player on a run's roster. The roster is locked when the run starts. */
public final class RunMember {
    public enum State {
        /** In the dungeon (online or offline). */
        INSIDE,
        EXTRACTED,
        DEAD;

        static State parse(String name) {
            try {
                return valueOf(name.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return INSIDE;
            }
        }
    }

    /** How a member's run ended, for the run record (D17). */
    public enum Outcome {
        EXTRACTED,
        DIED,
        /** The timer ran out with the player inside and online. */
        TIMEOUT,
        /** The timer ran out while the player was offline (settled at their next login). */
        OFFLINE_TIMEOUT,
        /** Still inside when the server restarted: settled as an extraction. */
        RESTART,
        /** Still inside when the run closed for another reason: settled as an extraction. */
        STRANDED;

        @Nullable
        static Outcome parse(String name) {
            try {
                return name.isEmpty() ? null : valueOf(name.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
    }

    private final UUID playerId;
    private final String name;
    private final ReturnPoint returnPoint;
    private State state;
    @Nullable
    private Outcome outcome;
    /** How an extracted member left: the extraction point's condition, "paid" or "command". */
    @Nullable
    private String exit;
    /** Game time the member's run ended, or -1 while inside. */
    private long endTick = -1L;
    /** The player's total play time (ticks) when the run started, for unlock pacing (D17). */
    private long playTicksAtStart;

    public RunMember(UUID playerId, String name, ReturnPoint returnPoint, State state) {
        this.playerId = playerId;
        this.name = name;
        this.returnPoint = returnPoint;
        this.state = state;
    }

    public UUID playerId() {
        return playerId;
    }

    public String name() {
        return name;
    }

    public ReturnPoint returnPoint() {
        return returnPoint;
    }

    public State state() {
        return state;
    }

    public boolean isInside() {
        return state == State.INSIDE;
    }

    void setState(State state) {
        this.state = state;
    }

    @Nullable
    public Outcome outcome() {
        return outcome;
    }

    @Nullable
    public String exit() {
        return exit;
    }

    public long endTick() {
        return endTick;
    }

    public long playTicksAtStart() {
        return playTicksAtStart;
    }

    void setPlayTicksAtStart(long playTicks) {
        this.playTicksAtStart = playTicks;
    }

    /** Records how and when the member's run ended (the state itself is set through the saved data). */
    void finish(Outcome outcome, @Nullable String exit, long endTick) {
        this.outcome = outcome;
        this.exit = exit;
        this.endTick = endTick;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Id", playerId);
        tag.putString("Name", name);
        tag.put("Return", returnPoint.save());
        tag.putString("State", state.name());
        tag.putLong("PlayTicks", playTicksAtStart);
        if (outcome != null) {
            tag.putString("Outcome", outcome.name());
            tag.putLong("EndTick", endTick);
        }
        if (exit != null) {
            tag.putString("Exit", exit);
        }
        return tag;
    }

    @Nullable
    public static RunMember load(CompoundTag tag) {
        if (!tag.hasUUID("Id")) {
            return null;
        }
        ReturnPoint returnPoint = ReturnPoint.load(tag.getCompound("Return"));
        if (returnPoint == null) {
            return null;
        }
        RunMember member = new RunMember(tag.getUUID("Id"), tag.getString("Name"), returnPoint,
                State.parse(tag.getString("State")));
        member.playTicksAtStart = tag.getLong("PlayTicks");
        Outcome outcome = Outcome.parse(tag.getString("Outcome"));
        if (outcome != null) {
            member.finish(outcome, tag.contains("Exit") ? tag.getString("Exit") : null, tag.getLong("EndTick"));
        }
        return member;
    }
}
