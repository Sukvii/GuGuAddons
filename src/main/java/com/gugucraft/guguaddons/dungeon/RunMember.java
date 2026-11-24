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

    private final UUID playerId;
    private final String name;
    private final ReturnPoint returnPoint;
    private State state;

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

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Id", playerId);
        tag.putString("Name", name);
        tag.put("Return", returnPoint.save());
        tag.putString("State", state.name());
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
        return new RunMember(tag.getUUID("Id"), tag.getString("Name"), returnPoint, State.parse(tag.getString("State")));
    }
}
