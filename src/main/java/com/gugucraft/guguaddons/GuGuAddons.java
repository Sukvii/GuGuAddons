package com.gugucraft.guguaddons;

import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

import com.gugucraft.guguaddons.event.ModCapabilities;
import com.gugucraft.guguaddons.registry.ModBlockEntities;
import com.gugucraft.guguaddons.registry.ModBlocks;
import com.gugucraft.guguaddons.registry.ModCreativeModeTabs;
import com.gugucraft.guguaddons.registry.ModItems;
import com.gugucraft.guguaddons.registry.ModParticleTypes;
import com.gugucraft.guguaddons.registry.ModGameEvents;
import com.gugucraft.guguaddons.registry.ModAttachments;
import com.gugucraft.guguaddons.registry.ModDataComponents;
import com.gugucraft.guguaddons.registry.ModLootModifiers;
import com.gugucraft.guguaddons.registry.ModStats;
import com.gugucraft.guguaddons.registry.ModWorldgen;
import com.gugucraft.guguaddons.dungeon.net.DungeonNetwork;
import com.gugucraft.guguaddons.compat.ftbchunks.ChunkClaimEconomyHandler;
import com.gugucraft.guguaddons.compat.ftbchunks.ChunkClaimEconomyNetwork;
import com.gugucraft.guguaddons.config.Config;
import com.gugucraft.guguaddons.config.sync.ConfigSyncNetwork;
import com.gugucraft.guguaddons.stock.ui.StockUiNetwork;
import com.simibubi.create.api.contraption.train.PortalTrackProvider;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Portal;
import net.neoforged.fml.ModList;

@Mod(GuGuAddons.MODID)
public class GuGuAddons {

    public static final String MODID = "guguaddons";

    public static final Logger LOGGER = LogUtils.getLogger();

    public GuGuAddons(IEventBus modEventBus, ModContainer modContainer) {

        modEventBus.addListener(this::commonSetup);

        ModBlocks.register(modEventBus);
        ModItems.register(modEventBus);
        ModBlockEntities.register(modEventBus);
        ModParticleTypes.register(modEventBus);
        ModGameEvents.register(modEventBus);
        ModDataComponents.register(modEventBus);
        ModAttachments.register(modEventBus);
        ModStats.register(modEventBus);
        ModLootModifiers.register(modEventBus);
        com.gugucraft.guguaddons.registry.ModLootFunctions.register(modEventBus);
        ModWorldgen.register(modEventBus);
        com.gugucraft.guguaddons.registry.ModEntities.register(modEventBus);
        com.gugucraft.guguaddons.registry.ModMenus.register(modEventBus);
        com.gugucraft.guguaddons.registry.ModRecipes.register(modEventBus);
        modEventBus.addListener(ModCapabilities::registerCapabilities);
        modEventBus.addListener(com.gugucraft.guguaddons.registry.ModDataMaps::register);

        ModCreativeModeTabs.register(modEventBus); // Postponed to next version
        modEventBus.addListener(ConfigSyncNetwork::registerPayloads);
        modEventBus.addListener(ConfigSyncNetwork::onConfigReloading);
        modEventBus.addListener(ChunkClaimEconomyNetwork::registerPayloads);
        modEventBus.addListener(StockUiNetwork::registerPayloads);
        modEventBus.addListener(DungeonNetwork::registerPayloads);
        modEventBus.addListener(com.gugucraft.guguaddons.dungeon.permit.PermitNetwork::registerPayloads);
        modContainer.registerConfig(ModConfig.Type.SERVER, Config.SPEC);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            ModStats.init();
            if (ModList.get().isLoaded("curios")) {
                com.gugucraft.guguaddons.compat.curios.SafePocketSlot.registerValidator();
            }
            ChunkClaimEconomyHandler.init();
            if (ModList.get().isLoaded("deeperdarker")) {
                var portal = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("deeperdarker", "otherside_portal"));
                ResourceKey<Level> otherside = ResourceKey.create(Registries.DIMENSION,
                        ResourceLocation.fromNamespaceAndPath("deeperdarker", "otherside"));
                PortalTrackProvider.REGISTRY.register(portal,
                        (level, face) -> PortalTrackProvider.fromPortal(level, face, Level.OVERWORLD, otherside, (Portal) portal));
            }
        });
    }
}
