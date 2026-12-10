package com.gugucraft.guguaddons.dungeon;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import javax.annotation.Nullable;

import org.joml.Vector3f;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.dungeon.net.DungeonDownedS2CPayload;
import com.gugucraft.guguaddons.dungeon.net.DungeonNetwork;
import com.gugucraft.guguaddons.registry.ModItems;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Downed and revived (D15). A lethal hit inside a run downs the player instead of killing them when a teammate is
 * still standing or they carry a revival injector they may still use. Downed players crawl, take no damage, cannot
 * heal, fight, use items, loot or extract, and mobs leave them alone. They bleed out after the run's
 * {@link RunParams#DOWNED_BLEED_SECONDS} unless a teammate revives them (sneaking within
 * {@link RunParams#REVIVE_RANGE} for {@link RunParams#REVIVE_SECONDS}, held while the reviver is hurt like the
 * extraction channel) or they inject themselves (once per run). Either holds the bleed timer. Every stand-up lowers
 * the maximum health for the rest of the run. Bleeding out, giving up, logging out while down and a team with nobody
 * left to help all end in a normal death (D1), settled by {@link DungeonDeaths}.
 *
 * <p>A teammate counts as standing while they are inside the run and not down, online or not, so a dropped
 * connection does not doom the downed at once; their bleed timer still runs. Nothing here is saved: a restart settles
 * every open run as an extraction (D1).
 */
@EventBusSubscriber(modid = GuGuAddons.MODID)
public final class DungeonDowned {
    public static final ResourceKey<DamageType> BLEED_OUT_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID, "expedition_bleed_out"));
    private static final ResourceLocation CRAWL_SLOWDOWN = id("downed_crawl");
    private static final ResourceLocation NO_JUMP = id("downed_no_jump");
    /** Permanent, so a relog during the run keeps it; removed whenever the run ends for the player. */
    private static final ResourceLocation REVIVE_PENALTY = id("revive_penalty");
    /** Speed while down, on top of the crawling pose's own slowdown. */
    private static final double CRAWL_SPEED_LOSS = 0.5D;
    private static final int SYNC_INTERVAL = 10;
    private static final double TARGET_DROP_RADIUS = 48.0D;
    private static final DustParticleOptions BEAM = new DustParticleOptions(new Vector3f(1.0F, 0.15F, 0.15F), 1.6F);

    private static final class Downed {
        final int runId;
        int bleedTicks;
        @Nullable
        UUID reviver;
        int reviveTicks;
        boolean revivePaused;
        boolean selfRescuing;

        Downed(int runId, int bleedTicks) {
            this.runId = runId;
            this.bleedTicks = bleedTicks;
        }

        boolean held() {
            return reviver != null || selfRescuing;
        }
    }

    private static final Map<UUID, Downed> DOWNED = new HashMap<>();
    /** Game time until which a player who just stood up takes no damage. */
    private static final Map<UUID, Long> SHIELDED_UNTIL = new HashMap<>();
    /** Players whose HUD shows downed state, so they get one clearing update when it ends. */
    private static final Set<UUID> SHOWN = new HashSet<>();
    /** Runs whose HUDs need an update this tick rather than at the next interval. */
    private static final Set<Integer> DIRTY = new HashSet<>();

    private DungeonDowned() {
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID, path);
    }

    /**
     * Whether the player is down. On the client this is read from the crawling pose the server's update forces on
     * the local player, so shared code (the injector, the interaction rules) can ask on both sides.
     */
    public static boolean isDowned(Player player) {
        if (player.level().isClientSide) {
            return player.getForcedPose() == Pose.SWIMMING && DungeonDimension.is(player.level());
        }
        return DOWNED.containsKey(player.getUUID());
    }

    private static boolean isInjector(ItemStack stack) {
        return stack.is(ModItems.REVIVAL_INJECTOR.get());
    }

    /** Inside the run and not down; offline members count (see the class comment). */
    private static boolean hasStanding(DungeonRun run, @Nullable UUID except) {
        for (RunMember member : run.members()) {
            if (member.isInside() && !member.playerId().equals(except) && !DOWNED.containsKey(member.playerId())) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasUsableInjector(DungeonRun run, ServerPlayer player) {
        return !run.hasSelfRescued(player.getUUID()) && player.getInventory().contains(DungeonDowned::isInjector);
    }

    /* ---------------------------------------------------------------- going down */

    /** Runs before everything else that reacts to a death, so a downing stops it from going any further. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Downed downed = DOWNED.remove(player.getUUID());
        if (downed != null) {
            // Dying while down (bled out, gave up, nobody left, void...): the real death, settled as usual.
            clearDownedState(player);
            SHIELDED_UNTIL.remove(player.getUUID());
            DIRTY.add(downed.runId);
            return;
        }
        if (!DungeonDimension.is(player.level()) || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            // The run's timeout, the void and /kill bypass invulnerability: no downing for those.
            return;
        }
        DungeonRun run = DungeonManager.runOf(player);
        RunMember member = run == null ? null : run.member(player.getUUID());
        if (member == null || !member.isInside()) {
            return;
        }
        if (!hasStanding(run, player.getUUID()) && !hasUsableInjector(run, player)) {
            return;
        }
        event.setCanceled(true);
        goDown(player, run, member);
    }

    private static void goDown(ServerPlayer player, DungeonRun run, RunMember member) {
        UUID id = player.getUUID();
        long now = DungeonManager.now(player.server);
        DOWNED.put(id, new Downed(run.id(), run.params().ticks(RunParams.DOWNED_BLEED_SECONDS)));
        SHIELDED_UNTIL.remove(id);
        player.setHealth(1.0F);
        player.stopUsingItem();
        player.stopRiding();
        player.setSprinting(false);
        player.clearFire();
        player.setForcedPose(Pose.SWIMMING);
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.addOrUpdateTransientModifier(new AttributeModifier(CRAWL_SLOWDOWN, -CRAWL_SPEED_LOSS,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        AttributeInstance jump = player.getAttribute(Attributes.JUMP_STRENGTH);
        if (jump != null) {
            jump.addOrUpdateTransientModifier(new AttributeModifier(NO_JUMP, -1.0D,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        if (run.channelTicks().remove(id) != null) {
            DungeonNetwork.sendState(player, run, now);
        }
        dropTargets(player);
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.PLAYER_HURT, SoundSource.PLAYERS,
                1.0F, 0.6F);
        boolean teammates = hasStanding(run, id);
        Component giveUp = Component.translatable("message.guguaddons.expedition.downed.give_up_button")
                .withStyle(style -> style.withColor(ChatFormatting.DARK_RED).withUnderlined(true)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/expedition giveup"))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                Component.translatable("message.guguaddons.expedition.downed.give_up_hover"))));
        player.sendSystemMessage(Component.translatable(teammates
                ? "message.guguaddons.expedition.downed.self"
                : "message.guguaddons.expedition.downed.self_alone").withStyle(ChatFormatting.RED)
                .append(" ").append(giveUp));
        Component notice = Component.translatable("message.guguaddons.expedition.downed.teammate", member.name())
                .withStyle(ChatFormatting.RED);
        for (RunMember other : run.members()) {
            ServerPlayer teammate = other.isInside() && !other.playerId().equals(id)
                    ? player.server.getPlayerList().getPlayer(other.playerId())
                    : null;
            if (teammate != null) {
                teammate.sendSystemMessage(notice);
            }
        }
        DIRTY.add(run.id());
        GuGuAddons.LOGGER.info("Player {} is down in dungeon run {}", member.name(), run.id());
    }

    /** Mobs chasing the player drop them; the target event keeps them from picking the player again. */
    private static void dropTargets(ServerPlayer player) {
        for (Mob mob : player.serverLevel().getEntitiesOfClass(Mob.class,
                player.getBoundingBox().inflate(TARGET_DROP_RADIUS))) {
            if (mob.getTarget() == player) {
                mob.setTarget(null);
            }
            Brain<?> brain = mob.getBrain();
            if (brain.hasMemoryValue(MemoryModuleType.ATTACK_TARGET)
                    && brain.getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null) == player) {
                brain.eraseMemory(MemoryModuleType.ATTACK_TARGET);
            }
        }
    }

    private static void clearDownedState(ServerPlayer player) {
        player.setForcedPose(null);
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(CRAWL_SLOWDOWN);
        }
        AttributeInstance jump = player.getAttribute(Attributes.JUMP_STRENGTH);
        if (jump != null) {
            jump.removeModifier(NO_JUMP);
        }
    }

    /* ---------------------------------------------------------------- per tick */

    /** Bleeding, reviving and the HUD of one run; called every tick for each open run. */
    static void tick(MinecraftServer server, DungeonRun run, long now) {
        List<UUID> downed = new ArrayList<>();
        for (Map.Entry<UUID, Downed> entry : DOWNED.entrySet()) {
            if (entry.getValue().runId == run.id()) {
                downed.add(entry.getKey());
            }
        }
        if (downed.isEmpty()) {
            if (DIRTY.remove(run.id()) || anyShown(run)) {
                sync(server, run);
            }
            return;
        }
        boolean changed = DIRTY.remove(run.id());
        Set<UUID> busy = new HashSet<>();
        for (UUID id : downed) {
            Downed state = DOWNED.get(id);
            if (state != null && state.reviver != null) {
                busy.add(state.reviver);
            }
        }
        double range = run.params().get(RunParams.REVIVE_RANGE);
        int reviveTotal = run.params().ticks(RunParams.REVIVE_SECONDS);
        for (UUID id : downed) {
            Downed state = DOWNED.get(id);
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            RunMember member = run.member(id);
            if (state == null) {
                continue;
            }
            if (player == null || member == null || !member.isInside() || player.isDeadOrDying()) {
                // Settled some other way, e.g. an admin extraction (logout and death are handled where they happen).
                DOWNED.remove(id);
                if (player != null && !player.isDeadOrDying()) {
                    clearDownedState(player);
                }
                changed = true;
                continue;
            }
            changed |= tickRevive(server, run, state, player, range, busy);
            ServerPlayer reviver = state.reviver == null ? null : server.getPlayerList().getPlayer(state.reviver);
            if (reviver != null && !state.revivePaused && ++state.reviveTicks >= reviveTotal) {
                standUp(player, run, member, reviver);
                changed = true;
                continue;
            }
            boolean selfRescuing = player.isUsingItem() && isInjector(player.getUseItem());
            if (selfRescuing != state.selfRescuing) {
                state.selfRescuing = selfRescuing;
                changed = true;
            }
            if (!state.held() && --state.bleedTicks <= 0) {
                bleedOut(player);
                changed = true;
                continue;
            }
            if (now % SYNC_INTERVAL == 0L) {
                player.serverLevel().sendParticles(BEAM, player.getX(), player.getY() + 3.0D, player.getZ(), 16,
                        0.05D, 2.5D, 0.05D, 0.0D);
            }
        }
        changed |= checkHopeless(server, run);
        if (changed || now % SYNC_INTERVAL == 0L) {
            sync(server, run);
        }
    }

    /** Keeps, drops or finds the downed player's reviver and holds the channel while they are hurt. */
    private static boolean tickRevive(MinecraftServer server, DungeonRun run, Downed state, ServerPlayer player,
            double range, Set<UUID> busy) {
        boolean changed = false;
        ServerPlayer reviver = state.reviver == null ? null : server.getPlayerList().getPlayer(state.reviver);
        if (state.reviver != null && (reviver == null || !canRevive(run, reviver, player, range))) {
            // Stopped sneaking, walked off, went down or left: the next try starts over.
            busy.remove(state.reviver);
            state.reviver = null;
            state.reviveTicks = 0;
            state.revivePaused = false;
            changed = true;
            reviver = null;
        }
        if (reviver == null) {
            reviver = findReviver(server, run, player, range, busy);
            if (reviver != null) {
                state.reviver = reviver.getUUID();
                state.reviveTicks = 0;
                busy.add(state.reviver);
                changed = true;
            }
        }
        if (reviver != null) {
            boolean paused = ChannelPause.isPaused(reviver.getUUID(), DungeonManager.now(server));
            if (paused != state.revivePaused) {
                state.revivePaused = paused;
                changed = true;
            }
        }
        return changed;
    }

    private static boolean canRevive(DungeonRun run, ServerPlayer reviver, ServerPlayer downed, double range) {
        RunMember member = run.member(reviver.getUUID());
        return member != null && member.isInside() && !DOWNED.containsKey(reviver.getUUID())
                && !reviver.isDeadOrDying() && !reviver.isSpectator() && reviver.isShiftKeyDown()
                && reviver.level() == downed.level() && reviver.distanceToSqr(downed) <= range * range;
    }

    @Nullable
    private static ServerPlayer findReviver(MinecraftServer server, DungeonRun run, ServerPlayer downed, double range,
            Set<UUID> busy) {
        ServerPlayer best = null;
        double bestDistance = Double.MAX_VALUE;
        for (RunMember member : run.members()) {
            if (busy.contains(member.playerId()) || member.playerId().equals(downed.getUUID())) {
                continue;
            }
            ServerPlayer candidate = server.getPlayerList().getPlayer(member.playerId());
            if (candidate != null && canRevive(run, candidate, downed, range)) {
                double distance = candidate.distanceToSqr(downed);
                if (distance < bestDistance) {
                    best = candidate;
                    bestDistance = distance;
                }
            }
        }
        return best;
    }

    /**
     * Nobody standing and nobody down with an injector they may use: nobody can help any more, everyone down dies.
     * Also covers the last standing teammate extracting or dying.
     */
    private static boolean checkHopeless(MinecraftServer server, DungeonRun run) {
        if (hasStanding(run, null)) {
            return false;
        }
        List<ServerPlayer> down = new ArrayList<>();
        for (RunMember member : run.members()) {
            ServerPlayer player = DOWNED.containsKey(member.playerId())
                    ? server.getPlayerList().getPlayer(member.playerId())
                    : null;
            if (player == null) {
                continue;
            }
            if (hasUsableInjector(run, player)) {
                return false;
            }
            down.add(player);
        }
        if (down.isEmpty()) {
            return false;
        }
        DungeonManager.tellRun(server, run, Component.translatable("message.guguaddons.expedition.downed.hopeless")
                .withStyle(ChatFormatting.DARK_RED));
        for (ServerPlayer player : down) {
            bleedOut(player);
        }
        return true;
    }

    /* ---------------------------------------------------------------- standing up and dying */

    private static void standUp(ServerPlayer player, DungeonRun run, RunMember member, @Nullable ServerPlayer reviver) {
        UUID id = player.getUUID();
        DOWNED.remove(id);
        clearDownedState(player);
        RunParams params = run.params();
        applyPenalty(player, params, run.addRevive(id));
        player.setHealth(Math.max(1.0F, player.getMaxHealth() * (float) params.get(RunParams.REVIVE_HEALTH)));
        SHIELDED_UNTIL.put(id, DungeonManager.now(player.server) + params.ticks(RunParams.REVIVE_INVULNERABLE_SECONDS));
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS,
                0.7F, 1.6F);
        DungeonManager.tellRun(player.server, run, (reviver != null
                ? Component.translatable("message.guguaddons.expedition.downed.revived", member.name(),
                        reviver.getGameProfile().getName())
                : Component.translatable("message.guguaddons.expedition.downed.self_rescued", member.name()))
                .withStyle(ChatFormatting.GREEN));
        DIRTY.add(run.id());
        GuGuAddons.LOGGER.info("Player {} stood up in dungeon run {} ({})", member.name(), run.id(),
                reviver != null ? "revived by " + reviver.getGameProfile().getName() : "self-rescue");
    }

    /** Ends a downed player's run with a normal death (D1); {@link #onLivingDeath} lets it through. */
    private static void bleedOut(ServerPlayer player) {
        DamageSource source = player.damageSources().source(BLEED_OUT_DAMAGE);
        player.hurt(source, Float.MAX_VALUE);
        if (!player.isDeadOrDying() && DOWNED.containsKey(player.getUUID())) {
            player.kill();
        }
    }

    /**
     * The revive penalty for the player's {@code revives}-th stand-up: each costs
     * {@link RunParams#REVIVE_MAX_HEALTH_STEP} of the maximum health, down to {@link RunParams#REVIVE_MAX_HEALTH_FLOOR}.
     */
    private static void applyPenalty(ServerPlayer player, RunParams params, int revives) {
        AttributeInstance maxHealth = player.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealth == null) {
            return;
        }
        double loss = Math.min(params.get(RunParams.REVIVE_MAX_HEALTH_STEP) * revives,
                1.0D - params.get(RunParams.REVIVE_MAX_HEALTH_FLOOR));
        if (loss <= 0.0D) {
            maxHealth.removeModifier(REVIVE_PENALTY);
            return;
        }
        maxHealth.addOrReplacePermanentModifier(new AttributeModifier(REVIVE_PENALTY, -loss,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    public static boolean hasPenalty(ServerPlayer player) {
        AttributeInstance maxHealth = player.getAttribute(Attributes.MAX_HEALTH);
        return maxHealth != null && maxHealth.hasModifier(REVIVE_PENALTY);
    }

    /** The run is over for the player: full maximum health again. */
    static void clearPenalty(ServerPlayer player) {
        AttributeInstance maxHealth = player.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealth != null) {
            maxHealth.removeModifier(REVIVE_PENALTY);
        }
    }

    /* ---------------------------------------------------------------- player actions */

    /** Whether the downed player may start injecting (server side; tells them why not). */
    public static boolean canSelfRescue(ServerPlayer player) {
        Downed state = DOWNED.get(player.getUUID());
        DungeonRun run = state == null ? null : DungeonSavedData.get(player.server).run(state.runId);
        if (run == null) {
            return false;
        }
        if (run.hasSelfRescued(player.getUUID())) {
            player.displayClientMessage(Component.translatable("message.guguaddons.expedition.injector.used")
                    .withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        return true;
    }

    /** A finished injection: stands the player up. Returns false (injector kept) if it does not count. */
    public static boolean selfRescue(ServerPlayer player) {
        Downed state = DOWNED.get(player.getUUID());
        DungeonRun run = state == null ? null : DungeonSavedData.get(player.server).run(state.runId);
        RunMember member = run == null ? null : run.member(player.getUUID());
        if (member == null || !canSelfRescue(player)) {
            return false;
        }
        run.markSelfRescued(player.getUUID());
        standUp(player, run, member, null);
        return true;
    }

    /** {@code /expedition giveup}: dies at once instead of waiting. */
    public static boolean giveUp(ServerPlayer player) {
        if (!DOWNED.containsKey(player.getUUID())) {
            return false;
        }
        bleedOut(player);
        return true;
    }

    /** {@code /gugudungeon down}: downs a player as a lethal hit would, whether or not anyone could help. */
    public static boolean forceDown(ServerPlayer player) {
        DungeonRun run = DungeonManager.activeRunOf(player);
        RunMember member = run == null ? null : run.member(player.getUUID());
        if (member == null || DOWNED.containsKey(player.getUUID()) || player.isDeadOrDying()) {
            return false;
        }
        goDown(player, run, member);
        return true;
    }

    /* ---------------------------------------------------------------- HUD */

    private static boolean anyShown(DungeonRun run) {
        for (RunMember member : run.members()) {
            if (SHOWN.contains(member.playerId())) {
                return true;
            }
        }
        return false;
    }

    private static void sync(MinecraftServer server, DungeonRun run) {
        int reviveTotal = run.params().ticks(RunParams.REVIVE_SECONDS);
        for (RunMember viewer : run.members()) {
            ServerPlayer player = server.getPlayerList().getPlayer(viewer.playerId());
            if (player == null) {
                continue;
            }
            DungeonDownedS2CPayload payload = viewer.isInside() ? payloadFor(server, run, viewer, reviveTotal)
                    : DungeonDownedS2CPayload.EMPTY;
            if (payload.isEmpty()) {
                if (SHOWN.remove(viewer.playerId())) {
                    DungeonNetwork.sendDowned(player, payload);
                }
            } else {
                SHOWN.add(viewer.playerId());
                DungeonNetwork.sendDowned(player, payload);
            }
        }
    }

    private static DungeonDownedS2CPayload payloadFor(MinecraftServer server, DungeonRun run, RunMember viewer,
            int reviveTotal) {
        UUID viewerId = viewer.playerId();
        Downed own = DOWNED.get(viewerId);
        DungeonDownedS2CPayload.Channel channel = DungeonDownedS2CPayload.Channel.NONE;
        if (own != null && own.reviver != null) {
            RunMember reviver = run.member(own.reviver);
            channel = new DungeonDownedS2CPayload.Channel(own.reviveTicks, reviveTotal, own.revivePaused, false,
                    reviver != null ? reviver.name() : "");
        }
        List<DungeonDownedS2CPayload.Teammate> teammates = new ArrayList<>();
        for (RunMember member : run.members()) {
            Downed state = DOWNED.get(member.playerId());
            if (state == null || member.playerId().equals(viewerId) || state.runId != run.id()) {
                continue;
            }
            if (viewerId.equals(state.reviver)) {
                channel = new DungeonDownedS2CPayload.Channel(state.reviveTicks, reviveTotal, state.revivePaused,
                        true, member.name());
            }
            ServerPlayer downed = server.getPlayerList().getPlayer(member.playerId());
            if (downed != null) {
                teammates.add(new DungeonDownedS2CPayload.Teammate(member.name(), downed.blockPosition(),
                        state.bleedTicks, state.held()));
            }
        }
        return new DungeonDownedS2CPayload(own != null ? own.bleedTicks : -1, own != null && own.held(), channel,
                teammates);
    }

    /* ---------------------------------------------------------------- what the downed cannot do */

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return;
        }
        UUID id = player.getUUID();
        if (DOWNED.containsKey(id)) {
            event.setCanceled(true);
            return;
        }
        Long until = SHIELDED_UNTIL.get(id);
        if (until != null) {
            if (DungeonManager.now(player.server) < until) {
                event.setCanceled(true);
            } else {
                SHIELDED_UNTIL.remove(id);
            }
        }
    }

    @SubscribeEvent
    public static void onHeal(LivingHealEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && DOWNED.containsKey(player.getUUID())) {
            event.setCanceled(true);
        }
    }

    /** Mobs never pick a downed player; whoever is still standing draws the attacks. */
    @SubscribeEvent
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        if (event.getNewAboutToBeSetTarget() instanceof ServerPlayer player && DOWNED.containsKey(player.getUUID())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onAttack(AttackEntityEvent event) {
        if (isDowned(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (isDowned(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        if (isDowned(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    /**
     * No blocks (containers, doors, switches, terminals) and no items but the injector. Not canceled outright: a
     * crawling player mostly looks at the floor, and the injector still has to be usable from there.
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!isDowned(event.getEntity())) {
            return;
        }
        event.setUseBlock(TriState.FALSE);
        if (!isInjector(event.getItemStack())) {
            event.setUseItem(TriState.FALSE);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (isDowned(event.getEntity()) && !isInjector(event.getItemStack())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
        }
    }

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (isDowned(event.getEntity())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
        }
    }

    @SubscribeEvent
    public static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        if (isDowned(event.getEntity())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
        }
    }

    @SubscribeEvent
    public static void onUseItemStart(LivingEntityUseItemEvent.Start event) {
        if (event.getEntity() instanceof Player player && isDowned(player) && !isInjector(event.getItem())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPickup(ItemEntityPickupEvent.Pre event) {
        if (isDowned(event.getPlayer())) {
            event.setCanPickup(TriState.FALSE);
        }
    }

    /* ---------------------------------------------------------------- leaving */

    /** Logging out while down counts as death (no hiding from the bleed timer); a server shutdown does not. */
    @SubscribeEvent
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (DOWNED.containsKey(player.getUUID()) && player.server.isRunning()) {
            GuGuAddons.LOGGER.info("Player {} logged out while down; counted as death",
                    player.getGameProfile().getName());
            bleedOut(player);
        }
        SHOWN.remove(player.getUUID());
        SHIELDED_UNTIL.remove(player.getUUID());
    }

    /** Server stopping: forget everyone down before the shutdown logs them out (the restart settles the runs). */
    static void clear() {
        DOWNED.clear();
        SHIELDED_UNTIL.clear();
        SHOWN.clear();
        DIRTY.clear();
    }

    /**
     * A run closed. Its downed players have all died by then (the run stays open while anyone is inside, and its
     * timeout kills everyone left), so this only guards against leftovers.
     */
    static void forgetRun(MinecraftServer server, int runId) {
        Iterator<Map.Entry<UUID, Downed>> it = DOWNED.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Downed> entry = it.next();
            if (entry.getValue().runId == runId) {
                it.remove();
                ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
                if (player != null) {
                    clearDownedState(player);
                }
            }
        }
        DIRTY.remove(runId);
    }
}
