package com.gugucraft.guguaddons.dungeon;

import java.util.Locale;

import javax.annotation.Nullable;

import net.minecraft.nbt.CompoundTag;

/**
 * A run outcome that could not be applied because the player was offline (timeout while disconnected, or a server
 * restart). It is applied the next time the player logs in.
 */
public record PendingSettlement(int runId, Outcome outcome, ReturnPoint returnPoint) {

    public enum Outcome {
        EXTRACTED,
        DIED
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Run", runId);
        tag.putString("Outcome", outcome.name());
        tag.put("Return", returnPoint.save());
        return tag;
    }

    @Nullable
    public static PendingSettlement load(CompoundTag tag) {
        ReturnPoint returnPoint = ReturnPoint.load(tag.getCompound("Return"));
        if (returnPoint == null) {
            return null;
        }
        Outcome outcome;
        try {
            outcome = Outcome.valueOf(tag.getString("Outcome").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            outcome = Outcome.EXTRACTED;
        }
        return new PendingSettlement(tag.getInt("Run"), outcome, returnPoint);
    }
}
