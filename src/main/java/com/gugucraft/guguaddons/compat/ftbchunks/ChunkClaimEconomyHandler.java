package com.gugucraft.guguaddons.compat.ftbchunks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.compat.numismatics.NumismaticsAccountHelper;
import com.gugucraft.guguaddons.config.Config;

import dev.architectury.event.CompoundEventResult;
import dev.ftb.mods.ftbchunks.api.ChunkTeamData;
import dev.ftb.mods.ftbchunks.api.ClaimResult;
import dev.ftb.mods.ftbchunks.api.ClaimedChunk;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.event.ClaimedChunkEvent;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.Team;
import dev.ithundxr.createnumismatics.Numismatics;
import dev.ithundxr.createnumismatics.content.backend.BankAccount;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = GuGuAddons.MODID)
public class ChunkClaimEconomyHandler {
    private static final Map<UUID, PendingClaimSession> PENDING_SESSIONS = new HashMap<>();
    private static final Map<UUID, ClaimAttempt> BYPASS_CLAIMS = new HashMap<>();
    private static final AtomicInteger NEXT_SESSION_ID = new AtomicInteger(1);

    private static final String MSG_CONFIRM_REQUIRED = "message.guguaddons.chunk_claim_confirmation_required";
    private static final String MSG_CONFIRM_CANCELLED = "message.guguaddons.chunk_claim_confirmation_cancelled";
    private static final String MSG_CONFIRM_TIMEOUT = "message.guguaddons.chunk_claim_confirmation_timeout";
    private static final String MSG_NO_VALID_CHUNKS = "message.guguaddons.chunk_claim_no_valid_targets";
    private static final String MSG_TEAM_NOT_FOUND = "message.guguaddons.chunk_claim_team_not_found";
    private static final String MSG_TOO_EXPENSIVE = "message.guguaddons.chunk_claim_split_batch";
    private static final String MSG_CHANGED = "message.guguaddons.chunk_claim_session_changed";
    private static final String MSG_PENDING = "message.guguaddons.chunk_claim_pending";
    private static final String MSG_NOT_ENOUGH_FUNDS = "message.guguaddons.chunk_claim_insufficient_funds";
    private static final String MSG_CLAIM_RESULT = "message.guguaddons.chunk_claim_result";
    private static final String MSG_REFUND_RECEIVED = "message.guguaddons.chunk_refund_received";
    private static final String MSG_PROCESSING_FAILED = "message.guguaddons.chunk_claim_processing_failed";

    private static volatile boolean initialized = false;

    public static void init() {
        if (initialized) {
            return;
        }

        ClaimedChunkEvent.BEFORE_CLAIM.register(ChunkClaimEconomyHandler::onBeforeClaim);
        ClaimedChunkEvent.AFTER_UNCLAIM.register(ChunkClaimEconomyHandler::onAfterUnclaim);
        initialized = true;
    }

    private static CompoundEventResult<ClaimResult> onBeforeClaim(CommandSourceStack source, ClaimedChunk chunk) {
        int unitPrice = getClaimPrice();
        if (unitPrice <= 0 || !(source.getEntity() instanceof ServerPlayer player)) {
            return CompoundEventResult.pass();
        }

        ChunkDimPos key = chunk.getPos();
        UUID teamId = chunk.getTeamData().getTeam().getId();
        ClaimAttempt attempt = BYPASS_CLAIMS.get(player.getUUID());
        if (attempt != null && attempt.pos().equals(key) && attempt.teamId().equals(teamId)) {
            BYPASS_CLAIMS.remove(player.getUUID());
            return CompoundEventResult.pass();
        }
        if (ChunkClaimEconomySavedData.get(source.getServer()).isPending(key)) {
            return CompoundEventResult.interruptFalse(ClaimResult.customProblem(MSG_PENDING));
        }

        long tick = player.serverLevel().getServer().getTickCount();
        PendingClaimSession session = PENDING_SESSIONS.get(player.getUUID());
        boolean mustCreateSession = session == null
                || session.prompted
                || !session.teamId.equals(teamId)
                || tick - session.captureStartTick > 1;

        if (mustCreateSession) {
            session = new PendingClaimSession(
                    NEXT_SESSION_ID.getAndIncrement(),
                    player.getUUID(),
                    teamId,
                    tick);
            PENDING_SESSIONS.put(player.getUUID(), session);
        }

        session.claims.add(key);
        session.promptAtTick = tick + 1;

        return CompoundEventResult.interruptFalse(ClaimResult.customProblem(MSG_CONFIRM_REQUIRED));
    }

