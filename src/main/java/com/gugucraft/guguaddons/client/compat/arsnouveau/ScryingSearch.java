package com.gugucraft.guguaddons.client.compat.arsnouveau;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

import com.hollingsworth.arsnouveau.api.ArsNouveauAPI;
import com.hollingsworth.arsnouveau.api.scrying.IScryer;
import com.hollingsworth.arsnouveau.client.ClientInfo;
import com.hollingsworth.arsnouveau.setup.registry.ModPotions;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Incremental, client-thread-only scrying. Keep the nearest hits in the same Manhattan metric as Ars Nouveau. */
public final class ScryingSearch {
    private static final int RADIUS = 32;
    private static final int HEIGHT = 120;
    private static final int LIMIT = 128;
    private static final int INTERVAL = 30;
    private static final int SECTIONS_PER_TICK = 10;
    private static final long BUDGET_NANOS = 1_500_000L;
    private static ScryingSearch active;

    private final WeakReference<Level> level;
    private final CompoundTag target;
    private final IScryer scryer;
    private final BlockPos origin;
    private final List<Section> sections = new ArrayList<>();
    private final PriorityQueue<BlockPos> hits;
    private int next;
    private int age;

    private record Section(int x, int y, int z, int distance) {}

    private ScryingSearch(Player player, CompoundTag target, IScryer scryer) {
        this.level = new WeakReference<>(player.level());
        this.target = target.copy();
        this.scryer = scryer;
        origin = player.blockPosition();
        hits = new PriorityQueue<>(LIMIT, Comparator.comparingInt(origin::distManhattan).reversed());
        int minY = Math.max(origin.getY() - HEIGHT, player.level().getMinBuildHeight());
        int maxY = Math.min(origin.getY() + HEIGHT, player.level().getMaxBuildHeight() - 1);
        for (int x = (origin.getX() - RADIUS) >> 4; x <= (origin.getX() + RADIUS) >> 4; x++) {
            for (int z = (origin.getZ() - RADIUS) >> 4; z <= (origin.getZ() + RADIUS) >> 4; z++) {
                for (int y = minY >> 4; y <= maxY >> 4; y++) {
                    int distance = gap(origin.getX(), x) + gap(origin.getY(), y) + gap(origin.getZ(), z);
                    sections.add(new Section(x, y, z, distance));
                }
            }
        }
        sections.sort(Comparator.comparingInt(Section::distance));
    }

    private static int gap(int position, int section) {
        int offset = position - (section << 4);
        return Math.max(0, Math.max(-offset, offset - 15));
    }

    public static void tick(Player player) {
        CompoundTag data = ClientInfo.persistentData;
        if (!player.hasEffect(ModPotions.SCRYING_EFFECT) || data == null || !data.contains("an_scryer")) {
            if (active != null) reset();
            return;
        }
        CompoundTag target = data.getCompound("an_scryer");
        if (active != null && (active.level.get() != player.level() || !active.target.equals(target)
                || !active.origin.closerThan(player.blockPosition(), RADIUS))) {
            reset();
        }
        if (active == null || active.finished() && active.age >= INTERVAL) {
            ResourceLocation id = ResourceLocation.tryParse(target.getString("id"));
            IScryer type = id == null ? null : ArsNouveauAPI.getInstance().getScryer(id);
            IScryer scryer = type == null ? null : type.fromTag(target.copy());
            if (scryer == null) {
                reset();
                return;
            }
            active = new ScryingSearch(player, target, scryer);
        }
        active.advance(player);
    }

    private static void reset() {
        active = null;
        ClientInfo.scryingPositions = new ArrayList<>();
    }

    private boolean finished() {
        return next >= sections.size() || hits.size() == LIMIT
                && sections.get(next).distance() >= origin.distManhattan(hits.element());
    }

    private void advance(Player player) {
        age++;
        if (finished()) return;
        long start = System.nanoTime();
        int scanned = 0;
        while (!finished()) {
            Section section = sections.get(next++);
            var chunk = player.level().getChunkSource().getChunk(section.x(), section.z(), ChunkStatus.FULL, false);
            if (chunk == null) continue;
            var blocks = chunk.getSection(chunk.getSectionIndexFromSectionY(section.y()));
            if (blocks.hasOnlyAir()) continue;

            int x = section.x() << 4, y = section.y() << 4, z = section.z() << 4;
            for (BlockPos pos : BlockPos.betweenClosed(
                    Math.max(x, origin.getX() - RADIUS), Math.max(y, origin.getY() - HEIGHT),
                    Math.max(z, origin.getZ() - RADIUS), Math.min(x + 15, origin.getX() + RADIUS),
                    Math.min(y + 15, origin.getY() + HEIGHT), Math.min(z + 15, origin.getZ() + RADIUS))) {
                if (hits.size() == LIMIT && origin.distManhattan(pos) >= origin.distManhattan(hits.element())) continue;
                var state = blocks.getBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
                if (!state.isAir() && scryer.shouldRevealBlock(state, pos, player)) {
                    if (hits.size() == LIMIT) hits.remove();
                    hits.add(pos.immutable());
                }
            }
            if (++scanned >= SECTIONS_PER_TICK || System.nanoTime() - start >= BUDGET_NANOS) break;
        }
        // Leave the previous complete result visible while the next scan is underway.
        if (finished()) ClientInfo.scryingPositions = new ArrayList<>(hits);
    }
}
