package com.gugucraft.guguaddons.dungeon;

import java.util.EnumSet;

import javax.annotation.Nullable;

import com.gugucraft.guguaddons.compat.tconstruct.TinkersBridge;
import com.gugucraft.guguaddons.mixin.dungeon.MobGoalsAccessor;

import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Bogged;
import net.minecraft.world.entity.monster.CrossbowAttackMob;
import net.minecraft.world.entity.monster.Stray;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Lets a dungeon mob shoot a Tinkers' longbow or crossbow. Vanilla's bow and crossbow goals only recognise
 * {@code BowItem} / {@code CrossbowItem}, and Tinkers' launchers are neither (a skeleton would walk up and club with
 * one, a pillager would not attack at all), so this goal draws, aims and lets go itself and leaves the shot to
 * Tinkers' own code: the launcher's projectile damage and modifiers apply.
 *
 * <p>Shots are then brought in line with vanilla mobs: arrows fly at vanilla mob speed (Tinkers launches at about
 * twice that, and mobs never set a draw time, so every bow shot would be a fully charged crit), only crossbow arrows
 * crit (as in vanilla), the launcher loses no durability (vanilla skeletons' bows never do), and strays and bogged
 * still slow or poison with their arrows.
 */
public class LauncherAttackGoal extends Goal {
    /** Arrow speed of vanilla skeletons and pillagers. */
    private static final float ARROW_SPEED = 1.6F;
    private static final float RANGE = 15.0F;
    private static final int DRAW_TICKS = 20;
    private static final int CHARGE_TICKS = 25;
    private static final ThreadLocal<Shot> SHOT = new ThreadLocal<>();

    private record Shot(Mob shooter, boolean crossbow) {
    }

    private enum CrossbowState {
        UNCHARGED,
        CHARGING,
        CHARGED,
        READY
    }

    private final Mob mob;
    private final TinkersBridge.Launcher kind;
    private int seeTime;
    private int cooldown;
    private int strafeTime = -1;
    private boolean strafeClockwise;
    private boolean strafeBackwards;
    private CrossbowState crossbowState = CrossbowState.UNCHARGED;
    private int attackDelay;

    public LauncherAttackGoal(Mob mob, TinkersBridge.Launcher kind) {
        this.mob = mob;
        this.kind = kind;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    /** Adds the goal if the mob holds a Tinkers' launcher it can use. */
    static void addTo(Mob mob) {
        TinkersBridge.Launcher kind = TinkersBridge.launcher(mob.getMainHandItem());
        if (kind == TinkersBridge.Launcher.BOW
                || (kind == TinkersBridge.Launcher.CROSSBOW && mob instanceof CrossbowAttackMob)) {
            ((MobGoalsAccessor) mob).guguaddons$getGoalSelector().addGoal(3, new LauncherAttackGoal(mob, kind));
        }
    }

    /** Called when an arrow joins the level: normalises the arrows of a shot this goal is firing. */
    static void onArrowJoin(AbstractArrow arrow) {
        Shot shot = SHOT.get();
        if (shot == null || arrow.getOwner() != shot.shooter()) {
            return;
        }
        Vec3 motion = arrow.getDeltaMovement();
        double speed = motion.length();
        if (speed > 1.0E-4D) {
            arrow.setDeltaMovement(motion.scale(ARROW_SPEED / speed));
        }
        arrow.setCritArrow(shot.crossbow());
        MobEffectInstance effect = arrowEffect(shot.shooter());
        if (effect != null && arrow instanceof Arrow tipped) {
            tipped.addEffect(effect);
        }
    }

    /**
     * What strays and bogged put on their arrows in their own arrow code (vanilla {@code getArrow}), which Tinkers'
     * launchers bypass; added to the fired arrow the same way.
     */
    @Nullable
    private static MobEffectInstance arrowEffect(Mob shooter) {
        if (shooter instanceof Stray) {
            return new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 600);
        }
        if (shooter instanceof Bogged) {
            return new MobEffectInstance(MobEffects.POISON, 100);
        }
        return null;
    }

    private boolean holdingLauncher() {
        return TinkersBridge.launcher(mob.getMainHandItem()) == kind;
    }

    @Nullable
    private LivingEntity target() {
        LivingEntity target = mob.getTarget();
        return target != null && target.isAlive() ? target : null;
    }

    @Override
    public boolean canUse() {
        return target() != null && holdingLauncher();
    }

    @Override
    public boolean canContinueToUse() {
        return (canUse() || !mob.getNavigation().isDone()) && holdingLauncher();
    }

    @Override
    public void start() {
        super.start();
        mob.setAggressive(true);
    }

    @Override
    public void stop() {
        super.stop();
        mob.setAggressive(false);
        seeTime = 0;
        cooldown = 0;
        mob.stopUsingItem();
        if (mob instanceof CrossbowAttackMob crossbowMob) {
            crossbowMob.setChargingCrossbow(false);
        }
        if (crossbowState == CrossbowState.CHARGING) {
            crossbowState = CrossbowState.UNCHARGED;
        }
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        LivingEntity target = target();
        if (target == null) {
            return;
        }
        double distance = mob.distanceToSqr(target);
        boolean canSee = mob.getSensing().hasLineOfSight(target);
        if (canSee != seeTime > 0) {
            seeTime = 0;
        }
        seeTime += canSee ? 1 : -1;
        move(target, distance, canSee);
        if (kind == TinkersBridge.Launcher.BOW) {
            tickBow(target, canSee);
        } else {
            tickCrossbow(target, canSee);
        }
    }

    /** Close in until in range and in sight, then strafe like a skeleton does. */
    private void move(LivingEntity target, double distance, boolean canSee) {
        if (distance <= RANGE * RANGE && seeTime >= 20) {
            mob.getNavigation().stop();
            strafeTime++;
        } else {
            mob.getNavigation().moveTo(target, 1.0D);
            strafeTime = -1;
        }
        if (strafeTime >= 20) {
            if (mob.getRandom().nextFloat() < 0.3F) {
                strafeClockwise = !strafeClockwise;
            }
            if (mob.getRandom().nextFloat() < 0.3F) {
                strafeBackwards = !strafeBackwards;
            }
            strafeTime = 0;
        }
        if (strafeTime > -1) {
            if (distance > RANGE * RANGE * 0.75F) {
                strafeBackwards = false;
            } else if (distance < RANGE * RANGE * 0.25F) {
                strafeBackwards = true;
            }
            mob.getMoveControl().strafe(strafeBackwards ? -0.5F : 0.5F, strafeClockwise ? 0.5F : -0.5F);
            mob.lookAt(target, 30.0F, 30.0F);
        }
        mob.getLookControl().setLookAt(target, 30.0F, 30.0F);
    }

    private void tickBow(LivingEntity target, boolean canSee) {
        if (mob.isUsingItem()) {
            if (!canSee && seeTime < -60) {
                mob.stopUsingItem();
            } else if (canSee && mob.getTicksUsingItem() >= DRAW_TICKS) {
                aim(target);
                shoot(false, () -> mob.releaseUsingItem());
                cooldown = 20 + mob.getRandom().nextInt(20);
            }
        } else if (--cooldown <= 0 && seeTime >= -60) {
            mob.startUsingItem(InteractionHand.MAIN_HAND);
        }
    }

    private void tickCrossbow(LivingEntity target, boolean canSee) {
        CrossbowAttackMob crossbowMob = (CrossbowAttackMob) mob;
        switch (crossbowState) {
            case UNCHARGED -> {
                if (TinkersBridge.crossbowLoaded(mob.getMainHandItem())) {
                    crossbowState = CrossbowState.CHARGED;
                    attackDelay = 20;
                } else if (canSee || seeTime > -60) {
                    mob.startUsingItem(InteractionHand.MAIN_HAND);
                    crossbowMob.setChargingCrossbow(true);
                    crossbowState = CrossbowState.CHARGING;
                }
            }
            case CHARGING -> {
                if (!mob.isUsingItem()) {
                    crossbowMob.setChargingCrossbow(false);
                    crossbowState = CrossbowState.UNCHARGED;
                } else if (mob.getTicksUsingItem() >= CHARGE_TICKS) {
                    keepDurability(() -> mob.releaseUsingItem());
                    crossbowMob.setChargingCrossbow(false);
                    boolean loaded = TinkersBridge.crossbowLoaded(mob.getMainHandItem());
                    crossbowState = loaded ? CrossbowState.CHARGED : CrossbowState.UNCHARGED;
                    attackDelay = 20 + mob.getRandom().nextInt(20);
                }
            }
            case CHARGED -> {
                if (--attackDelay <= 0) {
                    crossbowState = CrossbowState.READY;
                }
            }
            case READY -> {
                if (canSee) {
                    aim(target);
                    shoot(true, () -> TinkersBridge.fireCrossbow(mob.getMainHandItem(), mob,
                            InteractionHand.MAIN_HAND));
                    crossbowState = CrossbowState.UNCHARGED;
                }
            }
        }
    }

    /**
     * Faces the mob where its arrow has to go: Tinkers fires along the shooter's rotation, so this sets it, with the
     * same lift vanilla skeletons add for an arrow at {@link #ARROW_SPEED}.
     */
    private void aim(LivingEntity target) {
        double dx = target.getX() - mob.getX();
        double dz = target.getZ() - mob.getZ();
        double dy = target.getY(0.3333D) - (mob.getEyeY() - 0.1D);
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
        float pitch = (float) -(Mth.atan2(dy + horizontal * 0.2D, horizontal) * Mth.RAD_TO_DEG);
        mob.setYRot(yaw);
        mob.setYHeadRot(yaw);
        mob.setYBodyRot(yaw);
        mob.setXRot(pitch);
    }

    private void shoot(boolean crossbow, Runnable fire) {
        SHOT.set(new Shot(mob, crossbow));
        try {
            keepDurability(fire);
        } finally {
            SHOT.remove();
        }
    }

    private void keepDurability(Runnable action) {
        ItemStack launcher = mob.getMainHandItem();
        int damage = launcher.getDamageValue();
        action.run();
        if (mob.getMainHandItem() == launcher) {
            launcher.setDamageValue(damage);
        }
    }
}
