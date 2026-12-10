package com.gugucraft.guguaddons.client.dungeon;

import java.util.List;
import java.util.Locale;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.dungeon.DungeonManager;
import com.gugucraft.guguaddons.dungeon.net.DungeonDownedS2CPayload;
import com.gugucraft.guguaddons.dungeon.net.DungeonStateS2CPayload;
import com.gugucraft.guguaddons.item.RevivalInjectorItem;
import com.gugucraft.guguaddons.registry.ModItems;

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
 * Run HUD: time left, direction, distance and state of each extraction point and each downed teammate (top left),
 * carried load (bottom left), extraction and revive channel bars (yellow bar and label while a hit holds them). While
 * the player is down (D15): bleed timer and hints under the crosshair, the revive or injection bar. Registered from
 * {@code GuGuAddonsClient}.
 */
public final class DungeonHud {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID,
            "expedition_hud");
    private static final ResourceLocation TIMER_BG = texture("hud_timer_bg");
    private static final ResourceLocation POINT_OPEN = texture("hud_extraction_open");
    private static final ResourceLocation POINT_CONDITIONAL = texture("hud_extraction_conditional");
    private static final ResourceLocation POINT_CLOSED = texture("hud_extraction_closed");
    private static final ResourceLocation LOAD_ICON = texture("hud_load");
    private static final ResourceLocation DOWNED_ICON = texture("hud_downed");
    /** Top half: empty bar; bottom half: its fill. */
    private static final ResourceLocation CHANNEL_BAR = texture("hud_channel_bar");
    /** Same layout, yellow fill: the channel is held by a hit. */
    private static final ResourceLocation CHANNEL_BAR_PAUSED = texture("hud_channel_bar_paused");
    /** Gap between two channel bars stacked above the hotbar. */
    private static final int BAR_STEP = 22;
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
            int distance = distance(player, pos);
            String arrow = arrow(player, pos);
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

        for (DungeonDownedS2CPayload.Teammate teammate : DungeonClientState.downedTeammates()) {
            BlockPos pos = teammate.pos();
            graphics.blit(DOWNED_ICON, x, y, 0, 0, 16, 16, 16, 16);
            Component line = Component.translatable(teammate.held() ? "hud.guguaddons.expedition.downed.teammate_held"
                    : "hud.guguaddons.expedition.downed.teammate", teammate.name(), Component.literal(arrow(player, pos)),
                    distance(player, pos), DungeonManager.formatTime(DungeonClientState.bleedTicks(teammate)));
            graphics.drawString(font, line, x + 18, y + 4, teammate.held() ? 0xFBCC68 : 0xFF5555, true);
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

        float partialTick = deltaTracker.getGameTimeDeltaPartialTick(false);
        int barTop = graphics.guiHeight() - 72;
        float progress = DungeonClientState.channelProgress(partialTick);
        if (progress >= 0.0F) {
            boolean paused = DungeonClientState.channelPaused();
            // While a hit holds the channel, the label says so in place of "extracting".
            drawBar(graphics, font, barTop, progress, paused, Component.translatable(paused
                    ? "hud.guguaddons.expedition.extracting_paused"
                    : "hud.guguaddons.expedition.extracting"));
            barTop -= BAR_STEP;
        }
        DungeonDownedS2CPayload.Channel revive = DungeonClientState.reviveChannel();
        float reviveProgress = DungeonClientState.reviveProgress(partialTick);
        if (reviveProgress >= 0.0F) {
            Component label = revive.paused() ? Component.translatable("hud.guguaddons.expedition.extracting_paused")
                    : Component.translatable(revive.reviving() ? "hud.guguaddons.expedition.downed.reviving"
                            : "hud.guguaddons.expedition.downed.being_revived", revive.name());
            drawBar(graphics, font, barTop, reviveProgress, revive.paused(), label);
            barTop -= BAR_STEP;
        }
        if (DungeonClientState.downed()) {
            renderDowned(graphics, font, player, barTop, partialTick);
        }
    }

    /** Bleed timer and hints under the crosshair; the injection bar while the injector is held down. */
    private static void renderDowned(GuiGraphics graphics, Font font, LocalPlayer player, int barTop,
            float partialTick) {
        if (player.isUsingItem() && player.getUseItem().is(ModItems.REVIVAL_INJECTOR.get())) {
            float injected = (player.getTicksUsingItem() + partialTick) / RevivalInjectorItem.USE_TICKS;
            drawBar(graphics, font, barTop, Math.min(1.0F, injected), false,
                    Component.translatable("hud.guguaddons.expedition.downed.injecting"));
        }
        int centerX = graphics.guiWidth() / 2;
        int y = graphics.guiHeight() / 2 + 16;
        boolean held = DungeonClientState.bleedHeld();
        Component bleed = Component.translatable(held ? "hud.guguaddons.expedition.downed.bleed_held"
                : "hud.guguaddons.expedition.downed.bleed", DungeonManager.formatTime(DungeonClientState.bleedTicks()));
        graphics.drawCenteredString(font, bleed, centerX, y, held ? 0xFBCC68 : 0xFF5555);
        y += 12;
        if (player.getInventory().contains(stack -> stack.is(ModItems.REVIVAL_INJECTOR.get()))) {
            graphics.drawCenteredString(font, Component.translatable("hud.guguaddons.expedition.downed.hint_injector"),
                    centerX, y, 0xD0D0D0);
            y += 10;
        }
        graphics.drawCenteredString(font, Component.translatable("hud.guguaddons.expedition.downed.hint_give_up"),
                centerX, y, 0x909090);
    }

    private static void drawBar(GuiGraphics graphics, Font font, int top, float progress, boolean paused,
            Component label) {
        int left = (graphics.guiWidth() - BAR_W) / 2;
        graphics.blit(CHANNEL_BAR, left, top, 0, 0, BAR_W, 8, BAR_W, 16);
        int fill = Mth.clamp(Mth.floor(BAR_INNER_W * progress), 0, BAR_INNER_W);
        if (fill > 0) {
            graphics.blit(paused ? CHANNEL_BAR_PAUSED : CHANNEL_BAR, left + 2, top + 2, 2, 10, fill, 4, BAR_W, 16);
        }
        graphics.drawCenteredString(font, label, graphics.guiWidth() / 2, top - 11, paused ? 0xFBCC68 : 0xFFFFFF);
    }

    private static int distance(LocalPlayer player, BlockPos pos) {
        double dx = pos.getX() + 0.5D - player.getX();
        double dy = pos.getY() + 1.0D - player.getY();
        double dz = pos.getZ() + 0.5D - player.getZ();
        return Mth.floor(Math.sqrt(dx * dx + dy * dy + dz * dz));
    }

    private static String arrow(LocalPlayer player, BlockPos pos) {
        double dx = pos.getX() + 0.5D - player.getX();
        double dz = pos.getZ() + 0.5D - player.getZ();
        double targetYaw = Math.toDegrees(Math.atan2(-dx, dz));
        double relative = Mth.wrapDegrees(targetYaw - player.getYRot());
        return ARROWS[Math.floorMod((int) Math.round(relative / 45.0D), ARROWS.length)];
    }
}
