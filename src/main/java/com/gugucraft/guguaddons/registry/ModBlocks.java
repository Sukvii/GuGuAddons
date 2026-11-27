package com.gugucraft.guguaddons.registry;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.block.custom.AbyssCatalyticChamberBlock;
import com.gugucraft.guguaddons.block.custom.AbyssCatalyticChamberMiddleBlock;
import com.gugucraft.guguaddons.block.custom.AbyssCatalyticChamberTopBlock;
import com.gugucraft.guguaddons.block.custom.CentrifugeBlock;
import com.gugucraft.guguaddons.block.custom.CentrifugeStructuralBlock;
import com.gugucraft.guguaddons.block.custom.MechanicalShriekerBlock;
import com.gugucraft.guguaddons.block.custom.VacuumChamberBlock;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;

import com.gugucraft.guguaddons.block.custom.QuestInterfaceBlock;

public class ModBlocks {
        public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(GuGuAddons.MODID);

        public static final DeferredBlock<Block> EXPEDITION_GATE = BLOCKS.register("expedition_gate",
                        () -> new com.gugucraft.guguaddons.block.custom.expedition.ExpeditionGateBlock(BlockBehaviour.Properties
                                        .of().strength(5.0F, 1200.0F).requiresCorrectToolForDrops()
                                        .sound(SoundType.DEEPSLATE_BRICKS).lightLevel(state -> state.getValue(
                                                        com.gugucraft.guguaddons.block.custom.expedition.ExpeditionGateBlock.ACTIVE)
                                                                        ? 12 : 7)));

        public static final DeferredBlock<Block> MARKER_CONTAINER = BLOCKS.register("marker_container",
                        () -> new com.gugucraft.guguaddons.block.custom.expedition.ContainerMarkerBlock(markerProperties()));
        public static final DeferredBlock<Block> MARKER_ORE = registerMarker("marker_ore",
                        com.gugucraft.guguaddons.block.custom.expedition.MarkerBlock.Type.ORE);
        public static final DeferredBlock<Block> MARKER_EXTRACTION = registerMarker("marker_extraction",
                        com.gugucraft.guguaddons.block.custom.expedition.MarkerBlock.Type.EXTRACTION);
        public static final DeferredBlock<Block> MARKER_VAULT = registerMarker("marker_vault",
                        com.gugucraft.guguaddons.block.custom.expedition.MarkerBlock.Type.VAULT);
        public static final DeferredBlock<Block> MARKER_SPAWNER = registerMarker("marker_spawner",
                        com.gugucraft.guguaddons.block.custom.expedition.MarkerBlock.Type.SPAWNER);
        public static final DeferredBlock<Block> MARKER_BOSS = registerMarker("marker_boss",
                        com.gugucraft.guguaddons.block.custom.expedition.MarkerBlock.Type.BOSS);
        public static final DeferredBlock<Block> MARKER_DECOR = BLOCKS.register("marker_decor",
                        () -> new com.gugucraft.guguaddons.block.custom.expedition.DecorMarkerBlock(markerProperties()));

        public static final DeferredBlock<Block> EXTRACTION_POINT = BLOCKS.register("extraction_point",
                        () -> new com.gugucraft.guguaddons.block.custom.expedition.ExtractionPointBlock(
                                        BlockBehaviour.Properties.of().strength(-1.0F, 3600000.0F).noLootTable()
                                                        .sound(SoundType.METAL)
                                                        .lightLevel(state -> state.getValue(
                                                                        com.gugucraft.guguaddons.block.custom.expedition.ExtractionPointBlock.OPEN)
                                                                                        ? 12 : 4)));
        public static final DeferredBlock<Block> EXTRACTION_SWITCH = BLOCKS.register("extraction_switch",
                        () -> new com.gugucraft.guguaddons.block.custom.expedition.ExtractionSwitchBlock(
                                        BlockBehaviour.Properties.of().strength(-1.0F, 3600000.0F).noLootTable()
                                                        .sound(SoundType.METAL).noOcclusion()));
        public static final DeferredBlock<Block> PAID_EXTRACTION_TERMINAL = BLOCKS.register("paid_extraction_terminal",
                        () -> new com.gugucraft.guguaddons.block.custom.expedition.PaidExtractionTerminalBlock(
                                        BlockBehaviour.Properties.of().strength(-1.0F, 3600000.0F).noLootTable()
                                                        .sound(SoundType.METAL).lightLevel(state -> 6)));

        public static final DeferredBlock<Block> EXPEDITION_CRATE_SUPPLY = registerCrate("expedition_crate_supply",
                        com.gugucraft.guguaddons.block.custom.expedition.ContainerMarkerBlock.Kind.SUPPLY, SoundType.WOOD);
        public static final DeferredBlock<Block> EXPEDITION_CRATE_ARMORY = registerCrate("expedition_crate_armory",
                        com.gugucraft.guguaddons.block.custom.expedition.ContainerMarkerBlock.Kind.ARMORY, SoundType.WOOD);
        public static final DeferredBlock<Block> EXPEDITION_CRATE_VALUABLES = registerCrate("expedition_crate_valuables",
                        com.gugucraft.guguaddons.block.custom.expedition.ContainerMarkerBlock.Kind.VALUABLES, SoundType.WOOD);
        public static final DeferredBlock<Block> EXPEDITION_SAFE = registerCrate("expedition_safe",
                        com.gugucraft.guguaddons.block.custom.expedition.ContainerMarkerBlock.Kind.SAFE, SoundType.METAL);
        public static final DeferredBlock<Block> EXPEDITION_BOSS_ALTAR = BLOCKS.register("expedition_boss_altar",
                        () -> new com.gugucraft.guguaddons.block.custom.expedition.ExpeditionBossAltarBlock(
                                        BlockBehaviour.Properties.of().strength(-1.0F, 3600000.0F).noLootTable()
                                                        .sound(SoundType.DEEPSLATE_BRICKS).lightLevel(state -> 5)));

