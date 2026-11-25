package com.gugucraft.guguaddons.item;

import net.minecraft.resources.ResourceLocation;

/** Translation keys of permit modifiers: {@code expedition_modifier.<ns>.<path>} and {@code .desc}. */
public final class ExpeditionModifierNames {
    private ExpeditionModifierNames() {
    }

    public static String nameKey(ResourceLocation id) {
        return "expedition_modifier." + id.getNamespace() + "." + id.getPath().replace('/', '.');
    }

    public static String descKey(ResourceLocation id) {
        return nameKey(id) + ".desc";
    }
}
