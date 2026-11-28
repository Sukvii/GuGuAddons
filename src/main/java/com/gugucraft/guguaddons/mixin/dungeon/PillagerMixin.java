package com.gugucraft.guguaddons.mixin.dungeon;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gugucraft.guguaddons.compat.tconstruct.TinkersBridge;

import net.minecraft.world.entity.monster.AbstractIllager;
import net.minecraft.world.entity.monster.Pillager;

/**
 * Pillagers hold a Tinkers' crossbow (given to expedition mobs, see LauncherAttackGoal) the way they hold a
 * crossbow: {@code getArmPose} only recognises {@code CrossbowItem}, so they would raise their arms to attack.
 * Charging already shows, since the goal sets the charging flag.
 */
@Mixin(Pillager.class)
public abstract class PillagerMixin {
    @Inject(method = "getArmPose", at = @At("RETURN"), cancellable = true)
    private void guguaddons$holdTinkersCrossbow(CallbackInfoReturnable<AbstractIllager.IllagerArmPose> cir) {
        AbstractIllager.IllagerArmPose pose = cir.getReturnValue();
        if ((pose == AbstractIllager.IllagerArmPose.ATTACKING || pose == AbstractIllager.IllagerArmPose.NEUTRAL)
                && TinkersBridge.launcher(((Pillager) (Object) this).getMainHandItem())
                        == TinkersBridge.Launcher.CROSSBOW) {
            cir.setReturnValue(AbstractIllager.IllagerArmPose.CROSSBOW_HOLD);
        }
    }
}
