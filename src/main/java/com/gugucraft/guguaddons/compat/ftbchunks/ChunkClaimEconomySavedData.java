package com.gugucraft.guguaddons.compat.ftbchunks;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

public class ChunkClaimEconomySavedData extends SavedData {
    private static final String DATA_NAME = "guguaddons_chunk_claim_economy";
    private static final String CLAIMS_TAG = "Claims";
    private static final String PENDING_REFUNDS_TAG = "PendingRefunds";

    private final Map<ChunkDimPos, ClaimPayment> payments = new HashMap<>();
    // Only unsettled payments have a target team. Older saves have no such field.
    private final Map<ChunkDimPos, UUID> pendingTeams = new HashMap<>();
    private final Map<UUID, Long> pendingRefunds = new HashMap<>();

    public static SavedData.Factory<ChunkClaimEconomySavedData> factory() {
        return new SavedData.Factory<>(ChunkClaimEconomySavedData::new, ChunkClaimEconomySavedData::load, null);
    }

    public static ChunkClaimEconomySavedData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(factory(), DATA_NAME);
    }

    private static ChunkClaimEconomySavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        ChunkClaimEconomySavedData data = new ChunkClaimEconomySavedData();
        ListTag list = tag.getList(CLAIMS_TAG, Tag.TAG_COMPOUND);

        for (Tag raw : list) {
            if (!(raw instanceof CompoundTag claimTag) || !claimTag.hasUUID("Payer")) {
                continue;
            }

            ResourceLocation dimId = ResourceLocation.tryParse(claimTag.getString("Dim"));
            if (dimId == null) {
                continue;
            }

            ChunkDimPos key = new ChunkDimPos(
                    ResourceKey.create(Registries.DIMENSION, dimId),
                    claimTag.getInt("X"),
                    claimTag.getInt("Z"));
            ClaimPayment payment = new ClaimPayment(claimTag.getUUID("Payer"), Math.max(0, claimTag.getInt("Paid")));
            data.payments.put(key, payment);
            if (claimTag.hasUUID("PendingTeam")) {
                data.pendingTeams.put(key, claimTag.getUUID("PendingTeam"));
            }
        }

        ListTag pendingRefundList = tag.getList(PENDING_REFUNDS_TAG, Tag.TAG_COMPOUND);
        for (Tag raw : pendingRefundList) {
            if (!(raw instanceof CompoundTag refundTag) || !refundTag.hasUUID("Payer")) {
                continue;
            }

            long amount = refundTag.getLong("Amount");
            if (amount > 0L) {
                data.pendingRefunds.merge(refundTag.getUUID("Payer"), amount,
                        ChunkClaimEconomySavedData::saturatedAdd);
            }
        }

        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Map.Entry<ChunkDimPos, ClaimPayment> entry : payments.entrySet()) {
            ChunkDimPos key = entry.getKey();
            ClaimPayment payment = entry.getValue();

            CompoundTag claimTag = new CompoundTag();
            claimTag.putString("Dim", key.dimension().location().toString());
            claimTag.putInt("X", key.x());
            claimTag.putInt("Z", key.z());
            claimTag.putUUID("Payer", payment.payerId);
            claimTag.putInt("Paid", payment.paidAmount);
            UUID pendingTeam = pendingTeams.get(key);
            if (pendingTeam != null) {
                claimTag.putUUID("PendingTeam", pendingTeam);
            }
            list.add(claimTag);
        }

        tag.put(CLAIMS_TAG, list);

        ListTag pendingRefundList = new ListTag();
        for (Map.Entry<UUID, Long> entry : pendingRefunds.entrySet()) {
            long amount = entry.getValue();
            if (amount <= 0L) {
                continue;
            }

            CompoundTag refundTag = new CompoundTag();
            refundTag.putUUID("Payer", entry.getKey());
            refundTag.putLong("Amount", amount);
            pendingRefundList.add(refundTag);
        }
        tag.put(PENDING_REFUNDS_TAG, pendingRefundList);
        return tag;
    }

    void reserveClaim(ChunkDimPos pos, UUID payerId, int paidAmount, UUID teamId) {
        payments.put(pos, new ClaimPayment(payerId, paidAmount));
        pendingTeams.put(pos, teamId);
        setDirty();
    }

    boolean isPending(ChunkDimPos pos) {
        return pendingTeams.containsKey(pos);
    }

    Set<ChunkDimPos> pendingClaims() {
        return Set.copyOf(pendingTeams.keySet());
    }

    // Settle each reservation exactly once. A failed lookup must leave both
    // the payment and its target team intact for the next reconciliation.
    void settleClaim(ChunkDimPos pos, UUID actualTeam) {
        UUID expectedTeam = pendingTeams.remove(pos);
        if (expectedTeam == null) {
            return;
        }
        if (!expectedTeam.equals(actualTeam)) {
            ClaimPayment payment = payments.remove(pos);
            addPendingRefund(payment.payerId(), payment.paidAmount());
        }
        setDirty();
    }

    public Optional<ClaimPayment> removeClaim(ChunkDimPos pos) {
        pendingTeams.remove(pos);
        ClaimPayment removed = payments.remove(pos);
        if (removed != null) {
            setDirty();
        }
        return Optional.ofNullable(removed);
    }

    public void addPendingRefund(UUID payerId, long amount) {
        if (amount <= 0L) {
            return;
        }
        pendingRefunds.merge(payerId, amount, ChunkClaimEconomySavedData::saturatedAdd);
        setDirty();
    }

    public Map<UUID, Long> getPendingRefundsSnapshot() {
        return Map.copyOf(pendingRefunds);
    }

    public void consumePendingRefund(UUID payerId, long amount) {
        if (amount <= 0L) {
            return;
        }

        Long pending = pendingRefunds.get(payerId);
        if (pending == null || pending <= 0L) {
            return;
        }
        if (amount >= pending) {
            pendingRefunds.remove(payerId);
        } else {
            pendingRefunds.put(payerId, pending - amount);
        }
        setDirty();
    }

    private static long saturatedAdd(long left, long right) {
        return left > Long.MAX_VALUE - right ? Long.MAX_VALUE : left + right;
    }

    public record ClaimPayment(UUID payerId, int paidAmount) {
    }
}
