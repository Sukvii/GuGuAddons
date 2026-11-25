package com.gugucraft.guguaddons.registry;

import com.gugucraft.guguaddons.GuGuAddons;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.stats.StatFormatter;
import net.minecraft.stats.Stats;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Custom statistics. FTB Quests "stat" tasks can read them, which is how the dungeon quest chapter tracks progress.
 */
public final class ModStats {
    public static final DeferredRegister<ResourceLocation> CUSTOM_STATS = DeferredRegister
            .create(Registries.CUSTOM_STAT, GuGuAddons.MODID);

    public static final DeferredHolder<ResourceLocation, ResourceLocation> DUNGEON_RUNS_ENTERED = register("expedition_runs_entered");
    public static final DeferredHolder<ResourceLocation, ResourceLocation> DUNGEON_EXTRACTIONS = register("expedition_extractions");
    public static final DeferredHolder<ResourceLocation, ResourceLocation> DUNGEON_DEATHS = register("expedition_deaths");
    public static final DeferredHolder<ResourceLocation, ResourceLocation> DUNGEON_TIMEOUTS = register("expedition_timeouts");
    /** Awarded by the pack's loot buyer script, for the quest chapter. */
    public static final DeferredHolder<ResourceLocation, ResourceLocation> DUNGEON_VALUABLES_SOLD = register("expedition_valuables_sold");

    private ModStats() {
    }

    private static DeferredHolder<ResourceLocation, ResourceLocation> register(String name) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID, name);
        return CUSTOM_STATS.register(name, () -> id);
    }

    public static void register(IEventBus eventBus) {
        CUSTOM_STATS.register(eventBus);
    }

    /** Creates the {@link net.minecraft.stats.Stat} objects. Must run after registration (common setup). */
    public static void init() {
        for (var holder : CUSTOM_STATS.getEntries()) {
            Stats.CUSTOM.get(holder.get(), StatFormatter.DEFAULT);
        }
    }
}
