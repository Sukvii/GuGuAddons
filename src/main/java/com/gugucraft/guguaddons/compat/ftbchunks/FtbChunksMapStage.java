package com.gugucraft.guguaddons.compat.ftbchunks;

import dev.ftb.mods.ftblibrary.integration.stages.StageHelper;
import dev.ftb.mods.ftblibrary.integration.stages.StageProvider;

import net.minecraft.server.level.ServerPlayer;

/**
 * FTB Chunks' map stage. With {@code require_game_stage} on (set in the pack's ftbchunks-world.snbt), FTB Chunks
 * shows its map, minimap and waypoints only to players holding this stage, checked on the client every frame.
 * Only touch this class when FTB Chunks is loaded.
 */
public final class FtbChunksMapStage {
    private static final String STAGE = "ftbchunks_mapping";

    private FtbChunksMapStage() {
    }

    public static void set(ServerPlayer player, boolean allowed) {
        StageProvider provider = StageHelper.getInstance().getProvider();
        if (provider.has(player, STAGE) == allowed) {
            return;
        }
        if (allowed) {
            provider.add(player, STAGE);
        } else {
            provider.remove(player, STAGE);
        }
    }
}
