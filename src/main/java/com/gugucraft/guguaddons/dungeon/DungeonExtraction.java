package com.gugucraft.guguaddons.dungeon;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import javax.annotation.Nullable;

import com.gugucraft.guguaddons.block.custom.expedition.ExtractionPointBlock;
import com.gugucraft.guguaddons.dungeon.data.ExpeditionData;
import com.gugucraft.guguaddons.dungeon.gen.ActiveLayouts;
import com.gugucraft.guguaddons.dungeon.gen.RunLayout;
import com.gugucraft.guguaddons.dungeon.net.DungeonNetwork;
import com.gugucraft.guguaddons.registry.ModBlocks;
import com.gugucraft.guguaddons.stats.CurrencyLog;
import com.gugucraft.guguaddons.stats.RunRecords;

import dev.ithundxr.createnumismatics.Numismatics;
import dev.ithundxr.createnumismatics.content.backend.BankAccount;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Extraction (D7): channel on open points, conditional points (switch, keycard, timed) and paid extraction. */
public final class DungeonExtraction {
    private static final int PAID_CONFIRM_TICKS = 100;
    private static final Map<UUID, Long> PAID_CONFIRMATIONS = new HashMap<>();

    private DungeonExtraction() {
    }

    /* ---------------------------------------------------------------- per tick */

    /**
     * Tracks when points open and close, and updates the point blocks (open state, and the extracting look while
     * someone channels on them). Returns true if any point opened or closed, so HUDs are resent: their countdown to
     * a timed point's opening only runs locally from the last update.
     *
     * <p>Opening and closing is tracked by time, not by block: extraction rooms are in the outer ring, usually far
     * from everyone and unloaded, and a timed point could open and close again there unnoticed, leaving HUDs stuck
     * at "opens in 0:00". Blocks are brought up to date whenever their chunk is loaded.
     */
    static boolean tickPoints(ServerLevel level, DungeonRun run, long now) {
        boolean changed = false;
        long runTicks = now - run.startTick();
        for (ExtractionPoint point : run.extractionPoints()) {
            boolean open = point.isOpen(runTicks, run.params());
            changed |= point.updateOpen(open);
            BlockPos pos = point.pos();
            if (!level.isLoaded(pos)) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            if (!state.is(ModBlocks.EXTRACTION_POINT.get())) {
                continue;
            }
            boolean extracting = open && isChannelledOn(level, run, point);
            if (state.getValue(ExtractionPointBlock.OPEN) != open
                    || state.getValue(ExtractionPointBlock.EXTRACTING) != extracting) {
                level.setBlock(pos, state.setValue(ExtractionPointBlock.OPEN, open)
                        .setValue(ExtractionPointBlock.EXTRACTING, extracting), Block.UPDATE_CLIENTS);
            }
        }
        return changed;
    }

