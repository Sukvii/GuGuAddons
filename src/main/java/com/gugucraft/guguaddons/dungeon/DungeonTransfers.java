package com.gugucraft.guguaddons.dungeon;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/**
 * The only sanctioned way in and out of the dungeon dimension. Every other cross-dimension transfer of a run
 * member is cancelled (see {@link DungeonEvents#onTravelToDimension}).
 */
public final class DungeonTransfers {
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

    public static boolean isAuthorized(Entity entity) {
        return AUTHORIZED.contains(entity.getUUID());
    }
}
