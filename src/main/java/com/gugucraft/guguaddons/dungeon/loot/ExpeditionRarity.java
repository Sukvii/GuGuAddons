package com.gugucraft.guguaddons.dungeon.loot;

import com.gugucraft.guguaddons.GuGuAddons;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Item rarity for container searching (D11), from item tags {@code guguaddons:expedition_rarity/<rarity>};
 * untagged items are common. Rarer items take longer to reveal and get a coloured slot.
 */
public enum ExpeditionRarity {
    COMMON(0.6F, 0x00000000),
    UNCOMMON(1.2F, 0x5055FF55),
    RARE(2.4F, 0x505599FF),
    EPIC(4.0F, 0x60AA55FF),
    LEGENDARY(6.0F, 0x70FFAA00);

    private final float revealSeconds;
    private final int slotColor;
    private final TagKey<Item> tag;

    ExpeditionRarity(float revealSeconds, int slotColor) {
        this.revealSeconds = revealSeconds;
        this.slotColor = slotColor;
        this.tag = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID,
                "expedition_rarity/" + name().toLowerCase(java.util.Locale.ROOT)));
    }

    public float revealSeconds() {
        return revealSeconds;
    }

    /** ARGB overlay for revealed slots (0 = none). */
    public int slotColor() {
        return slotColor;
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
