package com.gugucraft.guguaddons.client.dungeon;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.dungeon.DungeonDimension;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * Client side of "no maps inside the expedition", for map mods the server cannot switch off (Xaero's and FTB Chunks'
 * are handled by the server, see {@code DungeonMaps}). JourneyMap is not in the pack, but a player may add it: its
 * screens (full map, waypoints, options) do not open here, and its minimap is switched off through its own API by
 * {@code compat.journeymap.GuGuJourneyMapPlugin}, which only JourneyMap loads.
 */
@EventBusSubscriber(modid = GuGuAddons.MODID, value = Dist.CLIENT)
public final class DungeonClientMaps {
    /** Class name prefixes of map mod screens kept closed inside the expedition. */
    private static final String[] MAP_SCREENS = { "journeymap.client.ui." };

    private DungeonClientMaps() {
    }

    /** Whether the local player is inside the expedition and not a creative operator (who keeps their maps). */
    public static boolean blocked() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        return player != null && mc.level != null && DungeonDimension.is(mc.level)
                && !(player.isCreative() && player.hasPermissions(2));
    }

    @SubscribeEvent
    public static void onScreenOpening(ScreenEvent.Opening event) {
        Screen screen = event.getNewScreen();
        if (screen == null || !blocked()) {
            return;
        }
        String name = screen.getClass().getName();
        for (String prefix : MAP_SCREENS) {
            if (name.startsWith(prefix)) {
                event.setCanceled(true);
                Minecraft.getInstance().player.displayClientMessage(
                        Component.translatable("message.guguaddons.expedition.rule.map")
                                .withStyle(ChatFormatting.RED), true);
                return;
            }
        }
    }
}
