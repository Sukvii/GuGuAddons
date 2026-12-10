package com.gugucraft.guguaddons.registry;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.dungeon.loot.ExpeditionMaterialFunction;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModLootFunctions {
    public static final DeferredRegister<LootItemFunctionType<?>> LOOT_FUNCTIONS = DeferredRegister
            .create(Registries.LOOT_FUNCTION_TYPE, GuGuAddons.MODID);

    public static final DeferredHolder<LootItemFunctionType<?>, LootItemFunctionType<ExpeditionMaterialFunction>> EXPEDITION_MATERIAL = LOOT_FUNCTIONS
            .register("expedition_material", () -> new LootItemFunctionType<>(ExpeditionMaterialFunction.CODEC));

    private ModLootFunctions() {
    }

    public static void register(IEventBus eventBus) {
        LOOT_FUNCTIONS.register(eventBus);
    }
}
