package com.gugucraft.guguaddons.dungeon;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import javax.annotation.Nullable;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.dungeon.gen.ActiveLayouts;
import com.gugucraft.guguaddons.dungeon.gen.LayoutGenerator;
import com.gugucraft.guguaddons.dungeon.gen.RunLayout;
import com.gugucraft.guguaddons.dungeon.loot.CarriedItems;
import com.gugucraft.guguaddons.dungeon.net.DungeonNetwork;
import com.gugucraft.guguaddons.registry.ModStats;
import com.gugucraft.guguaddons.stats.RunRecords;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Run lifecycle: start, per-tick timer and extraction, death/timeout outcomes, login and restart settlement. */
public final class DungeonManager {
    /** Spawn offsets so team members do not stack on one block. */
    private static final int[][] SPAWN_OFFSETS = { { 0, 0 }, { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 }, { 1, 1 },
            { -1, -1 }, { 1, -1 }, { -1, 1 } };

    private DungeonManager() {
    }

    public static long now(MinecraftServer server) {
        return server.overworld().getGameTime();
    }

    /** Id of the run owning the given dungeon position, or 0. */
    public static int runIdAt(MinecraftServer server, Vec3 pos) {
        DungeonRun run = DungeonSavedData.get(server).runInSlot(DungeonDimension.slotAt(pos));
        return run == null ? 0 : run.id();
    }

    /** The run the player is INSIDE, or null. */
    @Nullable
    public static DungeonRun runOf(ServerPlayer player) {
        return DungeonSavedData.get(player.server).runOf(player.getUUID());
    }

    /** The run the player is INSIDE and physically in (in the dungeon dimension), or null. */
    @Nullable
    public static DungeonRun activeRunOf(ServerPlayer player) {
        if (!DungeonDimension.is(player.level())) {
            return null;
        }
        return runOf(player);
    }

    /* ---------------------------------------------------------------- start */

    /** Returns why the player cannot join a new run, or empty. */
    public static Optional<Component> entryProblem(ServerPlayer player) {
        if (player.isSpectator() || player.isDeadOrDying()) {
            return Optional.of(Component.translatable("message.guguaddons.expedition.entry.unavailable"));
        }
        if (runOf(player) != null || DungeonDimension.is(player.level())) {
            return Optional.of(Component.translatable("message.guguaddons.expedition.entry.already_inside"));
        }
        return DungeonEntryRules.check(player);
    }

