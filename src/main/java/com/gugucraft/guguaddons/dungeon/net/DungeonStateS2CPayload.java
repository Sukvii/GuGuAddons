package com.gugucraft.guguaddons.dungeon.net;

import java.util.List;

import com.gugucraft.guguaddons.GuGuAddons;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * HUD state of the receiving player's run. {@code runId == 0} clears the HUD. The client counts the timer and
 * the extraction channel down by itself; the server only resends on changes. {@code channelPaused}: the channel is
 * held at {@code channelTicks} because the player is being hurt.
 */
public record DungeonStateS2CPayload(int runId, int remainingTicks, List<Point> extractionPoints,
        int channelTicks, int channelTotal, boolean channelPaused) implements CustomPacketPayload {

    /**
     * @param condition {@link com.gugucraft.guguaddons.dungeon.ExtractionPoint.Condition} ordinal
     * @param opensIn   ticks until a timed point opens (0 when open or not timed)
     */
    public record Point(BlockPos pos, int condition, boolean open, int opensIn) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Point> STREAM_CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Point::pos,
                ByteBufCodecs.VAR_INT, Point::condition,
                ByteBufCodecs.BOOL, Point::open,
                ByteBufCodecs.VAR_INT, Point::opensIn,
                Point::new);
    }

    public static final Type<DungeonStateS2CPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID, "expedition_state"));

    public static final StreamCodec<RegistryFriendlyByteBuf, DungeonStateS2CPayload> STREAM_CODEC = StreamCodec
            .composite(
                    ByteBufCodecs.VAR_INT, DungeonStateS2CPayload::runId,
                    ByteBufCodecs.VAR_INT, DungeonStateS2CPayload::remainingTicks,
                    Point.STREAM_CODEC.apply(ByteBufCodecs.list(16)), DungeonStateS2CPayload::extractionPoints,
                    ByteBufCodecs.VAR_INT, DungeonStateS2CPayload::channelTicks,
                    ByteBufCodecs.VAR_INT, DungeonStateS2CPayload::channelTotal,
                    ByteBufCodecs.BOOL, DungeonStateS2CPayload::channelPaused,
                    DungeonStateS2CPayload::new);

    public static DungeonStateS2CPayload clear() {
        return new DungeonStateS2CPayload(0, 0, List.of(), 0, 0, false);
    }

    @Override
    public Type<DungeonStateS2CPayload> type() {
        return TYPE;
    }
}
