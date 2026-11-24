package com.gugucraft.guguaddons.client.dungeon;

import java.util.List;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.dungeon.DungeonManager;

import net.minecraft.ChatFormatting;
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
 * Run HUD: time left, direction and distance of each extraction point, extraction channel bar. Registered from
 * {@code GuGuAddonsClient}.
 */
public final class DungeonHud {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID,
            "expedition_hud");
    private static final String[] ARROWS = { "\u2191", "\u2197", "\u2192", "\u2198", "\u2193", "\u2199",
            "\u2190", "\u2196" };

    private DungeonHud() {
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
        ChatFormatting timeColor = remaining <= 20 * 60 ? ChatFormatting.RED
                : remaining <= 20 * 300 ? ChatFormatting.GOLD : ChatFormatting.WHITE;
        Component timer = Component.translatable("hud.guguaddons.expedition.timer",
                Component.literal(DungeonManager.formatTime(remaining)).withStyle(timeColor));
        graphics.drawString(font, timer, x, y, 0xFFFFFF, true);
        y += 12;

        List<BlockPos> points = DungeonClientState.extractionPoints();
        for (int i = 0; i < points.size(); i++) {
            BlockPos point = points.get(i);
            double dx = point.getX() + 0.5D - player.getX();
            double dy = point.getY() + 1.0D - player.getY();
            double dz = point.getZ() + 0.5D - player.getZ();
            int distance = Mth.floor(Math.sqrt(dx * dx + dy * dy + dz * dz));
            double targetYaw = Math.toDegrees(Math.atan2(-dx, dz));
            double relative = Mth.wrapDegrees(targetYaw - player.getYRot());
            String arrow = ARROWS[Math.floorMod((int) Math.round(relative / 45.0D), ARROWS.length)];
            Component line = Component.translatable("hud.guguaddons.expedition.extraction_point", i + 1,
                    Component.literal(arrow).withStyle(ChatFormatting.GREEN), distance);
            graphics.drawString(font, line, x, y, 0xA0FFA0, true);
            y += 10;
        }

        float progress = DungeonClientState.channelProgress(deltaTracker.getGameTimeDeltaPartialTick(false));
        if (progress >= 0.0F) {
            int width = 120;
            int left = (graphics.guiWidth() - width) / 2;
            int top = graphics.guiHeight() - 72;
            graphics.fill(left - 1, top - 1, left + width + 1, top + 6, 0xA0000000);
            graphics.fill(left, top, left + Mth.floor(width * progress), top + 5, 0xFF55FF55);
            Component label = Component.translatable("hud.guguaddons.expedition.extracting");
            graphics.drawCenteredString(font, label, graphics.guiWidth() / 2, top - 11, 0xFFFFFF);
        }
    }
}
