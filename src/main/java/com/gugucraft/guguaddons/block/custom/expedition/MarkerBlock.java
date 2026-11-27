package com.gugucraft.guguaddons.block.custom.expedition;

import net.minecraft.world.level.block.Block;

/**
 * Room-building marker (D8). Placed in room templates only; when a run's map is generated, the marker processor
 * replaces it with the real content (container, ore, extraction point, vault, spawner, boss, decor piece).
 */
public class MarkerBlock extends Block {
    public enum Type {
        CONTAINER,
        ORE,
        EXTRACTION,
        VAULT,
        SPAWNER,
        BOSS,
        DECOR
    }

    private final Type type;

    public MarkerBlock(Type type, Properties properties) {
        super(properties);
        this.type = type;
    }

    public Type type() {
        return type;
    }
}
