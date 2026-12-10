package com.gugucraft.guguaddons.registry;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.item.CentrifugeBlockItem;

import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import net.minecraft.world.item.BlockItem;
import com.simibubi.create.content.processing.AssemblyOperatorBlockItem;

public class ModItems {
        public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(GuGuAddons.MODID);

        public static final DeferredItem<Item> QUEST_INTERFACE_ITEM = ITEMS.register("quest_interface",
                        () -> new BlockItem(ModBlocks.QUEST_INTERFACE_BLOCK.get(), new Item.Properties()));

        public static final DeferredItem<Item> QUEST_INPUT_ITEM = ITEMS.register("quest_input",
                        () -> new BlockItem(ModBlocks.QUEST_INPUT.get(), new Item.Properties()));

        public static final DeferredItem<Item> QUEST_SUBMISSION_ITEM = ITEMS.register("quest_submission",
                        () -> new com.gugucraft.guguaddons.item.QuestSubmissionBlockItem(
                                        ModBlocks.QUEST_SUBMISSION.get(), new Item.Properties()));

        public static final DeferredItem<Item> DEDUCTION_CASING_ITEM = ITEMS.register("deduction_casing",
                        () -> new BlockItem(ModBlocks.DEDUCTION_CASING.get(), new Item.Properties()));

        public static final DeferredItem<Item> VACUUM_CHAMBER = ITEMS.register("vacuum_chamber",
                        () -> new AssemblyOperatorBlockItem(ModBlocks.VACUUM_CHAMBER.get(), new Item.Properties()));

        public static final DeferredItem<Item> CENTRIFUGE = ITEMS.register("centrifuge",
                        () -> new CentrifugeBlockItem(ModBlocks.CENTRIFUGE.get(), new Item.Properties()));

        public static final DeferredItem<Item> ABYSS_CATALYTIC_CHAMBER = ITEMS.register("abyss_catalytic_chamber",
                        () -> new BlockItem(ModBlocks.ABYSS_CATALYTIC_CHAMBER.get(), new Item.Properties()));

        public static final DeferredItem<Item> MECHANICAL_SHRIEKER = ITEMS.register("mechanical_shrieker",
                        () -> new BlockItem(ModBlocks.MECHANICAL_SHRIEKER.get(), new Item.Properties()));

        public static final DeferredItem<Item> EXPEDITION_GATE = ITEMS.register("expedition_gate",
                        () -> new BlockItem(ModBlocks.EXPEDITION_GATE.get(), new Item.Properties()));

        public static final DeferredItem<Item> MARKER_CONTAINER = ITEMS.register("marker_container",
                        () -> new BlockItem(ModBlocks.MARKER_CONTAINER.get(), new Item.Properties()));
        public static final DeferredItem<Item> MARKER_ORE = ITEMS.register("marker_ore",
                        () -> new BlockItem(ModBlocks.MARKER_ORE.get(), new Item.Properties()));
        public static final DeferredItem<Item> MARKER_EXTRACTION = ITEMS.register("marker_extraction",
                        () -> new BlockItem(ModBlocks.MARKER_EXTRACTION.get(), new Item.Properties()));
        public static final DeferredItem<Item> MARKER_VAULT = ITEMS.register("marker_vault",
                        () -> new BlockItem(ModBlocks.MARKER_VAULT.get(), new Item.Properties()));
        public static final DeferredItem<Item> MARKER_SPAWNER = ITEMS.register("marker_spawner",
                        () -> new BlockItem(ModBlocks.MARKER_SPAWNER.get(), new Item.Properties()));
        public static final DeferredItem<Item> MARKER_BOSS = ITEMS.register("marker_boss",
                        () -> new BlockItem(ModBlocks.MARKER_BOSS.get(), new Item.Properties()));
        public static final DeferredItem<Item> MARKER_DECOR = ITEMS.register("marker_decor",
                        () -> new BlockItem(ModBlocks.MARKER_DECOR.get(), new Item.Properties()));
        public static final DeferredItem<Item> EXTRACTION_POINT = ITEMS.register("extraction_point",
                        () -> new BlockItem(ModBlocks.EXTRACTION_POINT.get(), new Item.Properties()));
        public static final DeferredItem<Item> EXTRACTION_SWITCH = ITEMS.register("extraction_switch",
                        () -> new BlockItem(ModBlocks.EXTRACTION_SWITCH.get(), new Item.Properties()));
        public static final DeferredItem<Item> PAID_EXTRACTION_TERMINAL = ITEMS.register("paid_extraction_terminal",
                        () -> new BlockItem(ModBlocks.PAID_EXTRACTION_TERMINAL.get(), new Item.Properties()));

