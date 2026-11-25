package com.gugucraft.guguaddons.registry;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.entity.ExpeditionCorpseEntity;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES = DeferredRegister
            .create(Registries.ENTITY_TYPE, GuGuAddons.MODID);

    public static final DeferredHolder<EntityType<?>, EntityType<ExpeditionCorpseEntity>> EXPEDITION_CORPSE = ENTITY_TYPES
            .register("expedition_corpse", () -> EntityType.Builder
                    .<ExpeditionCorpseEntity>of(ExpeditionCorpseEntity::new, MobCategory.MISC)
                    .sized(1.4F, 0.5F)
                    .clientTrackingRange(8)
                    .build("expedition_corpse"));

    private ModEntities() {
    }

    public static void register(IEventBus eventBus) {
        ENTITY_TYPES.register(eventBus);
    }
}
