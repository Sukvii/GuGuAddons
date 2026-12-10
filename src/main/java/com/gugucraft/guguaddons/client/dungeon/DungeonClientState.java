package com.gugucraft.guguaddons.client.dungeon;

import java.util.List;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.dungeon.net.DungeonDownedS2CPayload;
import com.gugucraft.guguaddons.dungeon.net.DungeonLoadS2CPayload;
import com.gugucraft.guguaddons.dungeon.net.DungeonStateS2CPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Pose;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Client copy of the local player's run state, counted down locally between server updates. */
@EventBusSubscriber(modid = GuGuAddons.MODID, value = Dist.CLIENT)
public final class DungeonClientState {
    private static long clientTicks;
    private static int runId;
    private static long endTick;
    private static List<DungeonStateS2CPayload.Point> extractionPoints = List.of();
    private static long pointsReceivedTick;
    private static long channelStartTick;
    private static int channelTotal;
    /** Progress the channel is held at while the player is being hurt, or -1 while it runs. */
    private static int channelHeldAt = -1;
    private static float load;
    private static float capacity;
    /** Downed (D15): client tick the local player bleeds out at, or -1 when not down. */
    private static long bleedEndTick = -1L;
    /** Bleed ticks left while the timer is held, or -1 while it runs. */
    private static int bleedHeldAt = -1;
    private static DungeonDownedS2CPayload.Channel reviveChannel = DungeonDownedS2CPayload.Channel.NONE;
    private static long reviveStartTick;
    private static List<DungeonDownedS2CPayload.Teammate> downedTeammates = List.of();
    private static long downedReceivedTick;
    /** Whether this state forced the crawling pose on the local player, so only that is undone. */
    private static boolean poseForced;

    private DungeonClientState() {
    }

    public static void apply(DungeonStateS2CPayload payload) {
        runId = payload.runId();
        if (runId == 0) {
            reset();
            return;
        }
        endTick = clientTicks + payload.remainingTicks();
        extractionPoints = List.copyOf(payload.extractionPoints());
        pointsReceivedTick = clientTicks;
        channelTotal = payload.channelTotal();
        channelStartTick = clientTicks - payload.channelTicks();
        channelHeldAt = payload.channelPaused() ? payload.channelTicks() : -1;
    }

    public static void applyDowned(DungeonDownedS2CPayload payload) {
        boolean down = payload.bleedTicks() >= 0;
        bleedEndTick = down ? clientTicks + payload.bleedTicks() : -1L;
        bleedHeldAt = down && payload.bleedHeld() ? payload.bleedTicks() : -1;
        reviveChannel = payload.channel();
        reviveStartTick = clientTicks - reviveChannel.ticks();
        downedTeammates = List.copyOf(payload.downed());
        downedReceivedTick = clientTicks;
        setCrawling(down);
    }

    /** The server forces the crawl on its side; the local player works out its own pose, so it is forced here too. */
    private static void setCrawling(boolean crawling) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (crawling) {
            if (player != null) {
                player.setForcedPose(Pose.SWIMMING);
                poseForced = true;
            }
        } else if (poseForced) {
            if (player != null && player.getForcedPose() == Pose.SWIMMING) {
                player.setForcedPose(null);
            }
            poseForced = false;
        }
    }

    public static void applyLoad(DungeonLoadS2CPayload payload) {
        load = payload.load();
        capacity = payload.capacity();
    }

    /** Loot load, or a negative value when there is none to show. */
    public static float load() {
        return isActive() && capacity > 0.0F ? load : -1.0F;
    }

    public static float capacity() {
        return capacity;
    }

    /** Over the carrying capacity: no sprinting (LocalPlayerSprintMixin). */
    public static boolean overloaded() {
        return isActive() && capacity > 0.0F && load > capacity;
    }

    private static void reset() {
        runId = 0;
        endTick = 0;
        extractionPoints = List.of();
        channelTotal = 0;
        channelHeldAt = -1;
        load = 0.0F;
        capacity = 0.0F;
        resetDowned();
    }

    private static void resetDowned() {
        bleedEndTick = -1L;
        bleedHeldAt = -1;
        reviveChannel = DungeonDownedS2CPayload.Channel.NONE;
        downedTeammates = List.of();
        setCrawling(false);
    }

    /** Whether the local player is down. */
    public static boolean downed() {
        return bleedEndTick >= 0L;
    }

    /** Ticks until the local player bleeds out (held or counted down since the last update). */
    public static int bleedTicks() {
        return bleedHeldAt >= 0 ? bleedHeldAt : (int) Math.max(0L, bleedEndTick - clientTicks);
    }

    public static boolean bleedHeld() {
        return bleedHeldAt >= 0;
    }

    /** The revive the local player takes part in, either side. */
    public static DungeonDownedS2CPayload.Channel reviveChannel() {
        return reviveChannel;
    }

    /** Revive progress 0..1, or -1 when there is none. */
    public static float reviveProgress(float partialTick) {
        if (!reviveChannel.active()) {
            return -1.0F;
        }
        float elapsed = reviveChannel.paused() ? reviveChannel.ticks() : clientTicks - reviveStartTick + partialTick;
        return Math.min(1.0F, Math.max(0.0F, elapsed / reviveChannel.total()));
    }

    public static List<DungeonDownedS2CPayload.Teammate> downedTeammates() {
        return downedTeammates;
    }

    /** A downed teammate's bleed ticks, counted down since the last update unless held. */
    public static int bleedTicks(DungeonDownedS2CPayload.Teammate teammate) {
        return teammate.held() ? teammate.bleedTicks()
                : (int) Math.max(0L, teammate.bleedTicks() - (clientTicks - downedReceivedTick));
    }

    public static boolean isActive() {
        return runId != 0;
    }

    public static int remainingTicks() {
        return (int) Math.max(0L, endTick - clientTicks);
    }

    public static List<DungeonStateS2CPayload.Point> extractionPoints() {
        return extractionPoints;
    }

    /** Ticks until a timed point opens, counted down since the last update. */
    public static int opensIn(DungeonStateS2CPayload.Point point) {
        return (int) Math.max(0L, point.opensIn() - (clientTicks - pointsReceivedTick));
    }

    /** Extraction channel progress 0..1, or -1 when not channeling. */
    public static float channelProgress(float partialTick) {
        if (channelTotal <= 0) {
            return -1.0F;
        }
        float elapsed = channelHeldAt >= 0 ? channelHeldAt : clientTicks - channelStartTick + partialTick;
        return Math.min(1.0F, Math.max(0.0F, elapsed / channelTotal));
    }

    /** Whether the extraction channel is held because the player is being hurt. */
    public static boolean channelPaused() {
        return channelTotal > 0 && channelHeldAt >= 0;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != null && !minecraft.isPaused()) {
            clientTicks++;
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }
}
