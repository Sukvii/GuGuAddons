package com.gugucraft.guguaddons.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.world.level.border.BorderChangeListener;
import net.minecraft.world.level.border.WorldBorder;

@Mixin(BorderChangeListener.DelegateBorderChangeListener.class)
public interface DelegateBorderChangeListenerAccessor {
    @Accessor("worldBorder")
    WorldBorder guguaddons$getWorldBorder();
}