    private static void onAfterUnclaim(CommandSourceStack source, ClaimedChunk chunk) {
        MinecraftServer server = source.getServer();
        if (server == null) {
            return;
        }

        ChunkClaimEconomySavedData savedData = ChunkClaimEconomySavedData.get(server);
        // Unclaim is proof of the previous owner, even if a query was pending.
        savedData.settleClaim(chunk.getPos(), chunk.getTeamData().getTeam().getId());
        Optional<ChunkClaimEconomySavedData.ClaimPayment> removed = savedData.removeClaim(chunk.getPos());
        if (removed.isEmpty()) {
            return;
        }

        double ratio = getUnclaimRefundRatio();
        if (ratio <= 0D) {
            return;
        }

        ChunkClaimEconomySavedData.ClaimPayment payment = removed.get();
        long refund = (long) Math.floor(payment.paidAmount() * ratio);
        if (refund <= 0) {
            return;
        }
        savedData.addPendingRefund(payment.payerId(), refund);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        ChunkClaimEconomySavedData data = ChunkClaimEconomySavedData.get(server);
        if (server.getTickCount() % 20 == 0) {
            for (ChunkDimPos pos : data.pendingClaims()) {
                try {
                    data.settleClaim(pos, ownerOf(pos));
                } catch (RuntimeException unavailable) {
                    // Leave the reservation persisted, without spamming the log every second.
                    if (server.getTickCount() % 1200 == 0) {
                        GuGuAddons.LOGGER.warn("Claim settlement still pending at {}", pos, unavailable);
                    }
                }
            }
        }
        flushPendingRefunds(server, data);

        if (PENDING_SESSIONS.isEmpty()) {
            return;
        }

        long tick = server.getTickCount();
        int timeout = getConfirmTimeoutTicks();

        Iterator<PendingClaimSession> iterator = PENDING_SESSIONS.values().iterator();
        while (iterator.hasNext()) {
            PendingClaimSession session = iterator.next();
            ServerPlayer player = server.getPlayerList().getPlayer(session.playerId);
            if (player == null) {
                iterator.remove();
                continue;
            }

            if (!session.prompted && tick >= session.promptAtTick) {
                session.unitPrice = getClaimPrice();
                long total = (long) session.unitPrice * session.claims.size();
                if (total <= 0 || total > Integer.MAX_VALUE) {
                    iterator.remove();
                    ChunkClaimEconomyNetwork.sendToast(player, total <= 0 ? MSG_CHANGED : MSG_TOO_EXPENSIVE);
                    continue;
                }
                session.prompted = true;
                session.promptedTick = tick;
                ChunkClaimEconomyNetwork.sendClaimPrompt(player, session.id, session.claims.size(), (int) total);
                continue;
            }

            if (session.prompted && tick - session.promptedTick > timeout) {
                ChunkClaimEconomyNetwork.sendToast(player, MSG_CONFIRM_TIMEOUT);
                iterator.remove();
            }
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        PENDING_SESSIONS.clear();
        BYPASS_CLAIMS.clear();
        NEXT_SESSION_ID.set(1);
    }

    private static void flushPendingRefunds(MinecraftServer server, ChunkClaimEconomySavedData savedData) {
        for (Map.Entry<UUID, Long> entry : savedData.getPendingRefundsSnapshot().entrySet()) {
            long totalRefund = entry.getValue();
            if (totalRefund <= 0L) {
                continue;
            }

            UUID payerId = entry.getKey();
            BankAccount account = Numismatics.BANK.getOrCreateAccount(payerId, BankAccount.Type.PLAYER);
            int deposited = NumismaticsAccountHelper.depositUpToCapacity(account, totalRefund);
            if (deposited <= 0) {
                continue;
            }
            savedData.consumePendingRefund(payerId, deposited);

            ServerPlayer payer = server.getPlayerList().getPlayer(payerId);
            if (payer != null) {
                ChunkClaimEconomyNetwork.sendToast(payer, MSG_REFUND_RECEIVED, formatSpurs(deposited));
            }
        }
    }

    public static void confirmSession(ServerPlayer player, int sessionId) {
        PendingClaimSession session = PENDING_SESSIONS.get(player.getUUID());
        if (session == null || session.id != sessionId) {
            return;
        }

        PENDING_SESSIONS.remove(player.getUUID());
        MinecraftServer server = player.serverLevel().getServer();
        if (!session.prompted || server.getTickCount() - session.promptedTick > getConfirmTimeoutTicks()) {
            ChunkClaimEconomyNetwork.sendToast(player, MSG_CONFIRM_TIMEOUT);
            return;
        }
        int unitPrice = session.unitPrice;
        if (unitPrice <= 0 || unitPrice != getClaimPrice()) {
            ChunkClaimEconomyNetwork.sendToast(player, MSG_CHANGED);
            return;
        }

        Optional<Team> teamOpt = FTBTeamsAPI.api().getManager().getTeamByID(session.teamId);
        if (teamOpt.isEmpty()) {
            ChunkClaimEconomyNetwork.sendToast(player, MSG_TEAM_NOT_FOUND);
            return;
        }

        ChunkTeamData teamData = FTBChunksAPI.api().getManager().getOrCreateData(teamOpt.get());
        // Match FTB Chunks' explicit team selection, including the operator override.
        if (!player.hasPermissions(2) && (!teamData.isTeamMember(player.getUUID())
                || FTBTeamsAPI.api().getManager().getTeamForPlayer(player)
                        .filter(team -> team.getId().equals(session.teamId)).isEmpty())) {
            ChunkClaimEconomyNetwork.sendToast(player, MSG_CHANGED);
            return;
        }

        ChunkClaimEconomySavedData savedData = ChunkClaimEconomySavedData.get(server);
        List<ChunkDimPos> targets = new ArrayList<>();
        for (ChunkDimPos pos : session.claims) {
            if (!savedData.isPending(pos) && FTBChunksAPI.api().getManager().getChunk(pos) == null) {
                targets.add(pos);
            }
        }
        if (targets.isEmpty()) {
            ChunkClaimEconomyNetwork.sendToast(player, MSG_NO_VALID_CHUNKS);
            return;
        }

        long total = (long) unitPrice * targets.size();
        if (total > Integer.MAX_VALUE) {
            ChunkClaimEconomyNetwork.sendToast(player, MSG_TOO_EXPENSIVE);
            return;
        }
        int maxCost = (int) total;
        BankAccount account = Numismatics.BANK.getOrCreateAccount(player.getUUID(), BankAccount.Type.PLAYER);
        NumismaticsAccountHelper.repairNegativeBalance(account);
        if (!account.deduct(maxCost, false)) {
            ChunkClaimEconomyNetwork.sendToast(player, MSG_NOT_ENOUGH_FUNDS, formatSpurs(maxCost));
            return;
        }

        UUID playerId = player.getUUID();
        for (ChunkDimPos pos : targets) {
            savedData.reserveClaim(pos, playerId, unitPrice, session.teamId);
        }
        int successCount = 0;
        int pendingCount = 0;
        RuntimeException failure = null;
        CommandSourceStack source = player.createCommandSourceStack();
        for (ChunkDimPos pos : targets) {
            try {
                BYPASS_CLAIMS.put(playerId, new ClaimAttempt(pos, session.teamId));
                teamData.claim(source, pos, false);
            } catch (RuntimeException ex) {
                failure = appendFailure(failure, ex);
            } finally {
                BYPASS_CLAIMS.remove(playerId);
            }

            // An event listener may throw after the claim was already registered.
            // Only final ownership determines payment, independently for each chunk.
            try {
                UUID owner = ownerOf(pos);
                savedData.settleClaim(pos, owner);
                if (session.teamId.equals(owner)) {
                    successCount++;
                }
            } catch (RuntimeException ex) {
                pendingCount++;
                failure = appendFailure(failure, ex);
            }
        }

        long spent = (long) unitPrice * successCount;
        if (failure != null) {
            GuGuAddons.LOGGER.error("Chunk claim session {} for player {} encountered an error; final ownership "
                    + "settlement was attempted", sessionId, playerId, failure);
        }
        ChunkClaimEconomyNetwork.sendToast(
                player,
                MSG_CLAIM_RESULT,
                Integer.toString(successCount),
                Integer.toString(targets.size()),
                formatSpurs(spent));
        if (pendingCount > 0) {
            ChunkClaimEconomyNetwork.sendToast(player, MSG_PENDING);
        } else if (failure != null) {
            sendProcessingFailure(player);
        }
    }

    static void sendProcessingFailure(ServerPlayer player) {
        ChunkClaimEconomyNetwork.sendToast(player, MSG_PROCESSING_FAILED);
    }

    private static UUID ownerOf(ChunkDimPos pos) {
        ClaimedChunk chunk = FTBChunksAPI.api().getManager().getChunk(pos);
        return chunk == null ? null : chunk.getTeamData().getTeam().getId();
    }

    private static RuntimeException appendFailure(RuntimeException current, RuntimeException next) {
        if (current == null) {
            return next;
        }
        if (current != next) {
            current.addSuppressed(next);
        }
        return current;
    }

    public static void cancelSession(ServerPlayer player, int sessionId, boolean notify) {
        PendingClaimSession removed = PENDING_SESSIONS.get(player.getUUID());
        if (removed == null || removed.id != sessionId) {
            return;
        }

        PENDING_SESSIONS.remove(player.getUUID());
        if (notify) {
            ChunkClaimEconomyNetwork.sendToast(player, MSG_CONFIRM_CANCELLED);
        }
    }

    private static int getClaimPrice() {
        return Config.getConfiguredFtbChunksClaimPrice();
    }

    private static double getUnclaimRefundRatio() {
        return Config.getConfiguredFtbChunksUnclaimRefundRatio();
    }

    private static int getConfirmTimeoutTicks() {
        return Config.getConfiguredFtbChunksClaimConfirmTimeoutTicks();
    }

    private static String formatSpurs(long amount) {
        return String.format(Locale.ROOT, "%,d sp", Math.max(0L, amount));
    }

    private static class PendingClaimSession {
        private final int id;
        private final UUID playerId;
        private final UUID teamId;
        private final LinkedHashSet<ChunkDimPos> claims = new LinkedHashSet<>();
        private final long captureStartTick;

        private long promptAtTick;
        private boolean prompted;
        private long promptedTick;
        private int unitPrice;

        private PendingClaimSession(int id, UUID playerId, UUID teamId, long tick) {
            this.id = id;
            this.playerId = playerId;
            this.teamId = teamId;
            this.captureStartTick = tick;
            this.promptAtTick = tick + 1;
            this.prompted = false;
            this.promptedTick = 0;
        }
    }

    private record ClaimAttempt(ChunkDimPos pos, UUID teamId) {
    }
}
