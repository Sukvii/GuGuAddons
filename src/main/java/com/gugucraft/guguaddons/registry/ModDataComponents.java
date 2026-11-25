package com.gugucraft.guguaddons.registry;

import com.gugucraft.guguaddons.GuGuAddons;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.util.ExtraCodecs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModDataComponents {
    public static final DeferredRegister.DataComponents DATA_COMPONENTS = DeferredRegister
            .createDataComponents(Registries.DATA_COMPONENT_TYPE, GuGuAddons.MODID);

    /**
     * Marks an item obtained inside an extraction-dungeon run. The value is the id of that run. The mark is
     * removed on a successful extraction; on death or timeout, marked items of the run are lost.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> DUNGEON_LOOT = DATA_COMPONENTS
            .registerComponentType("expedition_loot", builder -> builder
                    .persistent(ExtraCodecs.POSITIVE_INT)
                    .networkSynchronized(ByteBufCodecs.VAR_INT));

    /** Modifiers applied to an expedition permit, in order. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<java.util.List<net.minecraft.resources.ResourceLocation>>> PERMIT_MODIFIERS = DATA_COMPONENTS
            .registerComponentType("permit_modifiers", builder -> builder
                    .persistent(net.minecraft.resources.ResourceLocation.CODEC.listOf())
                    .networkSynchronized(net.minecraft.resources.ResourceLocation.STREAM_CODEC
                            .apply(ByteBufCodecs.list())));

    private ModDataComponents() {
    }

    public static void register(IEventBus eventBus) {
        DATA_COMPONENTS.register(eventBus);
    }
}
