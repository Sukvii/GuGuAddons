package com.gugucraft.guguaddons.registry;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.dungeon.gen.ExpeditionChunkGenerator;
import com.gugucraft.guguaddons.dungeon.gen.MarkerProcessor;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModWorldgen {
    public static final DeferredRegister<MapCodec<? extends ChunkGenerator>> CHUNK_GENERATORS = DeferredRegister
            .create(Registries.CHUNK_GENERATOR, GuGuAddons.MODID);
    public static final DeferredRegister<StructureProcessorType<?>> PROCESSORS = DeferredRegister
            .create(Registries.STRUCTURE_PROCESSOR, GuGuAddons.MODID);

    public static final DeferredHolder<MapCodec<? extends ChunkGenerator>, MapCodec<ExpeditionChunkGenerator>> EXPEDITION_GENERATOR = CHUNK_GENERATORS
            .register("expedition", () -> ExpeditionChunkGenerator.CODEC);

    public static final DeferredHolder<StructureProcessorType<?>, StructureProcessorType<MarkerProcessor>> MARKER_PROCESSOR = PROCESSORS
            .register("expedition_markers", () -> () -> MarkerProcessor.CODEC);
    public static final DeferredHolder<StructureProcessorType<?>, StructureProcessorType<com.gugucraft.guguaddons.dungeon.gen.PaletteProcessor>> PALETTE_PROCESSOR = PROCESSORS
            .register("expedition_palette", () -> () -> com.gugucraft.guguaddons.dungeon.gen.PaletteProcessor.CODEC);
    public static final DeferredHolder<StructureProcessorType<?>, StructureProcessorType<com.gugucraft.guguaddons.dungeon.gen.RotationFixProcessor>> ROTATION_FIX_PROCESSOR = PROCESSORS
            .register("expedition_rotation_fix",
                    () -> () -> com.gugucraft.guguaddons.dungeon.gen.RotationFixProcessor.CODEC);

    private ModWorldgen() {
    }

    public static void register(IEventBus eventBus) {
        CHUNK_GENERATORS.register(eventBus);
        PROCESSORS.register(eventBus);
    }
}
