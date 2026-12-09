package com.gugucraft.guguaddons.client.dungeon;

import java.util.List;
import java.util.Locale;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.dungeon.DungeonManager;
import com.gugucraft.guguaddons.dungeon.net.DungeonStateS2CPayload;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * Run HUD: time left, direction, distance and state of each extraction point (top left), carried load (bottom
 * left), extraction channel bar (yellow bar and label while a hit holds it). Registered from {@code GuGuAddonsClient}.
 */
public final class DungeonHud {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID,
            "expedition_hud");
    private static final ResourceLocation TIMER_BG = texture("hud_timer_bg");
    private static final ResourceLocation POINT_OPEN = texture("hud_extraction_open");
    private static final ResourceLocation POINT_CONDITIONAL = texture("hud_extraction_conditional");
    private static final ResourceLocation POINT_CLOSED = texture("hud_extraction_closed");
    private static final ResourceLocation LOAD_ICON = texture("hud_load");
    /** Top half: empty bar; bottom half: its fill. */
    private static final ResourceLocation CHANNEL_BAR = texture("hud_channel_bar");
    /** Same layout, yellow fill: the channel is held by a hit. */
    private static final ResourceLocation CHANNEL_BAR_PAUSED = texture("hud_channel_bar_paused");
    private static final int TIMER_W = 68;
    private static final int BAR_W = 122;
    private static final int BAR_INNER_W = 118;
    private static final int LINE_H = 17;
    private static final int LOAD_BAR_W = 60;
    /** Gap between the load line and the screen's left and bottom edges. */
    private static final int LOAD_MARGIN = 6;
    private static final String[] ARROWS = { "\u2191", "\u2197", "\u2192", "\u2198", "\u2193", "\u2199",
            "\u2190", "\u2196" };

    private static final int CONDITION_TIMED = 3;
    private static final String[] CONDITION_KEYS = { "open", "switch", "keycard", "timed" };

    private DungeonHud() {
    }

    /** Whole numbers without decimals, others with one. */
    private static String number(float value) {
        return value == Math.rint(value) ? String.valueOf((int) value)
                : String.format(Locale.ROOT, "%.1f", value);
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID, "textures/gui/" + name + ".png");
    }

    public static void onRegisterGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.BOSS_OVERLAY, LAYER_ID, DungeonHud::render);
    }

    private static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.options.hideGui || !DungeonClientState.isActive()) {
            return;
        }
        Font font = minecraft.font;
        int x = 6;
        int y = 6;

        int remaining = DungeonClientState.remainingTicks();
        int timeColor = remaining <= 20 * 60 ? 0xFF5555 : remaining <= 20 * 300 ? 0xFFAA00 : 0xFFFFFF;
        graphics.blit(TIMER_BG, x, y, 0, 0, TIMER_W, 16, TIMER_W, 16);
        graphics.drawString(font, DungeonManager.formatTime(remaining), x + 18, y + 4, timeColor, true);
        y += 20;

        List<DungeonStateS2CPayload.Point> points = DungeonClientState.extractionPoints();
        for (int i = 0; i < points.size(); i++) {
            DungeonStateS2CPayload.Point point = points.get(i);
            BlockPos pos = point.pos();
            double dx = pos.getX() + 0.5D - player.getX();
            double dy = pos.getY() + 1.0D - player.getY();
            double dz = pos.getZ() + 0.5D - player.getZ();
            int distance = Mth.floor(Math.sqrt(dx * dx + dy * dy + dz * dz));
            double targetYaw = Math.toDegrees(Math.atan2(-dx, dz));
            double relative = Mth.wrapDegrees(targetYaw - player.getYRot());
            String arrow = ARROWS[Math.floorMod((int) Math.round(relative / 45.0D), ARROWS.length)];
            Component status;
            int color;
            ResourceLocation icon;
            if (point.open()) {
                status = Component.translatable("hud.guguaddons.expedition.status.open");
                color = 0xA0FFA0;
                icon = POINT_OPEN;
            } else if (point.condition() == CONDITION_TIMED) {
                status = Component.translatable("hud.guguaddons.expedition.status.timed",
                        DungeonManager.formatTime(DungeonClientState.opensIn(point)));
                color = 0xFF8FA0;
                icon = POINT_CLOSED;
            } else {
                status = Component.translatable("hud.guguaddons.expedition.status." + CONDITION_KEYS[Math.min(
                        point.condition(), CONDITION_KEYS.length - 1)]);
                color = 0xFFD080;
                icon = POINT_CONDITIONAL;
            }
            graphics.blit(icon, x, y, 0, 0, 16, 16, 16, 16);
            Component line = Component.translatable("hud.guguaddons.expedition.extraction_point", i + 1,
                    Component.literal(arrow), distance, status);
            graphics.drawString(font, line, x + 18, y + 4, color, true);
            y += LINE_H;
        }

        float load = DungeonClientState.load();
        if (load >= 0.0F) {
            float capacity = DungeonClientState.capacity();
            float ratio = load / capacity;
            int color = ratio > 1.0F ? 0xFF5555 : ratio > 0.5F ? 0xFFD080 : 0xFFFFFF;
            Component line = Component.translatable(ratio > 1.0F ? "hud.guguaddons.expedition.load.overloaded"
                    : "hud.guguaddons.expedition.load", number(load), number(capacity));
            // Bottom-left corner, level with the hotbar; on narrow screens one row up, clear of the offhand slot.
            int lineW = 18 + Math.max(font.width(line), LOAD_BAR_W);
            int offhandLeft = graphics.guiWidth() / 2 - 91 - 29;
            int loadY = graphics.guiHeight() - LOAD_MARGIN - 16;
            if (LOAD_MARGIN + lineW > offhandLeft - 2) {
                loadY -= LINE_H + 3;
            }
            graphics.blit(LOAD_ICON, LOAD_MARGIN, loadY, 0, 0, 16, 16, 16, 16);
            graphics.drawString(font, line, LOAD_MARGIN + 18, loadY + 4, color, true);
            int barTop = loadY + 14;
            graphics.fill(LOAD_MARGIN + 18, barTop, LOAD_MARGIN + 18 + LOAD_BAR_W, barTop + 2, 0x80000000);
            int fill = Mth.clamp(Mth.floor(LOAD_BAR_W * ratio), 0, LOAD_BAR_W);
            if (fill > 0) {
                graphics.fill(LOAD_MARGIN + 18, barTop, LOAD_MARGIN + 18 + fill, barTop + 2, 0xFF000000 | color);
            }
        }

        float progress = DungeonClientState.channelProgress(deltaTracker.getGameTimeDeltaPartialTick(false));
        if (progress >= 0.0F) {
            int left = (graphics.guiWidth() - BAR_W) / 2;
            int top = graphics.guiHeight() - 72;
            graphics.blit(CHANNEL_BAR, left, top, 0, 0, BAR_W, 8, BAR_W, 16);
            boolean paused = DungeonClientState.channelPaused();
            int fill = Mth.clamp(Mth.floor(BAR_INNER_W * progress), 0, BAR_INNER_W);
            if (fill > 0) {
                graphics.blit(paused ? CHANNEL_BAR_PAUSED : CHANNEL_BAR, left + 2, top + 2, 2, 10, fill, 4, BAR_W, 16);
            }
            // While a hit holds the channel, the label says so in place of "extracting".
            Component label = Component.translatable(paused ? "hud.guguaddons.expedition.extracting_paused"
                    : "hud.guguaddons.expedition.extracting");
            graphics.drawCenteredString(font, label, graphics.guiWidth() / 2, top - 11, paused ? 0xFBCC68 : 0xFFFFFF);
        }
    }
}