    private static boolean isChannelledOn(ServerLevel level, DungeonRun run, ExtractionPoint point) {
        double radius = run.params().extractionRadius();
        for (UUID id : run.channelTicks().keySet()) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
            if (player != null && player.level() == level
                    && point.contains(player.getX(), player.getY(), player.getZ(), radius)) {
                return true;
            }
        }
        return false;
    }

    static void showPoints(ServerLevel level, DungeonRun run, long now) {
        long runTicks = now - run.startTick();
        double radius = run.params().extractionRadius();
        for (ExtractionPoint point : run.extractionPoints()) {
            BlockPos pos = point.pos();
            if (!level.isLoaded(pos) || !point.isOpen(runTicks, run.params())) {
                continue;
            }
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5D, pos.getY() + 1.2D,
                    pos.getZ() + 0.5D, 6, radius * 0.5D, 0.4D, radius * 0.5D, 0.0D);
            level.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5D, pos.getY() + 1.5D, pos.getZ() + 0.5D, 2,
                    0.05D, 1.5D, 0.05D, 0.01D);
        }
    }

    /** Players whose started channel is held by {@link ChannelPause}, as last sent to their HUD. */
    private static final Set<UUID> PAUSED = new HashSet<>();

    /** Whether the player's extraction channel is currently held (for the HUD). */
    public static boolean isChannelPaused(UUID playerId) {
        return PAUSED.contains(playerId);
    }

    /** Channel progress of one inside, alive member. */
    static void tickChannel(DungeonSavedData data, DungeonRun run, RunMember member, ServerPlayer player, long now) {
        UUID id = member.playerId();
        int progress = run.channelTicksOf(id);
        long runTicks = now - run.startTick();
        ExtractionPoint point = pointAt(run, player);
        boolean open = point != null && point.isOpen(runTicks, run.params());
        if (!open) {
            PAUSED.remove(id);
            if (progress > 0) {
                run.channelTicks().remove(id);
                player.displayClientMessage(Component.translatable("message.guguaddons.expedition.extract.interrupted")
                        .withStyle(ChatFormatting.RED), true);
                DungeonNetwork.sendState(player, run, now);
            } else if (point != null && now % 40L == 0L) {
                player.displayClientMessage(lockedHint(point, runTicks, run.params()), true);
            }
            return;
        }
        // A started channel holds while the player is being hurt; the HUD bar freezes and shows why (no action bar
        // message: it would sit right on top of the bar).
        if (progress > 0 && ChannelPause.isPaused(id, now)) {
            if (PAUSED.add(id)) {
                DungeonNetwork.sendState(player, run, now);
            }
            return;
        }
        if (PAUSED.remove(id)) {
            DungeonNetwork.sendState(player, run, now);
        }
        int total = run.params().extractionChannelTicks();
        progress++;
        if (progress >= total) {
            run.channelTicks().remove(id);
            DungeonManager.extract(data, run, member, player, point.condition().name().toLowerCase(Locale.ROOT));
            return;
        }
        run.channelTicks().put(id, progress);
        if (progress == 1) {
            DungeonNetwork.sendState(player, run, now);
            player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE,
                    SoundSource.PLAYERS, 0.6F, 1.4F);
        }
        DungeonMobs.onChannelTick(player, run, point, progress, now);
    }

    private static Component lockedHint(ExtractionPoint point, long runTicks, RunParams params) {
        Component hint = switch (point.condition()) {
            case SWITCH -> Component.translatable("message.guguaddons.expedition.extract.need_switch");
            case KEYCARD -> Component.translatable("message.guguaddons.expedition.extract.need_keycard");
            case TIMED -> Component.translatable("message.guguaddons.expedition.extract.timed",
                    DungeonManager.formatTime(point.ticksUntilOpen(runTicks, params)));
            case NONE -> Component.empty();
        };
        return hint.copy().withStyle(ChatFormatting.YELLOW);
    }

    @Nullable
    private static ExtractionPoint pointAt(DungeonRun run, ServerPlayer player) {
        double radius = run.params().extractionRadius();
        for (ExtractionPoint point : run.extractionPoints()) {
            if (point.contains(player.getX(), player.getY(), player.getZ(), radius)) {
                return point;
            }
        }
        return null;
    }

    /* ---------------------------------------------------------------- conditions */

    /** Extraction keycard used on an extraction point block. */
    public static boolean useKeycard(ServerPlayer player, BlockPos pos, ItemStack stack) {
        DungeonRun run = DungeonManager.activeRunOf(player);
        if (run == null) {
            return false;
        }
        for (ExtractionPoint point : run.extractionPoints()) {
            if (!point.pos().equals(pos) || point.condition() != ExtractionPoint.Condition.KEYCARD) {
                continue;
            }
            if (point.unlocked()) {
                return false;
            }
            var keycard = BuiltInRegistries.ITEM.get(ExpeditionData.theme(run.params().theme()).extractionKeycard());
            if (!stack.is(keycard)) {
                player.displayClientMessage(Component.translatable("message.guguaddons.expedition.extract.need_keycard")
                        .withStyle(ChatFormatting.YELLOW), true);
                return false;
            }
            stack.consume(1, player);
            unlock(player.server, run, point);
            return true;
        }
        return false;
    }

    /** An extraction switch was pulled: open the switch points in the same room. */
    public static boolean pullSwitch(ServerPlayer player, BlockPos switchPos) {
        DungeonRun run = DungeonManager.activeRunOf(player);
        RunLayout layout = run == null ? null : ActiveLayouts.get(run.slot());
        if (run == null || layout == null) {
            return false;
        }
        boolean any = false;
        for (RunLayout.Piece piece : layout.pieces()) {
            if (!piece.box().isInside(switchPos)) {
                continue;
            }
            for (ExtractionPoint point : run.extractionPoints()) {
                if (point.condition() == ExtractionPoint.Condition.SWITCH && !point.unlocked()
                        && piece.box().isInside(point.pos())) {
                    unlock(player.server, run, point);
                    any = true;
                }
            }
        }
        if (any) {
            player.serverLevel().playSound(null, switchPos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 1.0F, 0.6F);
        }
        return any;
    }

    private static void unlock(MinecraftServer server, DungeonRun run, ExtractionPoint point) {
        point.unlock();
        DungeonSavedData.get(server).setDirty();
        ServerLevel level = DungeonDimension.get(server);
        if (level != null && level.isLoaded(point.pos())) {
            BlockState state = level.getBlockState(point.pos());
            if (state.is(ModBlocks.EXTRACTION_POINT.get())) {
                level.setBlock(point.pos(), state.setValue(ExtractionPointBlock.OPEN, true), Block.UPDATE_CLIENTS);
            }
            level.playSound(null, point.pos(), SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 1.0F, 1.2F);
        }
        DungeonManager.broadcastState(server, run);
        DungeonManager.tellRun(server, run, Component.translatable("message.guguaddons.expedition.extract.unlocked")
                .withStyle(ChatFormatting.GREEN));
    }

    /* ---------------------------------------------------------------- paid extraction */

    public static void usePaidTerminal(ServerPlayer player) {
        DungeonRun run = DungeonManager.activeRunOf(player);
        RunMember member = run == null ? null : run.member(player.getUUID());
        if (member == null) {
            return;
        }
        int price = Math.max(0, run.params().getInt(RunParams.PAID_EXTRACTION_PRICE));
        long now = player.server.getTickCount();
        Long confirmUntil = PAID_CONFIRMATIONS.get(player.getUUID());
        if (confirmUntil == null || confirmUntil < now) {
            PAID_CONFIRMATIONS.put(player.getUUID(), now + PAID_CONFIRM_TICKS);
            player.sendSystemMessage(Component.translatable("message.guguaddons.expedition.paid.confirm", price)
                    .withStyle(ChatFormatting.GOLD));
            return;
        }
        PAID_CONFIRMATIONS.remove(player.getUUID());
        if (price > 0) {
            BankAccount account = Numismatics.BANK.getOrCreateAccount(player.getUUID(), BankAccount.Type.PLAYER);
            if (!account.deduct(price, false)) {
                player.sendSystemMessage(Component.translatable("message.guguaddons.expedition.paid.insufficient",
                        price).withStyle(ChatFormatting.RED));
                return;
            }
        }
        if (price > 0) {
            CurrencyLog.record(player, CurrencyLog.PAID_EXTRACTION, -price);
        }
        player.sendSystemMessage(Component.translatable("message.guguaddons.expedition.paid.done", price)
                .withStyle(ChatFormatting.GREEN));
        DungeonManager.extract(DungeonSavedData.get(player.server), run, member, player, RunRecords.EXIT_PAID);
    }

    static void clear() {
        PAID_CONFIRMATIONS.clear();
    }
}