        public static final DeferredItem<Item> EXPEDITION_CRATE_SUPPLY = ITEMS.register("expedition_crate_supply",
                        () -> new BlockItem(ModBlocks.EXPEDITION_CRATE_SUPPLY.get(), new Item.Properties()));
        public static final DeferredItem<Item> EXPEDITION_CRATE_ARMORY = ITEMS.register("expedition_crate_armory",
                        () -> new BlockItem(ModBlocks.EXPEDITION_CRATE_ARMORY.get(), new Item.Properties()));
        public static final DeferredItem<Item> EXPEDITION_CRATE_VALUABLES = ITEMS.register("expedition_crate_valuables",
                        () -> new BlockItem(ModBlocks.EXPEDITION_CRATE_VALUABLES.get(), new Item.Properties()));
        public static final DeferredItem<Item> EXPEDITION_SAFE = ITEMS.register("expedition_safe",
                        () -> new BlockItem(ModBlocks.EXPEDITION_SAFE.get(), new Item.Properties()));
        public static final DeferredItem<Item> EXPEDITION_BOSS_ALTAR = ITEMS.register("expedition_boss_altar",
                        () -> new BlockItem(ModBlocks.EXPEDITION_BOSS_ALTAR.get(), new Item.Properties()));

        public static final DeferredItem<Item> PERMIT_WORKBENCH = ITEMS.register("permit_workbench",
                        () -> new BlockItem(ModBlocks.PERMIT_WORKBENCH.get(), new Item.Properties()));
        public static final DeferredItem<Item> EXPEDITION_PERMIT_1 = ITEMS.register("expedition_permit_1",
                        () -> new com.gugucraft.guguaddons.item.ExpeditionPermitItem(1, new Item.Properties().stacksTo(16)));
        public static final DeferredItem<Item> EXPEDITION_PERMIT_2 = ITEMS.register("expedition_permit_2",
                        () -> new com.gugucraft.guguaddons.item.ExpeditionPermitItem(2, new Item.Properties().stacksTo(16)));
        public static final DeferredItem<Item> EXPEDITION_PERMIT_3 = ITEMS.register("expedition_permit_3",
                        () -> new com.gugucraft.guguaddons.item.ExpeditionPermitItem(3, new Item.Properties().stacksTo(16)));

        public static final DeferredItem<Item> TAB_ICON = ITEMS.register("tab_icon",
                        () -> new Item(new Item.Properties()));

        public static final DeferredItem<Item> INTERFACE_UPGRADE_1 = ITEMS.register("interface_upgrade_1",
                        () -> new Item(new Item.Properties()));

        public static final DeferredItem<Item> INTERFACE_UPGRADE_2 = ITEMS.register("interface_upgrade_2",
                        () -> new Item(new Item.Properties()));

        public static final DeferredItem<Item> INTERFACE_UPGRADE_3 = ITEMS.register("interface_upgrade_3",
                        () -> new Item(new Item.Properties()));

        public static final DeferredItem<Item> UNKNOWN_BAG = ITEMS.register("unknown_bag",
                        () -> new com.gugucraft.guguaddons.item.UnknownBagItem(
                                        new Item.Properties().stacksTo(1)));

        public static final DeferredItem<Item> DEATH_RECALL_ITEM = ITEMS.register("slash_back_terminal",
                        () -> new com.gugucraft.guguaddons.item.DeathRecallItem(
                                        new Item.Properties().stacksTo(1).durability(64)));

        /** D15: stands a downed player up in a run; see {@link com.gugucraft.guguaddons.item.RevivalInjectorItem}. */
        public static final DeferredItem<Item> REVIVAL_INJECTOR = ITEMS.register("revival_injector",
                        () -> new com.gugucraft.guguaddons.item.RevivalInjectorItem(
                                        new Item.Properties().stacksTo(16).rarity(net.minecraft.world.item.Rarity.UNCOMMON)));

        public static void register(IEventBus eventBus) {
                ITEMS.register(eventBus);
        }
}