        public static final DeferredBlock<Block> PERMIT_WORKBENCH = BLOCKS.register("permit_workbench",
                        () -> new com.gugucraft.guguaddons.block.custom.expedition.PermitWorkbenchBlock(
                                        BlockBehaviour.Properties.of().strength(2.5F).sound(SoundType.WOOD)));

        public static final DeferredBlock<Block> QUEST_INTERFACE_BLOCK = BLOCKS.register("quest_interface",
                        () -> new QuestInterfaceBlock(BlockBehaviour.Properties.of().strength(3.0F)
                                        .sound(SoundType.METAL).noOcclusion()));

        public static final DeferredBlock<Block> QUEST_INPUT = BLOCKS.register("quest_input",
                        () -> new com.gugucraft.guguaddons.block.custom.QuestInputBlock(BlockBehaviour.Properties.of()
                                        .strength(3.0F).sound(SoundType.METAL).noOcclusion()));

        public static final DeferredBlock<Block> QUEST_SUBMISSION = BLOCKS.register("quest_submission",
                        () -> new com.gugucraft.guguaddons.block.custom.QuestSubmissionBlock(BlockBehaviour.Properties
                                        .of().strength(3.0F).sound(SoundType.METAL).noOcclusion()));

        public static final DeferredBlock<Block> DEDUCTION_CASING = BLOCKS.register("deduction_casing",
                        () -> new com.gugucraft.guguaddons.block.custom.DeductionCasingBlock(
                                        BlockBehaviour.Properties.of().strength(3.0F).sound(SoundType.METAL)));

        public static final DeferredBlock<Block> VACUUM_CHAMBER = BLOCKS.register("vacuum_chamber",
                        () -> new VacuumChamberBlock(BlockBehaviour.Properties.of().strength(3.0F)
                                        .sound(SoundType.METAL).noOcclusion()));

        public static final DeferredBlock<Block> CENTRIFUGE = BLOCKS.register("centrifuge",
                        () -> new CentrifugeBlock(BlockBehaviour.Properties.of().strength(3.0F)
                                        .sound(SoundType.METAL).noOcclusion()));

        public static final DeferredBlock<Block> CENTRIFUGE_STRUCTURE = BLOCKS.register("centrifuge_structure",
                        () -> new CentrifugeStructuralBlock(BlockBehaviour.Properties.of().strength(3.0F)
                                        .sound(SoundType.METAL).noOcclusion().noLootTable()));

        public static final DeferredBlock<Block> ABYSS_CATALYTIC_CHAMBER = BLOCKS.register(
                        "abyss_catalytic_chamber",
                        () -> new AbyssCatalyticChamberBlock(BlockBehaviour.Properties.of().strength(3.0F)
                                        .sound(SoundType.METAL).noOcclusion()));

        public static final DeferredBlock<Block> ABYSS_CATALYTIC_CHAMBER_MIDDLE = BLOCKS.register(
                        "abyss_catalytic_chamber_middle",
                        () -> new AbyssCatalyticChamberMiddleBlock(BlockBehaviour.Properties.of().strength(3.0F)
                                        .sound(SoundType.METAL).noOcclusion().noLootTable()));

        public static final DeferredBlock<Block> ABYSS_CATALYTIC_CHAMBER_TOP = BLOCKS.register(
                        "abyss_catalytic_chamber_top",
                        () -> new AbyssCatalyticChamberTopBlock(BlockBehaviour.Properties.of().strength(3.0F)
                                        .sound(SoundType.METAL).noOcclusion().noLootTable()));

        public static final DeferredBlock<Block> MECHANICAL_SHRIEKER = BLOCKS.register("mechanical_shrieker",
                        () -> new MechanicalShriekerBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.SCULK_SHRIEKER)
                                        .noOcclusion()));

        private static BlockBehaviour.Properties markerProperties() {
                return BlockBehaviour.Properties.of().strength(-1.0F, 3600000.0F).noLootTable()
                                .sound(SoundType.WOOL);
        }

        private static DeferredBlock<Block> registerMarker(String name,
                        com.gugucraft.guguaddons.block.custom.expedition.MarkerBlock.Type type) {
                return BLOCKS.register(name, () -> new com.gugucraft.guguaddons.block.custom.expedition.MarkerBlock(type,
                                markerProperties()));
        }

        private static DeferredBlock<Block> registerCrate(String name,
                        com.gugucraft.guguaddons.block.custom.expedition.ContainerMarkerBlock.Kind kind, SoundType sound) {
                return BLOCKS.register(name, () -> new com.gugucraft.guguaddons.block.custom.expedition.ExpeditionCrateBlock(
                                kind, BlockBehaviour.Properties.of().strength(-1.0F, 3600000.0F).noLootTable()
                                                .sound(sound)));
        }

        public static void register(IEventBus eventBus) {
                BLOCKS.register(eventBus);
        }
}
