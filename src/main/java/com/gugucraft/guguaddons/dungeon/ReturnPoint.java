package com.gugucraft.guguaddons.dungeon;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/** Where a player stood when entering a run. Extraction and settlement send the player back here. */
public record ReturnPoint(ResourceKey<Level> dimension, double x, double y, double z, float yRot, float xRot) {

    public static ReturnPoint of(ServerPlayer player) {
        return new ReturnPoint(player.level().dimension(), player.getX(), player.getY(), player.getZ(),
                player.getYRot(), player.getXRot());
    }

    /** Teleports the player back. Falls back to the overworld spawn if the dimension is gone. */
    public void teleport(ServerPlayer player) {
        MinecraftServer server = player.server;
        ServerLevel level = server.getLevel(dimension);
        if (level == null || DungeonDimension.is(level)) {
            teleportToWorldSpawn(player);
            return;
        }
        DungeonTransfers.teleportSafely(player, level, x, y, z, yRot, xRot);
    }

    public static void teleportToWorldSpawn(ServerPlayer player) {
        ServerLevel overworld = player.server.overworld();
        BlockPos spawn = overworld.getSharedSpawnPos();
        BlockPos safe = overworld.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn);
        DungeonTransfers.teleport(player, overworld, safe.getX() + 0.5D, safe.getY(), safe.getZ() + 0.5D,
                player.getYRot(), player.getXRot());
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Dim", dimension.location().toString());
        tag.putDouble("X", x);
        tag.putDouble("Y", y);
        tag.putDouble("Z", z);
        tag.putFloat("YRot", yRot);
        tag.putFloat("XRot", xRot);
        return tag;
    }

    @Nullable
    public static ReturnPoint load(CompoundTag tag) {
        ResourceLocation dim = ResourceLocation.tryParse(tag.getString("Dim"));
        if (dim == null) {
            return null;
        }
        return new ReturnPoint(ResourceKey.create(Registries.DIMENSION, dim), tag.getDouble("X"), tag.getDouble("Y"),
                tag.getDouble("Z"), tag.getFloat("YRot"), tag.getFloat("XRot"));
    }
}
