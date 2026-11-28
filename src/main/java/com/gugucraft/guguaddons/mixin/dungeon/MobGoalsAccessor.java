package com.gugucraft.guguaddons.mixin.dungeon;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;

/** Lets dungeon code give mobs extra goals (see LauncherAttackGoal). */
@Mixin(Mob.class)
public interface MobGoalsAccessor {
    @Accessor("goalSelector")
    GoalSelector guguaddons$getGoalSelector();
}
