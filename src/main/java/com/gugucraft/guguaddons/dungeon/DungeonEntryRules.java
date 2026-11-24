package com.gugucraft.guguaddons.dungeon;

import java.util.Optional;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * What a player may bring into a run. Phase 1 has no item rules yet; the Tinkers whitelist, banned items and the
 * container limits plug in here.
 */
public final class DungeonEntryRules {
    private DungeonEntryRules() {
    }

    /** Returns why the player cannot enter with their current equipment, or empty. */
    public static Optional<Component> check(ServerPlayer player) {
        return Optional.empty();
    }
}
