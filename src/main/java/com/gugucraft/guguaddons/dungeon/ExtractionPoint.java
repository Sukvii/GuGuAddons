package com.gugucraft.guguaddons.dungeon;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;

/**
 * An extraction point of a run. {@code pos} is the block the player stands on top of (the pad centre).
 * Conditional points (keys, switches, time windows) come with the full map generation.
 */
public record ExtractionPoint(BlockPos pos) {

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.put("Pos", NbtUtils.writeBlockPos(pos));
        return tag;
    }

    public static ExtractionPoint load(CompoundTag tag) {
        return new ExtractionPoint(NbtUtils.readBlockPos(tag, "Pos").orElse(BlockPos.ZERO));
    }

    /** True if a player at the given position stands on this point. */
    public boolean contains(double x, double y, double z, double radius) {
        double dx = x - (pos.getX() + 0.5D);
        double dz = z - (pos.getZ() + 0.5D);
        double dy = y - (pos.getY() + 1.0D);
        return dx * dx + dz * dz <= radius * radius && dy > -1.0D && dy < 3.0D;
    }
}
