package com.gugucraft.guguaddons.dungeon.permit;

import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

/**
 * A permit modifier (D12), {@code data/<ns>/expedition_modifier/*.json}. It only changes run parameters.
 * {@code cost > 0}: a good modifier that uses capacity and needs {@code count} of {@code material};
 * {@code cost < 0}: a bad modifier that adds capacity and needs no material.
 */
public record ExpeditionModifier(ResourceLocation id, int cost, @Nullable ResourceLocation material, int count,
        int minTier, List<Change> changes) {

    /** One parameter change; {@code key} may contain {@code *} wildcards. */
    public record Change(String key, Op op, double value, double min, double max) {
    }

    public enum Op {
        ADD,
        MULTIPLY,
        SET
    }

    public boolean isGood() {
        return cost > 0;
    }

    /** What the client needs to show a modifier. */
    public record Summary(ResourceLocation id, int cost, ResourceLocation material, int count, int minTier) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Summary> STREAM_CODEC = StreamCodec.composite(
                ResourceLocation.STREAM_CODEC, Summary::id,
                ByteBufCodecs.VAR_INT, Summary::cost,
                ResourceLocation.STREAM_CODEC, Summary::material,
                ByteBufCodecs.VAR_INT, Summary::count,
                ByteBufCodecs.VAR_INT, Summary::minTier,
                Summary::new);

        public boolean hasMaterial() {
            return !material.getPath().equals("air");
        }
    }

    public Summary summary() {
        return new Summary(id, cost, material != null ? material : ResourceLocation.withDefaultNamespace("air"),
                count, minTier);
    }
}
