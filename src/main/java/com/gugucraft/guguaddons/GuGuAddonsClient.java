package com.gugucraft.guguaddons;

import com.gugucraft.guguaddons.client.ModPartialModels;
import com.gugucraft.guguaddons.client.extensions.CentrifugeStructuralBlockRenderProperties;
import com.gugucraft.guguaddons.client.particle.MechanicalShriekerParticle;
import com.gugucraft.guguaddons.client.visual.CentrifugeVisual;
import com.gugucraft.guguaddons.client.visual.MechanicalShriekerVisual;
import com.gugucraft.guguaddons.client.visual.VacuumChamberVisual;
import com.gugucraft.guguaddons.item.UnknownBagItem;
import com.gugucraft.guguaddons.registry.ModBlockEntities;
import com.gugucraft.guguaddons.registry.ModParticleTypes;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import com.gugucraft.guguaddons.registry.ModBlocks;
import com.gugucraft.guguaddons.registry.ModItems;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.CreateClient;
import com.simibubi.create.content.kinetics.base.OrientedRotatingVisual;
import com.simibubi.create.content.decoration.encasing.EncasedCTBehaviour;
import com.simibubi.create.foundation.block.connected.CTModel;
import net.minecraft.resources.ResourceLocation;

import net.minecraft.client.renderer.item.ItemProperties;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

import com.simibubi.create.foundation.block.connected.AllCTTypes;
import com.simibubi.create.foundation.block.connected.CTSpriteShiftEntry;
import com.simibubi.create.foundation.block.connected.CTSpriteShifter;
import net.createmod.ponder.foundation.PonderIndex;
import com.gugucraft.guguaddons.ponder.GuGuAddonsPonderPlugin;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

// This class will not load on dedicated servers. Accessing client side code from here is safe.
@Mod(value = GuGuAddons.MODID, dist = Dist.CLIENT)
public class GuGuAddonsClient {

