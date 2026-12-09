package com.gugucraft.guguaddons.dungeon;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.gugucraft.guguaddons.GuGuAddons;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/**
 * Channels pause while their player is being hurt (D7): extraction now, reviving later (D15). Every hit inside a run
 * holds the player's channels for the run's {@code channel_hurt_pause_seconds}; progress is kept, so steady fire stalls
 * a channel and a stray hit only slows it down.
 */
@EventBusSubscriber(modid = GuGuAddons.MODID)
public final class ChannelPause {
    /** Game time until which each player's channels are held. */
    private static final Map<UUID, Long> PAUSED_UNTIL = new HashMap<>();

    private ChannelPause() {
    }

    /** Whether the player's channels are held at this game time ({@link DungeonManager#now}). */
    public static boolean isPaused(UUID playerId, long now) {
        Long until = PAUSED_UNTIL.get(playerId);
        if (until == null) {
            return false;
        }
        if (now >= until) {
            PAUSED_UNTIL.remove(playerId);
            return false;
        }
        return true;
    }

    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getNewDamage() <= 0.0F
                || !DungeonDimension.is(player.level())) {
            return;
        }
        DungeonRun run = DungeonSavedData.get(player.server).runOf(player.getUUID());
        if (run == null) {
            return;
        }
        long ticks = Math.round(run.params().get(RunParams.CHANNEL_HURT_PAUSE_SECONDS) * 20.0D);
        if (ticks > 0L) {
            PAUSED_UNTIL.put(player.getUUID(), DungeonManager.now(player.server) + ticks);
        }
    }
}
