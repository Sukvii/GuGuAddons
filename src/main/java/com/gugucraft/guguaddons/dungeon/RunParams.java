package com.gugucraft.guguaddons.dungeon;

import com.gugucraft.guguaddons.config.Config;

import net.minecraft.nbt.CompoundTag;

/**
 * The parameters of one run. They are computed once when the run starts (from the voucher tier, and
 * later from the voucher modifiers) and every dungeon system reads them from here only. New parameters get a
 * default in {@link #load(CompoundTag)} so older saved runs stay readable.
 */
public final class RunParams {
    private int tier;
    private int durationTicks;
    private int extractionChannelTicks;
    private double extractionRadius;

    private RunParams() {
    }

    public static RunParams forTier(int tier) {
        RunParams params = new RunParams();
        params.tier = Math.max(1, tier);
        params.durationTicks = Config.getDungeonRunDurationTicks(params.tier);
        params.extractionChannelTicks = Config.getDungeonExtractionChannelTicks();
        params.extractionRadius = Config.getDungeonExtractionRadius();
        return params;
    }

    public int tier() {
        return tier;
    }

    public int durationTicks() {
        return durationTicks;
    }

    public int extractionChannelTicks() {
        return extractionChannelTicks;
    }

    public double extractionRadius() {
        return extractionRadius;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Tier", tier);
        tag.putInt("DurationTicks", durationTicks);
        tag.putInt("ExtractionChannelTicks", extractionChannelTicks);
        tag.putDouble("ExtractionRadius", extractionRadius);
        return tag;
    }

    public static RunParams load(CompoundTag tag) {
        RunParams params = forTier(tag.contains("Tier") ? tag.getInt("Tier") : 1);
        if (tag.contains("DurationTicks")) {
            params.durationTicks = tag.getInt("DurationTicks");
        }
        if (tag.contains("ExtractionChannelTicks")) {
            params.extractionChannelTicks = tag.getInt("ExtractionChannelTicks");
        }
        if (tag.contains("ExtractionRadius")) {
            params.extractionRadius = tag.getDouble("ExtractionRadius");
        }
        return params;
    }
}
