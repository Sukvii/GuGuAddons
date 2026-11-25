package com.gugucraft.guguaddons.dungeon.loot;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.loot.LootTable;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/** Expedition loot tables can have per-tier variants: {@code <table>/tier_<n>} is used when it exists. */
public final class ExpeditionLoot {
    private ExpeditionLoot() {
    }

    public static ResourceLocation tiered(ResourceLocation table, int tier) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        ResourceLocation variant = table.withSuffix("/tier_" + tier);
        if (server != null && server.reloadableRegistries()
                .getLootTable(ResourceKey.create(Registries.LOOT_TABLE, variant)) != LootTable.EMPTY) {
            return variant;
        }
        return table;
    }
}
