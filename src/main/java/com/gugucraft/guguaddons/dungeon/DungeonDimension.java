package com.gugucraft.guguaddons.dungeon;

import javax.annotation.Nullable;

import com.gugucraft.guguaddons.GuGuAddons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The single dungeon dimension. Every run gets its own slot: a square region far away from every other slot
 * (see {@link #slotOrigin(int)}). The dimension is never meant to persist: it is wiped on server start, since all
 * runs still open at that point are settled as successful extractions.
 */
public final class DungeonDimension {
    public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID, "expedition"));
    public static final ResourceKey<DamageType> TIMEOUT_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID, "expedition_timeout"));

    /** Distance between the centres of two neighbouring slots. Far beyond any view distance. */
    public static final int SLOT_PITCH = 4096;
    /** Slots form a GRID x GRID square centred on the origin. */
    public static final int SLOT_GRID = 64;
    public static final int SLOT_COUNT = SLOT_GRID * SLOT_GRID;
    /** Half the width of the area a run may use around its slot origin. */
    public static final int SLOT_HALF_EXTENT = 1536;
    /** Floor level of the start room. */
    public static final int BASE_Y = 64;

    private DungeonDimension() {
    }

    public static boolean is(@Nullable Level level) {
        return level != null && LEVEL.equals(level.dimension());
    }

    public static boolean is(@Nullable ResourceKey<Level> dimension) {
        return LEVEL.equals(dimension);
    }

    @Nullable
    public static ServerLevel get(MinecraftServer server) {
        return server.getLevel(LEVEL);
    }

    public static BlockPos slotOrigin(int slot) {
        int gx = Math.floorMod(slot, SLOT_GRID) - SLOT_GRID / 2;
        int gz = Math.floorDiv(slot, SLOT_GRID) - SLOT_GRID / 2;
        return new BlockPos(gx * SLOT_PITCH, BASE_Y, gz * SLOT_PITCH);
    }

    /** Returns the slot whose area contains the given position, or -1. */
    public static int slotAt(double x, double z) {
        int gx = (int) Math.floor((x + SLOT_PITCH / 2.0D) / SLOT_PITCH) + SLOT_GRID / 2;
        int gz = (int) Math.floor((z + SLOT_PITCH / 2.0D) / SLOT_PITCH) + SLOT_GRID / 2;
        if (gx < 0 || gx >= SLOT_GRID || gz < 0 || gz >= SLOT_GRID) {
            return -1;
        }
        int slot = gz * SLOT_GRID + gx;
        BlockPos origin = slotOrigin(slot);
        if (Math.abs(x - origin.getX()) > SLOT_HALF_EXTENT || Math.abs(z - origin.getZ()) > SLOT_HALF_EXTENT) {
            return -1;
        }
        return slot;
    }

    public static int slotAt(Vec3 pos) {
        return slotAt(pos.x, pos.z);
    }

    public static int slotAt(BlockPos pos) {
        return slotAt(pos.getX() + 0.5D, pos.getZ() + 0.5D);
    }
}
