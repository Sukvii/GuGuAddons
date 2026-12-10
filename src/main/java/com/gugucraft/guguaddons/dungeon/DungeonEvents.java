package com.gugucraft.guguaddons.dungeon;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.config.Config;
import com.gugucraft.guguaddons.dungeon.gen.ActiveLayouts;
import com.gugucraft.guguaddons.dungeon.loot.LootMarks;
import com.gugucraft.guguaddons.mixin.DelegateBorderChangeListenerAccessor;
import com.gugucraft.guguaddons.mixin.WorldBorderAccessor;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.border.BorderChangeListener;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerSetSpawnEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = GuGuAddons.MODID)
public final class DungeonEvents {
    private static boolean wipedThisStart;

    private DungeonEvents() {
    }

    /* ---------------------------------------------------------------- server lifecycle */

    /** Runs before the levels load: drop last session's dungeon chunks. */
    @SubscribeEvent
    public static void onServerAboutToStart(ServerAboutToStartEvent event) {
        wipedThisStart = false;
        if (!Config.isDungeonWipeOnStartup()) {
            return;
        }
        MinecraftServer server = event.getServer();
        Path folder = DimensionType.getStorageFolder(DungeonDimension.LEVEL, server.getWorldPath(LevelResource.ROOT));
        if (!Files.isDirectory(folder)) {
            wipedThisStart = true;
            return;
        }
        try (Stream<Path> paths = Files.walk(folder)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
            wipedThisStart = true;
            GuGuAddons.LOGGER.info("Wiped dungeon dimension folder {}", folder);
        } catch (IOException e) {
            GuGuAddons.LOGGER.error("Failed to wipe dungeon dimension folder {}", folder, e);
        }
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        MinecraftServer server = event.getServer();
        DungeonManager.settleAllOnStartup(server, wipedThisStart);
        InventoryBackups.sweepOld(server);
        detachWorldBorder(server);
    }

    @SubscribeEvent
    public static void onServerStopping(net.neoforged.neoforge.event.server.ServerStoppingEvent event) {
        DungeonBoarding.clear(event.getServer());
        DungeonDowned.clear();
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        DungeonExtraction.clear();
        DungeonMobs.clear();
        ActiveLayouts.clear();
    }

    /**
     * Secondary levels mirror the overworld border. Slots sit far from the origin, so the dungeon gets its own,
     * maximum-size border instead.
     */
    private static void detachWorldBorder(MinecraftServer server) {
        ServerLevel dungeon = DungeonDimension.get(server);
        if (dungeon == null) {
            return;
        }
        WorldBorder dungeonBorder = dungeon.getWorldBorder();
        WorldBorder overworldBorder = server.overworld().getWorldBorder();
        for (BorderChangeListener listener : ((WorldBorderAccessor) overworldBorder).guguaddons$getListeners()
                .toArray(new BorderChangeListener[0])) {
            if (listener instanceof BorderChangeListener.DelegateBorderChangeListener
                    && ((DelegateBorderChangeListenerAccessor) listener).guguaddons$getWorldBorder() == dungeonBorder) {
                overworldBorder.removeListener(listener);
            }
        }
        dungeonBorder.applySettings(WorldBorder.DEFAULT_SETTINGS);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        DungeonBoarding.tick(server);
        DungeonManager.tick(server);
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        DungeonCommands.register(event.getDispatcher());
    }

    /* ---------------------------------------------------------------- players */

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            try {
                DungeonManager.onPlayerLoggedIn(player);
            } catch (RuntimeException e) {
                GuGuAddons.LOGGER.error("Failed to restore dungeon state for {}", player.getGameProfile().getName(), e);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && DungeonManager.runOf(player) != null) {
            InventoryBackups.create(player, InventoryBackups.Kind.LOGOUT);
        }
    }

    /** Only the entrance and extraction move players in and out of the dungeon. */
    @SubscribeEvent
    public static void onTravelToDimension(EntityTravelToDimensionEvent event) {
        Entity entity = event.getEntity();
        boolean toDungeon = DungeonDimension.is(event.getDimension());
        boolean fromDungeon = DungeonDimension.is(entity.level());
        if (toDungeon == fromDungeon || DungeonTransfers.isAuthorized(entity)) {
            return;
        }
        if (toDungeon) {
            if (entity instanceof ServerPlayer player && player.hasPermissions(2)) {
                return;
            }
            event.setCanceled(true);
            if (entity instanceof ServerPlayer player) {
                player.displayClientMessage(Component.translatable("message.guguaddons.expedition.travel.enter_blocked")
                        .withStyle(ChatFormatting.RED), true);
            }
            return;
        }
        if (entity instanceof ServerPlayer player && DungeonManager.runOf(player) != null) {
            event.setCanceled(true);
            player.displayClientMessage(Component.translatable("message.guguaddons.expedition.travel.leave_blocked")
                    .withStyle(ChatFormatting.RED), true);
        }
    }

    @SubscribeEvent
    public static void onSetSpawn(PlayerSetSpawnEvent event) {
        if (DungeonDimension.is(event.getSpawnLevel()) && event.getNewSpawn() != null) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onCanSleep(CanPlayerSleepEvent event) {
        if (DungeonDimension.is(event.getLevel())) {
            event.setProblem(Player.BedSleepingProblem.NOT_POSSIBLE_HERE);
        }
    }

    /* ---------------------------------------------------------------- world */

    /** No natural spawning in the dungeon: mobs come from the run's own spawners. */
    @SubscribeEvent
    public static void onPotentialSpawns(LevelEvent.PotentialSpawns event) {
        if (event.getLevel() instanceof ServerLevel level && DungeonDimension.is(level)) {
            event.setCanceled(true);
        }
    }

    /** Items appearing in the dungeon (mob/block drops, spawner rewards) become loot of the run owning the spot. */
    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() || !(event.getEntity() instanceof ItemEntity item)
                || !(event.getLevel() instanceof ServerLevel level) || !DungeonDimension.is(level)) {
            return;
        }
        if (item.getOwner() instanceof Player) {
            // Dropped by a player: keeps whatever mark it already has.
            return;
        }
        if (LootMarks.isMarked(item.getItem())) {
            return;
        }
        int runId = DungeonManager.runIdAt(level.getServer(), item.position());
        if (runId > 0) {
            var stack = item.getItem().copy();
            LootMarks.mark(stack, runId);
            item.setItem(stack);
        }
    }
}
