package com.gugucraft.guguaddons.dungeon;

import com.gugucraft.guguaddons.GuGuAddons;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

/** Tags that configure the expedition rules. The pack extends them (KubeJS / datapack) for new mods. */
public final class DungeonTags {
    /** Weapons, tools and armor: inside a run these must be Tinkers' tools ({@link #TINKERS_MODIFIABLE}). */
    public static final TagKey<Item> EQUIPMENT = item(GuGuAddons.MODID, "expedition_equipment");
    /** Never allowed into a run. */
    public static final TagKey<Item> BANNED = item(GuGuAddons.MODID, "expedition_banned");
    /** Backpacks; at most one per player, never nested. */
    public static final TagKey<Item> BACKPACKS = item(GuGuAddons.MODID, "expedition_backpacks");
    /** The only items with an inventory that may be brought in. */
    public static final TagKey<Item> ALLOWED_CONTAINERS = item(GuGuAddons.MODID, "expedition_allowed_containers");
    /** Backpack upgrades that must not be installed in a backpack brought into a run. */
    public static final TagKey<Item> BACKPACK_BANNED_UPGRADES = item(GuGuAddons.MODID,
            "expedition_backpack_banned_upgrades");
    /** Items that cannot be used inside a run (entity placers and the like). */
    public static final TagKey<Item> UNUSABLE = item(GuGuAddons.MODID, "expedition_unusable");
    public static final TagKey<Item> TINKERS_MODIFIABLE = item("tconstruct", "modifiable");

    /** Blocks players may break inside a run (expedition ores), with a Tinkers' tool. */
    public static final TagKey<Block> BREAKABLE = block(GuGuAddons.MODID, "expedition_breakable");
    /** Blocks players may place inside a run (light sources). */
    public static final TagKey<Block> PLACEABLE = block(GuGuAddons.MODID, "expedition_placeable");

    private DungeonTags() {
    }

    private static TagKey<Item> item(String namespace, String path) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(namespace, path));
    }

    private static TagKey<Block> block(String namespace, String path) {
        return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(namespace, path));
    }
}
