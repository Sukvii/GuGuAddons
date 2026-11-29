package com.gugucraft.guguaddons.registry;

import com.gugucraft.guguaddons.GuGuAddons;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;

public final class ModDataMaps {
    /**
     * Weight of one expedition loot item ({@code data/<ns>/data_maps/item/expedition_weight.json}, by item or tag).
     * Items without an entry weigh the run's {@code loot_weight_default}.
     */
    public static final DataMapType<Item, LootWeight> EXPEDITION_WEIGHT = DataMapType
            .builder(ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID, "expedition_weight"), Registries.ITEM,
                    LootWeight.CODEC)
            .build();

    private ModDataMaps() {
    }

    public static void register(RegisterDataMapTypesEvent event) {
        event.register(EXPEDITION_WEIGHT);
    }

    /** Written as {@code {"weight": 2.5}} or just {@code 2.5}. */
    public record LootWeight(float weight) {
        private static final Codec<LootWeight> OBJECT = RecordCodecBuilder.create(instance -> instance
                .group(Codec.floatRange(0.0F, Float.MAX_VALUE).fieldOf("weight").forGetter(LootWeight::weight))
                .apply(instance, LootWeight::new));
        public static final Codec<LootWeight> CODEC = Codec.withAlternative(OBJECT,
                Codec.floatRange(0.0F, Float.MAX_VALUE).xmap(LootWeight::new, LootWeight::weight));
    }
}
