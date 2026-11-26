package com.gugucraft.guguaddons.dungeon.loot;

import com.gugucraft.guguaddons.GuGuAddons;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Item rarity for container searching (D11), from item tags {@code guguaddons:expedition_rarity/<rarity>};
 * untagged items are common. Rarer items take longer to reveal and sit on a coloured frame
 * ({@code textures/gui/rarity_<name>.png}).
 */
public enum ExpeditionRarity {
    COMMON(0.6F),
    UNCOMMON(1.2F),
    RARE(2.4F),
    EPIC(4.0F),
    LEGENDARY(6.0F);

    private final float revealSeconds;
    private final String id;
    private final TagKey<Item> tag;

    ExpeditionRarity(float revealSeconds) {
        this.revealSeconds = revealSeconds;
        this.id = name().toLowerCase(java.util.Locale.ROOT);
        this.tag = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID,
                "expedition_rarity/" + id));
    }

    public float revealSeconds() {
        return revealSeconds;
    }

    public String getSerializedName() {
        return id;
    }

    public static ExpeditionRarity of(ItemStack stack) {
        ExpeditionRarity[] values = values();
        for (int i = values.length - 1; i > 0; i--) {
            if (stack.is(values[i].tag)) {
                return values[i];
            }
        }
        return COMMON;
    }
}