        public static final CTSpriteShiftEntry DEDUCTION_CASING_CT = CTSpriteShifter.getCT(
                        AllCTTypes.OMNIDIRECTIONAL,
                        ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID, "block/deduction_casing"),
                        ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID, "block/deduction_casing_connected"));

        public static final CTSpriteShiftEntry QUEST_INTERFACE_CT = CTSpriteShifter.getCT(
                        AllCTTypes.OMNIDIRECTIONAL,
                        ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID, "block/quest_interface_front"),
                        ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID,
                                        "block/quest_interface_front_connected"));

        public static final CTSpriteShiftEntry QUEST_SUBMISSION_CT = CTSpriteShifter.getCT(
                        AllCTTypes.OMNIDIRECTIONAL,
                        ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID, "block/quest_submission_front"),
                        ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID,
                                        "block/quest_submission_front_connected"));

        public GuGuAddonsClient(IEventBus modEventBus, ModContainer container) {
                // Flywheel must know these models before ModelEvent.RegisterAdditional fires.
                ModPartialModels.init();

                modEventBus.addListener(GuGuAddonsClient::onClientSetup);
                modEventBus.addListener(GuGuAddonsClient::registerRenderers);
                modEventBus.addListener(GuGuAddonsClient::registerClientExtensions);
                modEventBus.addListener(GuGuAddonsClient::registerParticleProviders);
                modEventBus.addListener(com.gugucraft.guguaddons.client.dungeon.DungeonHud::onRegisterGuiLayers);
                modEventBus.addListener(GuGuAddonsClient::registerMenuScreens);

                // Allows NeoForge to create a config screen for this mod's configs.
                // The config screen is accessed by going to the Mods screen > clicking on your
                // mod > clicking on config.
                // Do not forget to add translations for your config options to the en_us.json
                // file.
                container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        }

        static void onClientSetup(FMLClientSetupEvent event) {
                // Client setup code
                event.enqueueWork(() -> {
                        PonderIndex.addPlugin(new GuGuAddonsPonderPlugin());

                        ItemBlockRenderTypes.setRenderLayer(ModBlocks.VACUUM_CHAMBER.get(),
                                        RenderType.cutoutMipped());
                        ItemProperties.register(ModItems.UNKNOWN_BAG.get(),
                                        ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID, "filled"),
                                        (stack, level, entity, seed) -> UnknownBagItem.hasStoredItems(stack) ? 1.0F
                                                        : 0.0F);

                        dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer
                                        .builder(ModBlockEntities.QUEST_INPUT.get())
                                        .factory(OrientedRotatingVisual.of(AllPartialModels.SHAFT_HALF))
                                        .skipVanillaRender(be -> true)
                                        .apply();

                        dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer
                                        .builder(ModBlockEntities.VACUUM_CHAMBER.get())
                                        .factory(VacuumChamberVisual::new)
                                        .apply();

                        dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer
                                        .builder(ModBlockEntities.CENTRIFUGE.get())
                                        .factory(CentrifugeVisual::new)
                                        .apply();

                        dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer
                                        .builder(ModBlockEntities.MECHANICAL_SHRIEKER.get())
                                        .factory(MechanicalShriekerVisual::new)
                                        .apply();

                        // Register Connected Textures
                        CreateClient.MODEL_SWAPPER.getCustomBlockModels().register(ModBlocks.DEDUCTION_CASING.getId(),
                                        model -> new CTModel(model, new EncasedCTBehaviour(DEDUCTION_CASING_CT)));
                        CreateClient.CASING_CONNECTIVITY.makeCasing(ModBlocks.DEDUCTION_CASING.get(), DEDUCTION_CASING_CT);

                        CreateClient.MODEL_SWAPPER.getCustomBlockModels().register(ModBlocks.QUEST_INTERFACE_BLOCK.getId(),
                                        model -> new CTModel(model, new EncasedCTBehaviour(DEDUCTION_CASING_CT) {
                                                @Override
                                                public CTSpriteShiftEntry getShift(
                                                                net.minecraft.world.level.block.state.BlockState state,
                                                                net.minecraft.core.Direction direction,
                                                                @org.jetbrains.annotations.Nullable net.minecraft.client.renderer.texture.TextureAtlasSprite sprite) {
                                                        return direction == state.getValue(
                                                                        com.gugucraft.guguaddons.block.custom.QuestInterfaceBlock.FACING)
                                                                                        ? QUEST_INTERFACE_CT
                                                                                        : DEDUCTION_CASING_CT;
                                                }
                                        }));
                        CreateClient.CASING_CONNECTIVITY.makeCasing(ModBlocks.QUEST_INTERFACE_BLOCK.get(), DEDUCTION_CASING_CT);

                        CreateClient.MODEL_SWAPPER.getCustomBlockModels().register(ModBlocks.QUEST_SUBMISSION.getId(),
                                        model -> new CTModel(model, new EncasedCTBehaviour(DEDUCTION_CASING_CT) {
                                                @Override
                                                public CTSpriteShiftEntry getShift(
                                                                net.minecraft.world.level.block.state.BlockState state,
                                                                net.minecraft.core.Direction direction,
                                                                @org.jetbrains.annotations.Nullable net.minecraft.client.renderer.texture.TextureAtlasSprite sprite) {
                                                        return direction == state.getValue(
                                                                        com.gugucraft.guguaddons.block.custom.QuestSubmissionBlock.FACING)
                                                                                        ? QUEST_SUBMISSION_CT
                                                                                        : DEDUCTION_CASING_CT;
                                                }
                                        }));
                        CreateClient.CASING_CONNECTIVITY.makeCasing(ModBlocks.QUEST_SUBMISSION.get(), DEDUCTION_CASING_CT);
                });
        }

        static void registerMenuScreens(net.neoforged.neoforge.client.event.RegisterMenuScreensEvent event) {
                event.register(com.gugucraft.guguaddons.registry.ModMenus.EXPEDITION_CRATE.get(),
                                com.gugucraft.guguaddons.client.screen.ExpeditionCrateScreen::new);
                event.register(com.gugucraft.guguaddons.registry.ModMenus.PERMIT_WORKBENCH.get(),
                                com.gugucraft.guguaddons.client.screen.PermitWorkbenchScreen::new);
        }

        public static void registerRenderers(
                        net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers event) {
                event.registerEntityRenderer(com.gugucraft.guguaddons.registry.ModEntities.EXPEDITION_CORPSE.get(),
                                com.gugucraft.guguaddons.client.renderer.ExpeditionCorpseRenderer::new);
                event.registerBlockEntityRenderer(ModBlockEntities.QUEST_INPUT.get(),
                                com.gugucraft.guguaddons.client.renderer.QuestInputRenderer::new);
                event.registerBlockEntityRenderer(ModBlockEntities.VACUUM_CHAMBER.get(),
                                com.gugucraft.guguaddons.client.renderer.VacuumChamberRenderer::new);
                event.registerBlockEntityRenderer(ModBlockEntities.CENTRIFUGE.get(),
                                com.gugucraft.guguaddons.client.renderer.CentrifugeRenderer::new);
                event.registerBlockEntityRenderer(ModBlockEntities.MECHANICAL_SHRIEKER.get(),
                                com.gugucraft.guguaddons.client.renderer.MechanicalShriekerRenderer::new);
        }

        public static void registerClientExtensions(RegisterClientExtensionsEvent event) {
                event.registerBlock(new CentrifugeStructuralBlockRenderProperties(), ModBlocks.CENTRIFUGE_STRUCTURE.get());
        }

        public static void registerParticleProviders(RegisterParticleProvidersEvent event) {
                event.registerSpriteSet(ModParticleTypes.MECHANICAL_SHRIEKER.get(),
                                MechanicalShriekerParticle.Provider::new);
        }
}
