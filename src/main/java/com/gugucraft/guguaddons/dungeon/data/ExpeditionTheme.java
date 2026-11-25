package com.gugucraft.guguaddons.dungeon.data;

import java.util.List;
import java.util.Set;

import javax.annotation.Nullable;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A map theme ({@code data/<ns>/expedition_theme/*.json}): room templates and geometry, ores, mobs and loot.
 *
 * <p>Geometry: every room template has a {@code roomSize x roomSize} footprint; rooms sit on a grid and are joined
 * by tunnels of {@code tunnelLength}, built along +Z in the template and rotated as needed. Each room has a
 * doorway centred on every side ({@code doorWidth x doorHeight}, bottom at local y {@code doorY}); doorways
 * without a tunnel are sealed with {@code seal}.
 */
public record ExpeditionTheme(
        ResourceLocation id,
        int roomSize,
        int tunnelLength,
        int doorWidth,
        int doorHeight,
        int doorY,
        BlockState seal,
        BlockState oreFiller,
        List<RoomEntry> start,
        List<RoomEntry> tunnels,
        List<RoomEntry> rooms,
        List<RoomEntry> extractionRooms,
        List<RoomEntry> objectiveRooms,
        List<Weighted> ores,
        List<MobEntry> mobs,
        List<MobEntry> bosses,
        ResourceLocation containerLootPrefix,
        ResourceLocation spawnerReward,
        ResourceLocation bossLoot,
        ResourceLocation eliteLoot,
        ResourceLocation vaultLoot,
        ResourceLocation vaultKey,
        ResourceLocation extractionKeycard,
        int spawnerTotalMobs,
        int spawnerSimultaneousMobs,
        Gear gear) {

    /**
     * Tinkers' gear for armed mobs: one random item per slot, materials of the run's Tinkers tier range. Ranged
     * mobs keep their vanilla weapon and only get armor.
     */
    public record Gear(List<ResourceLocation> weapons, List<ResourceLocation> helmets,
            List<ResourceLocation> chestplates, List<ResourceLocation> leggings, List<ResourceLocation> boots,
            double armorChance) {
    }

    /**
     * A room template choice.
     *
     * @param rings     rings (1 inner, 2 middle, 3 outer) the room may appear in; empty = any
     * @param condition for extraction rooms: none, switch, keycard or timed
     */
    public record RoomEntry(ResourceLocation template, int weight, Set<Integer> rings, String condition) {
        public boolean allows(int ring) {
            return rings.isEmpty() || rings.contains(ring);
        }
    }

    /** A weighted choice available from voucher tier {@code minTier}. */
    public record Weighted(ResourceLocation id, int weight, int minTier) {
    }

    /**
     * A mob the theme spawns.
     *
     * @param minRing   smallest ring the mob appears in
     * @param minTier   smallest voucher tier the mob appears in
     * @param armed     humanoid mobs that get Tinkers' gear (and can become elites)
     */
    public record MobEntry(ResourceLocation entity, int weight, int minRing, int minTier, boolean armed) {
    }

    @Nullable
    public static <T> T pick(List<T> entries, java.util.function.ToIntFunction<T> weight, RandomSource random) {
        int total = 0;
        for (T entry : entries) {
            total += Math.max(0, weight.applyAsInt(entry));
        }
        if (total <= 0) {
            return null;
        }
        int roll = random.nextInt(total);
        for (T entry : entries) {
            roll -= Math.max(0, weight.applyAsInt(entry));
            if (roll < 0) {
                return entry;
            }
        }
        return null;
    }
}
