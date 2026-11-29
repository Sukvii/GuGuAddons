package com.gugucraft.guguaddons.compat.journeymap;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.client.dungeon.DungeonClientMaps;

import journeymap.api.v2.client.IClientAPI;
import journeymap.api.v2.client.IClientPlugin;
import journeymap.api.v2.common.JourneyMapPlugin;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Switches JourneyMap's minimap off inside the expedition. JourneyMap finds this class through the annotation and is
 * the only thing that loads it, so JourneyMap stays optional (the API is compile-only). Its API switch is separate
 * from the player's own minimap toggle, which cannot turn it back on.
 */
@JourneyMapPlugin(apiVersion = "2.0.0")
public class GuGuJourneyMapPlugin implements IClientPlugin {
    private IClientAPI api;
    private boolean switchedOff;

    @Override
    public String getModId() {
        return GuGuAddons.MODID;
    }

    @Override
    public void initialize(IClientAPI jmClientApi) {
        api = jmClientApi;
        NeoForge.EVENT_BUS.addListener(this::onClientTick);
    }

    private void onClientTick(ClientTickEvent.Post event) {
        if (DungeonClientMaps.blocked()) {
            api.toggleMinimap(false); // every tick: only a field write, and JourneyMap may reset it when it remaps
            switchedOff = true;
        } else if (switchedOff) {
            api.toggleMinimap(true);
            switchedOff = false;
        }
    }
}
