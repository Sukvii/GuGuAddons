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
 * Downed state (D15) as the receiving player sees it. Sent to every member of a run while someone in it is downed,
 * and once more, empty, when nobody is. The client counts the timers on by itself between updates.
 *
 * @param bleedTicks ticks until the receiver bleeds out, or -1 when they are not downed
 * @param bleedHeld  the receiver's bleed timer is held (being revived or self-rescuing)
 * @param channel    the revive the receiver takes part in, either side; {@link Channel#NONE} when none
 * @param downed     the receiver's downed teammates
 */
public record DungeonDownedS2CPayload(int bleedTicks, boolean bleedHeld, Channel channel, List<Teammate> downed)
        implements CustomPacketPayload {

    /**
     * A revive channel.
     *
     * @param reviving true when the receiver revives {@code name}, false when {@code name} revives the receiver
     * @param paused   held because the reviver is being hurt
     */
    public record Channel(int ticks, int total, boolean paused, boolean reviving, String name) {
        public static final Channel NONE = new Channel(0, 0, false, false, "");

        public static final StreamCodec<RegistryFriendlyByteBuf, Channel> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Channel::ticks,
                ByteBufCodecs.VAR_INT, Channel::total,
                ByteBufCodecs.BOOL, Channel::paused,
                ByteBufCodecs.BOOL, Channel::reviving,
                ByteBufCodecs.STRING_UTF8, Channel::name,
                Channel::new);

        public boolean active() {
            return total > 0;
        }
    }

    /** A downed teammate: where they lie and how long they have left. */
    public record Teammate(String name, BlockPos pos, int bleedTicks, boolean held) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Teammate> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Teammate::name,
                BlockPos.STREAM_CODEC, Teammate::pos,
                ByteBufCodecs.VAR_INT, Teammate::bleedTicks,
                ByteBufCodecs.BOOL, Teammate::held,
                Teammate::new);
    }

    public static final Type<DungeonDownedS2CPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID, "expedition_downed"));

    public static final StreamCodec<RegistryFriendlyByteBuf, DungeonDownedS2CPayload> STREAM_CODEC = StreamCodec
            .composite(
                    ByteBufCodecs.VAR_INT, DungeonDownedS2CPayload::bleedTicks,
                    ByteBufCodecs.BOOL, DungeonDownedS2CPayload::bleedHeld,
                    Channel.STREAM_CODEC, DungeonDownedS2CPayload::channel,
                    Teammate.STREAM_CODEC.apply(ByteBufCodecs.list(16)), DungeonDownedS2CPayload::downed,
                    DungeonDownedS2CPayload::new);

    public static final DungeonDownedS2CPayload EMPTY = new DungeonDownedS2CPayload(-1, false, Channel.NONE,
            List.of());

    public boolean isEmpty() {
        return bleedTicks < 0 && !channel.active() && downed.isEmpty();
    }

    @Override
    public Type<DungeonDownedS2CPayload> type() {
        return TYPE;
    }
}
