package com.gugucraft.guguaddons.dungeon;

import java.util.List;
import java.util.Optional;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.compat.ftbchunks.FtbChunksMapStage;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * No maps inside the expedition: the layout is learned by exploring. Xaero's minimap and world map are switched off
 * with their own status effects (hidden, and milk does not clear them); FTB Chunks' map, minimap and waypoints with
 * its map stage ({@link FtbChunksMapStage}), which players hold everywhere else. Creative operators keep their maps,
 * as with the other dungeon rules. Checked once a second and whenever a player arrives somewhere.
 */
@EventBusSubscriber(modid = GuGuAddons.MODID)
public final class DungeonMaps {
    private static final List<ResourceLocation> XAERO_EFFECTS = List.of(
            ResourceLocation.fromNamespaceAndPath("xaerominimap", "no_minimap"),
            ResourceLocation.fromNamespaceAndPath("xaerominimap", "no_entity_radar"),
            ResourceLocation.fromNamespaceAndPath("xaerominimap", "no_waypoints"),
            ResourceLocation.fromNamespaceAndPath("xaeroworldmap", "no_world_map"));

    private DungeonMaps() {
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 20 == 0) {
            update(player);
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            update(player);
        }
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            update(player);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            update(player);
        }
    }

    private static void update(ServerPlayer player) {
        if (player instanceof FakePlayer) {
            return; // no screen to show a map on, and no connection for the stage sync
        }
        apply(player, DungeonDimension.is(player.level()) && !DungeonRules.exempt(player));
    }

    static void apply(ServerPlayer player, boolean blocked) {
        for (ResourceLocation id : XAERO_EFFECTS) {
            Optional<Holder.Reference<MobEffect>> effect = BuiltInRegistries.MOB_EFFECT.getHolder(id);
            if (effect.isEmpty()) {
                continue; // that Xaero mod is not installed (or registers no effects)
            }
            boolean has = player.hasEffect(effect.get());
            if (blocked && !has) {
                MobEffectInstance instance = new MobEffectInstance(effect.get(), MobEffectInstance.INFINITE_DURATION,
                        0, true, false, false);
                instance.getCures().clear();
                player.addEffect(instance);
            } else if (!blocked && has) {
                player.removeEffect(effect.get());
            }
        }
        if (ModList.get().isLoaded("ftbchunks")) {
            FtbChunksMapStage.set(player, !blocked);
        }
    }
}
