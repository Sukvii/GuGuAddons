package com.gugucraft.guguaddons.dungeon.data;

import java.util.Map;

import net.minecraft.resources.ResourceLocation;

/**
 * A voucher tier: which theme it uses and the run parameters it starts with
 * ({@code data/<ns>/expedition_tier/*.json}). See {@link com.gugucraft.guguaddons.dungeon.RunParams} for keys.
 */
public record ExpeditionTier(int tier, ResourceLocation theme, Map<String, Double> params) {
}
