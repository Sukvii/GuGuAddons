package com.gugucraft.guguaddons.dungeon;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The only sanctioned way in and out of the dungeon dimension. Every other cross-dimension transfer of a run
 * member is cancelled (see {@link DungeonEvents#onTravelToDimension}).
 */
public final class DungeonTransfers {
    /** How far (horizontally) around a blocked target to look for room. */
    private static final int SEARCH_RADIUS = 4;
    /** Vertical offsets tried at every column, nearest first. */
    private static final int[] SEARCH_DY = { 0, 1, -1, 2, -2 };

    private static final Set<UUID> AUTHORIZED = new HashSet<>();

    private DungeonTransfers() {
    }

    /** Teleports only the player: passengers are ejected and vehicles left behind. */
    public static void teleport(ServerPlayer player, ServerLevel level, double x, double y, double z, float yRot,
            float xRot) {
        player.ejectPassengers();
        player.stopRiding();
        UUID id = player.getUUID();
        AUTHORIZED.add(id);
        try {
            player.teleportTo(level, x, y, z, yRot, xRot);
        } finally {
            AUTHORIZED.remove(id);
        }
        player.resetFallDistance();
    }

    /**
     * Like {@link #teleport}, but if the player would end up inside blocks there (something was built on a return
     * point, a crowded start) they go to the nearest spot around it with room and a floor instead. The target is
     * kept when nothing better is found.
     */
    public static void teleportSafely(ServerPlayer player, ServerLevel level, double x, double y, double z,
            float yRot, float xRot) {
        Vec3 spot = findRoom(player, level, x, y, z);
        teleport(player, level, spot.x, spot.y, spot.z, yRot, xRot);
    }

    private static Vec3 findRoom(ServerPlayer player, ServerLevel level, double x, double y, double z) {
        // Load the target chunk first: collision checks treat unloaded chunks as empty.
        level.getChunk(Mth.floor(x) >> 4, Mth.floor(z) >> 4);
        EntityDimensions size = player.getDimensions(Pose.STANDING);
        if (level.noCollision(player, size.makeBoundingBox(x, y, z))) {
            return new Vec3(x, y, z);
        }
        BlockPos origin = BlockPos.containing(x, y, z);
        for (int ring = 0; ring <= SEARCH_RADIUS; ring++) {
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dz = -ring; dz <= ring; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) {
                        continue;
                    }
                    for (int dy : SEARCH_DY) {
                        BlockPos pos = origin.offset(dx, dy, dz);
                        if (fits(player, level, size, pos)) {
                            return Vec3.atBottomCenterOf(pos);
                        }
                    }
                }
            }
        }
        return new Vec3(x, y, z);
    }

    private static boolean fits(ServerPlayer player, ServerLevel level, EntityDimensions size, BlockPos pos) {
        if (!level.hasChunkAt(pos)) {
            return false;
        }
        AABB box = size.makeBoundingBox(Vec3.atBottomCenterOf(pos));
        BlockPos below = pos.below();
        return level.noCollision(player, box) && !level.containsAnyLiquid(box)
                && !level.getBlockState(below).getCollisionShape(level, below).isEmpty();
    }

    public static boolean isAuthorized(Entity entity) {
        return AUTHORIZED.contains(entity.getUUID());
    }
}
