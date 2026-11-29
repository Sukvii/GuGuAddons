package com.gugucraft.guguaddons.dungeon.net;

import com.gugucraft.guguaddons.GuGuAddons;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** The receiving player's loot load and capacity (D14). {@code capacity <= 0} hides the load display. */
public record DungeonLoadS2CPayload(float load, float capacity) implements CustomPacketPayload {
    public static final Type<DungeonLoadS2CPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID, "expedition_load"));

    public static final StreamCodec<RegistryFriendlyByteBuf, DungeonLoadS2CPayload> STREAM_CODEC = StreamCodec
            .composite(
                    ByteBufCodecs.FLOAT, DungeonLoadS2CPayload::load,
                    ByteBufCodecs.FLOAT, DungeonLoadS2CPayload::capacity,
                    DungeonLoadS2CPayload::new);

    @Override
    public Type<DungeonLoadS2CPayload> type() {
        return TYPE;
    }
}
