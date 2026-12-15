package com.gugucraft.guguaddons.dungeon.data;

import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.annotation.Nullable;

import com.gugucraft.guguaddons.block.custom.expedition.DecorMarkerBlock;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A map theme ({@code data/<ns>/expedition_theme/*.json}): room templates and geometry, ores, mobs and loot.
 *
 * <p>Geometry: every room template has a {@code roomSize x roomSize} footprint; rooms sit on a grid and are joined
 * by tunnels of {@code tunnelLength}, built along +Z in the template and rotated as needed. Each room has a
 * doorway centred on every side ({@code doorWidth x doorHeight}, bottom at local y {@code doorY}); doorways
 * without a tunnel are sealed with {@code seal}. Tunnels have their floor at {@code doorY - 1}, level with the
 * doorways, and players arrive at the centre of the start room at doorway height. Like VH, the research branch puts
 * the doorways at mid-height so every room reaches both below and above its entrance.
 *
 * <p>Like VH's palettes, templates can be built with placeholder blocks that {@code palette} turns into the
 * theme's real blocks, and leave decor slots ({@code guguaddons:marker_decor}) that get a random piece of the
 * matching {@code decor} pool, so one template gives a different room every run.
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
        Gear gear,
        Map<Block, PaletteRule> palette,
        Map<DecorMarkerBlock.Size, List<DecorEntry>> decor) {

    /** A weighted block of a palette rule. */
    public record WeightedBlock(Block block, int weight) {
    }

    /**
     * Every {@code target} block in the templates becomes one of the weighted outputs, picked per block. A ring
     * (0 start, 1 inner, 2 middle, 3 outer) may have its own outputs. Properties the output shares with the target
     * (facing, half, shape...) are kept, so stairs and slabs can be placeholders too.
     */
    public record PaletteRule(Block target, List<WeightedBlock> output, Map<Integer, List<WeightedBlock>> byRing) {
        public List<WeightedBlock> outputFor(int ring) {
            return byRing.getOrDefault(ring, output);
        }
    }

    /**
     * A piece for decor slots of one size. No template means the slot stays empty.
     *
     * @param randomRotation turn the piece randomly instead of following the slot's facing (free-standing pieces)
     */
    public record DecorEntry(@Nullable ResourceLocation template, int weight, Set<Integer> rings,
            boolean randomRotation) {
        public boolean allows(int ring) {
            return rings.isEmpty() || rings.contains(ring);
        }
    }

    /**
     * Tinkers' gear for armed mobs: one random item per slot, materials of the run's Tinkers tier range. Ranged
     * mobs keep their vanilla weapon and only get armor.
     */
    /**
     * Gear for armed mobs. Melee mobs get one of {@code weapons}; mobs that spawn with a vanilla bow or crossbow get
     * one of {@code bows} / {@code crossbows} instead (Tinkers' launchers, fired through their own code).
     */
    public record Gear(List<ResourceLocation> weapons, List<ResourceLocation> bows, List<ResourceLocation> crossbows,
            List<ResourceLocation> helmets, List<ResourceLocation> chestplates, List<ResourceLocation> leggings,
            List<ResourceLocation> boots, double armorChance) {
    }

    /**
     * A room template choice.
     *
     * @param rings     rings (1 inner, 2 middle, 3 outer) the room may appear in; empty = any
     * @param condition for extraction rooms: none, switch, keycard or timed
     * @param kind      for objective rooms: boss, vault or safe (D8, {@code RunParams.OBJECTIVE_KINDS}); empty
     *                  otherwise. The run draws the kind, then a room of that kind by {@code weight}.
     * @param valuables valuables category of the room (D20): its valuables boxes use
     *                  {@code <container loot>/valuables/<category>} when that table exists; empty = the plain
     *                  {@code valuables} table
     */
    public record RoomEntry(ResourceLocation template, int weight, Set<Integer> rings, String condition,
            String kind, String valuables) {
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