    /**
     * Starts a run for the given roster (already validated) and teleports everyone in.
     *
     * @return the run, or null if it could not be created (the roster is told why)
     */
    @Nullable
    public static DungeonRun startRun(MinecraftServer server, @Nullable UUID teamId, List<ServerPlayer> roster,
            int tier, List<net.minecraft.resources.ResourceLocation> modifiers) {
        if (roster.isEmpty()) {
            return null;
        }
        ServerLevel level = DungeonDimension.get(server);
        if (level == null) {
            GuGuAddons.LOGGER.error("Dungeon dimension {} is missing; cannot start a run", DungeonDimension.LEVEL.location());
            tell(roster, Component.translatable("message.guguaddons.expedition.start.no_dimension").withStyle(ChatFormatting.RED));
            return null;
        }
        DungeonSavedData data = DungeonSavedData.get(server);
        int slot = data.allocateSlot();
        if (slot < 0) {
            tell(roster, Component.translatable("message.guguaddons.expedition.start.no_slot").withStyle(ChatFormatting.RED));
            return null;
        }
        int runId = data.allocateRunId();
        RunParams params = RunParams.forTier(tier);
        com.gugucraft.guguaddons.dungeon.permit.ExpeditionModifiers.apply(params, modifiers);
        BlockPos origin = DungeonDimension.slotOrigin(slot);

        RunLayout layout;
        try {
            layout = LayoutGenerator.generate(level, origin, slot, runId, params);
        } catch (LayoutGenerator.LayoutException | RuntimeException e) {
            GuGuAddons.LOGGER.error("Failed to generate dungeon run {} in slot {}", runId, slot, e);
            tell(roster, Component.translatable("message.guguaddons.expedition.start.failed").withStyle(ChatFormatting.RED));
            return null;
        }
        ActiveLayouts.put(layout);
        // Generate the start room before anyone arrives; the rest generates as players explore.
        int spawnChunkX = layout.spawn().getX() >> 4;
        int spawnChunkZ = layout.spawn().getZ() >> 4;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                level.getChunk(spawnChunkX + dx, spawnChunkZ + dz);
            }
        }

        long now = now(server);
        DungeonRun run = new DungeonRun(runId, slot, teamId, origin, layout.spawn(), now, now + params.durationTicks(),
                params, modifiers, System.currentTimeMillis());
        for (ExtractionPoint point : layout.extractionPoints()) {
            run.addExtractionPoint(point);
        }
        for (ServerPlayer player : roster) {
            RunMember member = new RunMember(player.getUUID(), player.getGameProfile().getName(),
                    ReturnPoint.of(player), RunMember.State.INSIDE);
            member.setPlayTicksAtStart(player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)));
            run.addMember(member);
        }
        data.addRun(run);
        GuGuAddons.LOGGER.info("Dungeon run {} started in slot {} (tier {}) for {}", runId, slot, params.tier(),
                roster.stream().map(p -> p.getGameProfile().getName()).toList());

        for (int i = 0; i < roster.size(); i++) {
            ServerPlayer player = roster.get(i);
            int[] offset = SPAWN_OFFSETS[i % SPAWN_OFFSETS.length];
            BlockPos spawn = layout.spawn();
            InventoryBackups.create(player, InventoryBackups.Kind.ENTRY);
            DungeonTransfers.teleportSafely(player, level, spawn.getX() + 0.5D + offset[0], spawn.getY(),
                    spawn.getZ() + 0.5D + offset[1], player.getYRot(), 0.0F);
            player.awardStat(ModStats.DUNGEON_RUNS_ENTERED.get());
            player.sendSystemMessage(Component.translatable("message.guguaddons.expedition.start.entered",
                    formatTime(params.durationTicks())).withStyle(ChatFormatting.GOLD));
            DungeonNetwork.sendState(player, run, now);
            DungeonCarry.enter(player, run);
        }
        return run;
    }

    /* ---------------------------------------------------------------- tick */

    public static void tick(MinecraftServer server) {
        DungeonSavedData data = DungeonSavedData.get(server);
        if (data.runs().isEmpty()) {
            return;
        }
        long now = now(server);
        ServerLevel level = DungeonDimension.get(server);
        if (level != null && now % 20L == 0L) {
            DungeonMobs.tickSpecials(level);
        }
        if (level != null && now % 5L == 0L) {
            DungeonMobs.tickBossBars(level);
        }
        for (DungeonRun run : data.runsSnapshot()) {
            if (now >= run.endTick()) {
                timeout(server, data, run);
                continue;
            }
            if (level != null) {
                if (now % 5L == 0L && DungeonExtraction.tickPoints(level, run, now)) {
                    broadcastState(server, run);
                }
                tickMembers(server, data, level, run, now);
                DungeonDowned.tick(server, run, now);
                if (now % 20L == 0L) {
                    DungeonMobs.tickRoaming(level, run, now);
                }
            }
            if (!run.hasMemberInside()) {
                closeRun(server, data, run, RunRecords.END_FINISHED);
            } else if (level != null && now % 10L == 0L) {
                DungeonExtraction.showPoints(level, run, now);
            }
        }
    }

    private static void tickMembers(MinecraftServer server, DungeonSavedData data, ServerLevel level, DungeonRun run,
            long now) {
        for (RunMember member : new ArrayList<>(run.members())) {
            if (!member.isInside()) {
                continue;
            }
            UUID id = member.playerId();
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null || player.isDeadOrDying()) {
                run.channelTicks().remove(id);
                continue;
            }
            if (!DungeonDimension.is(player.level()) || DungeonDimension.slotAt(player.position()) != run.slot()) {
                // Got out without extracting (a teleport that skipped the travel check) or out of the run's area.
                if (!player.isSpectator()) {
                    pullBack(level, run, member, player);
                }
                continue;
            }
            if (DungeonDowned.isDowned(player)) {
                // Downed players cannot extract; a channel they had going is lost.
                if (run.channelTicks().remove(id) != null) {
                    DungeonNetwork.sendState(player, run, now);
                }
            } else {
                DungeonExtraction.tickChannel(data, run, member, player, now);
            }
            if (now % 10L == 0L) {
                DungeonCarry.tick(player, run);
            }
        }
    }

    /* ---------------------------------------------------------------- outcomes */

    /**
     * Successful extraction: the loot becomes the player's, then back to where they entered. {@code exit} names how
     * they left for the run record: the extraction point's condition, {@link RunRecords#EXIT_PAID} or
     * {@link RunRecords#EXIT_COMMAND}.
     */
    public static void extract(DungeonSavedData data, DungeonRun run, RunMember member, ServerPlayer player,
            String exit) {
        InventoryBackups.create(player, InventoryBackups.Kind.EXTRACT);
        member.finish(RunMember.Outcome.EXTRACTED, exit, now(player.server));
        data.setMemberState(run, member, RunMember.State.EXTRACTED);
        CarriedItems.processPlayer(player, CarriedItems::clearAll, ignored -> {
        });
        player.awardStat(ModStats.DUNGEON_EXTRACTIONS.get());
        DungeonNetwork.sendClear(player);
        member.returnPoint().teleport(player);
        DungeonCarry.leave(player);
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS,
                0.8F, 1.0F);
        player.sendSystemMessage(Component.translatable("message.guguaddons.expedition.extract.success")
                .withStyle(ChatFormatting.GREEN));
        tellInside(player.server, run, Component.translatable("message.guguaddons.expedition.extract.teammate",
                member.name()).withStyle(ChatFormatting.GREEN));
        GuGuAddons.LOGGER.info("Player {} extracted from dungeon run {}", member.name(), run.id());
    }

    /** Called by the death handler once the player's items are settled. */
    static void onMemberDied(DungeonRun run, RunMember member, ServerPlayer player, boolean timeout) {
        DungeonSavedData data = DungeonSavedData.get(player.server);
        member.finish(timeout ? RunMember.Outcome.TIMEOUT : RunMember.Outcome.DIED, null, now(player.server));
        data.setMemberState(run, member, RunMember.State.DEAD);
        run.channelTicks().remove(member.playerId());
        player.awardStat(ModStats.DUNGEON_DEATHS.get());
        if (timeout) {
            player.awardStat(ModStats.DUNGEON_TIMEOUTS.get());
        }
        DungeonNetwork.sendClear(player);
        tellInside(player.server, run, Component.translatable("message.guguaddons.expedition.death.teammate",
                member.name()).withStyle(ChatFormatting.RED));
        GuGuAddons.LOGGER.info("Player {} died in dungeon run {}{}", member.name(), run.id(), timeout ? " (timeout)" : "");
    }

    /** Timer ran out: everyone still inside counts as dead. */
    private static void timeout(MinecraftServer server, DungeonSavedData data, DungeonRun run) {
        for (RunMember member : new ArrayList<>(run.members())) {
            if (!member.isInside()) {
                continue;
            }
            ServerPlayer player = server.getPlayerList().getPlayer(member.playerId());
            if (player == null) {
                data.putPending(member.playerId(),
                        new PendingSettlement(run.id(), PendingSettlement.Outcome.DIED, member.returnPoint()));
                member.finish(RunMember.Outcome.OFFLINE_TIMEOUT, null, now(server));
                data.setMemberState(run, member, RunMember.State.DEAD);
                continue;
            }
            if (DungeonDimension.is(player.level()) && !player.isDeadOrDying()) {
                DamageSource source = player.damageSources().source(DungeonDimension.TIMEOUT_DAMAGE);
                player.hurt(source, Float.MAX_VALUE);
                if (!player.isDeadOrDying()) {
                    player.kill();
                }
            }
            if (member.isInside()) {
                // The death was prevented or the player was not in the dungeon: settle without a body.
                abandon(data, run, member, player, true);
            }
        }
        closeRun(server, data, run, RunRecords.END_TIMEOUT);
    }

    /** Settles an INSIDE member as dead without a death (loot removed, sent back if still in the dungeon). */
    private static void abandon(DungeonSavedData data, DungeonRun run, RunMember member, ServerPlayer player,
            boolean timeout) {
        InventoryBackups.create(player, InventoryBackups.Kind.DEATH);
        List<ItemStack> pocket = DungeonCarry.takePocket(player);
        CarriedItems.processPlayer(player, CarriedItems.takeLootOf(run.id()), ignored -> {
        });
        onMemberDied(run, member, player, timeout);
        if (DungeonDimension.is(player.level())) {
            member.returnPoint().teleport(player);
        }
        DungeonCarry.give(player, pocket);
        player.sendSystemMessage(Component.translatable("message.guguaddons.expedition.death.loot_lost")
                .withStyle(ChatFormatting.RED));
    }

    /**
     * Brings a member who is inside a run but not in its area back to the start. Leaving only happens through
     * extraction, so this is never settled as a death: a mod teleport that slipped past the travel check must not
     * cost the player their loot.
     */
    private static void pullBack(ServerLevel level, DungeonRun run, RunMember member, ServerPlayer player) {
        GuGuAddons.LOGGER.warn("Player {} was outside dungeon run {} without extracting (at {} {}); bringing them"
                + " back to the start", member.name(), run.id(), player.level().dimension().location(),
                player.blockPosition().toShortString());
        BlockPos spawn = run.spawn();
        DungeonTransfers.teleportSafely(player, level, spawn.getX() + 0.5D, spawn.getY(), spawn.getZ() + 0.5D,
                player.getYRot(), player.getXRot());
        player.displayClientMessage(Component.translatable("message.guguaddons.expedition.travel.pulled_back")
                .withStyle(ChatFormatting.YELLOW), true);
    }

    private static void closeRun(MinecraftServer server, DungeonSavedData data, DungeonRun run, String end) {
        long now = now(server);
        for (RunMember member : run.members()) {
            if (member.isInside()) {
                // Should not happen; never strand a player.
                data.putPending(member.playerId(),
                        new PendingSettlement(run.id(), PendingSettlement.Outcome.EXTRACTED, member.returnPoint()));
                member.finish(RunMember.Outcome.STRANDED, null, now);
            }
        }
        RunRecords.append(server, run, now, end);
        data.removeRun(run.id());
        ActiveLayouts.remove(run.slot());
        DungeonMobs.forgetRun(run.id());
        DungeonDowned.forgetRun(server, run.id());
        ServerLevel level = DungeonDimension.get(server);
        if (level != null) {
            BlockPos origin = run.origin();
            int half = DungeonDimension.SLOT_HALF_EXTENT;
            AABB area = new AABB(origin.getX() - half, level.getMinBuildHeight(), origin.getZ() - half,
                    origin.getX() + half, level.getMaxBuildHeight(), origin.getZ() + half);
            for (Entity entity : level.getEntities((Entity) null, area, entity -> !(entity instanceof Player))) {
                entity.discard();
            }
        }
        GuGuAddons.LOGGER.info("Dungeon run {} closed", run.id());
    }

    /* ---------------------------------------------------------------- login / restart */

    public static void onPlayerLoggedIn(ServerPlayer player) {
        DungeonSavedData data = DungeonSavedData.get(player.server);
        PendingSettlement settlement = data.takePending(player.getUUID());
        if (settlement != null) {
            applySettlement(player, settlement);
            return;
        }
        DungeonRun run = data.runOf(player.getUUID());
        if (run != null) {
            RunMember member = run.member(player.getUUID());
            if (member == null || player.isDeadOrDying()) {
                return;
            }
            if (!DungeonDimension.is(player.level())) {
                ServerLevel level = DungeonDimension.get(player.server);
                if (level == null) {
                    abandon(data, run, member, player, false);
                    return;
                }
                pullBack(level, run, member, player);
            }
            DungeonNetwork.sendState(player, run, now(player.server));
            player.sendSystemMessage(Component.translatable("message.guguaddons.expedition.resume",
                    formatTime(run.remainingTicks(now(player.server)))).withStyle(ChatFormatting.GOLD));
            return;
        }
        if (DungeonDimension.is(player.level()) && !player.isDeadOrDying() && !player.hasPermissions(2)) {
            // In the dungeon without a run (e.g. the run was closed while the player was away).
            InventoryBackups.create(player, InventoryBackups.Kind.EXTRACT);
            CarriedItems.processPlayer(player, CarriedItems::clearAll, ignored -> {
            });
            ReturnPoint.teleportToWorldSpawn(player);
            DungeonCarry.leave(player);
        }
    }

    private static void applySettlement(ServerPlayer player, PendingSettlement settlement) {
        InventoryBackups.create(player, settlement.outcome() == PendingSettlement.Outcome.EXTRACTED
                ? InventoryBackups.Kind.EXTRACT
                : InventoryBackups.Kind.DEATH);
        // The pocket survives either outcome: out first, so a death settlement does not take its loot.
        List<ItemStack> pocket = DungeonCarry.takePocket(player);
        if (settlement.outcome() == PendingSettlement.Outcome.EXTRACTED) {
            CarriedItems.processPlayer(player, CarriedItems::clearAll, ignored -> {
            });
            player.awardStat(ModStats.DUNGEON_EXTRACTIONS.get());
            player.sendSystemMessage(Component.translatable("message.guguaddons.expedition.settled.extracted")
                    .withStyle(ChatFormatting.GREEN));
        } else {
            CarriedItems.processPlayer(player, CarriedItems.takeLootOf(settlement.runId()), ignored -> {
            });
            player.awardStat(ModStats.DUNGEON_DEATHS.get());
            player.awardStat(ModStats.DUNGEON_TIMEOUTS.get());
            player.sendSystemMessage(Component.translatable("message.guguaddons.expedition.settled.died")
                    .withStyle(ChatFormatting.RED));
        }
        DungeonNetwork.sendClear(player);
        if (DungeonDimension.is(player.level()) && !player.isDeadOrDying()) {
            settlement.returnPoint().teleport(player);
        }
        DungeonCarry.give(player, pocket);
        GuGuAddons.LOGGER.info("Applied pending {} settlement of dungeon run {} to {}", settlement.outcome(),
                settlement.runId(), player.getGameProfile().getName());
    }

    /** Server start: every run still open counts as a successful extraction for everyone inside. */
    public static void settleAllOnStartup(MinecraftServer server, boolean dimensionWiped) {
        DungeonSavedData data = DungeonSavedData.get(server);
        long now = now(server);
        for (DungeonRun run : data.runsSnapshot()) {
            for (RunMember member : run.members()) {
                if (member.isInside()) {
                    data.putPending(member.playerId(), new PendingSettlement(run.id(),
                            PendingSettlement.Outcome.EXTRACTED, member.returnPoint()));
                    member.finish(RunMember.Outcome.RESTART, null, now);
                }
            }
            RunRecords.append(server, run, now, RunRecords.END_RESTART);
            data.removeRun(run.id());
            GuGuAddons.LOGGER.info("Dungeon run {} was open at shutdown; settled as extraction", run.id());
        }
        if (dimensionWiped) {
            data.onDimensionWiped();
        }
    }

    /* ---------------------------------------------------------------- admin */

    /** Builds a layout in a fresh slot without a run (admin preview); returns the spawn or null. */
    @Nullable
    public static BlockPos previewLayout(MinecraftServer server, int tier) {
        ServerLevel level = DungeonDimension.get(server);
        if (level == null) {
            return null;
        }
        DungeonSavedData data = DungeonSavedData.get(server);
        int slot = data.allocateSlot();
        if (slot < 0) {
            return null;
        }
        try {
            RunLayout layout = LayoutGenerator.generate(level, DungeonDimension.slotOrigin(slot), slot,
                    data.allocateRunId(), RunParams.forTier(tier));
            ActiveLayouts.put(layout);
            return layout.spawn();
        } catch (LayoutGenerator.LayoutException | RuntimeException e) {
            GuGuAddons.LOGGER.error("Failed to generate a preview layout", e);
            return null;
        }
    }

    /** Sets the remaining time of a run (admin/testing). */
    public static void setRemaining(MinecraftServer server, DungeonRun run, int ticks) {
        long now = now(server);
        run.setEndTick(now + Math.max(0, ticks));
        DungeonSavedData.get(server).setDirty();
        for (RunMember member : run.members()) {
            ServerPlayer player = server.getPlayerList().getPlayer(member.playerId());
            if (player != null && member.isInside()) {
                DungeonNetwork.sendState(player, run, now);
            }
        }
    }

    /* ---------------------------------------------------------------- helpers */

    public static String formatTime(int ticks) {
        int seconds = Math.max(0, ticks) / 20;
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }

    private static void tell(List<ServerPlayer> players, Component message) {
        for (ServerPlayer player : players) {
            player.sendSystemMessage(message);
        }
    }

    /** Resends the HUD state to every member inside. */
    public static void broadcastState(MinecraftServer server, DungeonRun run) {
        long now = now(server);
        for (RunMember member : run.members()) {
            ServerPlayer player = member.isInside() ? server.getPlayerList().getPlayer(member.playerId()) : null;
            if (player != null) {
                DungeonNetwork.sendState(player, run, now);
            }
        }
    }

    public static void tellRun(MinecraftServer server, DungeonRun run, Component message) {
        tellInside(server, run, message);
    }

    private static void tellInside(MinecraftServer server, DungeonRun run, Component message) {
        for (RunMember member : run.members()) {
            if (!member.isInside()) {
                continue;
            }
            ServerPlayer player = server.getPlayerList().getPlayer(member.playerId());
            if (player != null) {
                player.sendSystemMessage(message);
            }
        }
    }
}
