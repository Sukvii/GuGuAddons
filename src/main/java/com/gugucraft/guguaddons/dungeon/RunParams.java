package com.gugucraft.guguaddons.dungeon;

import java.util.HashMap;
import java.util.Map;

import javax.annotation.Nullable;

import com.gugucraft.guguaddons.dungeon.data.ExpeditionData;
import com.gugucraft.guguaddons.dungeon.data.ExpeditionTier;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * The parameters of one run, computed once when the run starts and read by every expedition system. They come
 * from the voucher tier's data ({@code data/<ns>/expedition_tier/*.json}) and are later adjusted by voucher
 * modifiers, which only change these numbers. Keys are plain strings so modifiers stay data-driven; missing keys
 * fall back to {@link #DEFAULTS}.
 */
public final class RunParams {
    public static final String DURATION_SECONDS = "duration_seconds";
    public static final String EXTRACTION_CHANNEL_SECONDS = "extraction_channel_seconds";
    public static final String EXTRACTION_RADIUS = "extraction_radius";
    public static final String EXTRACTION_POINTS = "extraction_points";
    /** How long a hit holds the player's channels (extraction, later reviving), in seconds (D7). */
    public static final String CHANNEL_HURT_PAUSE_SECONDS = "channel_hurt_pause_seconds";
    public static final String CONDITIONAL_EXTRACTION_CHANCE = "conditional_extraction_chance";
    public static final String TIMED_CYCLE_SECONDS = "timed_cycle_seconds";
    public static final String TIMED_OPEN_SECONDS = "timed_open_seconds";
    public static final String GRID_RADIUS = "grid_radius";
    public static final String ROOMS_MIN = "rooms_min";
    public static final String ROOMS_MAX = "rooms_max";
    public static final String LOOP_CHANCE = "loop_chance";
    public static final String OBJECTIVE_ROOMS = "objective_rooms";
    /** Weight of each objective room kind ({@link #OBJECTIVE_KINDS}) when a run's objective rooms are drawn (D8). */
    public static final String OBJECTIVE_WEIGHT = "objective_weight.";
    /** At least this many objective rooms of a kind, as far as {@link #OBJECTIVE_ROOMS} allows (D12). */
    public static final String OBJECTIVE_MIN = "objective_min.";
    public static final String ORE_TYPES = "ore_types";
    public static final String ORE_CHANCE = "ore_chance";
    public static final String CONTAINER_CHANCE = "container_chance";
    public static final String TRAP_CHANCE = "trap_chance.";
    public static final String CONTAINERS = "containers.";
    public static final String MOB_HEALTH = "mob_health";
    public static final String MOB_DAMAGE = "mob_damage";
    public static final String MOB_ARMOR = "mob_armor";
    public static final String MOB_RANGED_DAMAGE = "mob_ranged_damage";
    public static final String RING_SCALING = "ring_scaling.";
    public static final String ELITE_CHANCE = "elite_chance";
    public static final String ROAMING_START = "roaming_start";
    public static final String ROAMING_PER_MINUTE = "roaming_per_minute";
    public static final String ROAMING_MAX = "roaming_max";
    public static final String ROAMING_INTERVAL_SECONDS = "roaming_interval_seconds";
    public static final String ROAMING_DESPAWN_DISTANCE = "roaming_despawn_distance";
    public static final String EXTRACTION_WAVE_MOBS = "extraction_wave_mobs";
    public static final String EXTRACTION_WAVE_COOLDOWN = "extraction_wave_cooldown_seconds";
    public static final String REVEAL_TIME = "reveal_time";
    public static final String PAID_EXTRACTION_PRICE = "paid_extraction_price";
    /** Lowest expedition material grade (D19) of the run's mob gear and armory parts. */
    public static final String MATERIAL_GRADE_MIN = "material_grade_min";
    /** Highest expedition material grade; elites and bosses always use it. */
    public static final String MATERIAL_GRADE_MAX = "material_grade_max";
    /** Per ring: chance that a normal mob or an armory part gets the highest grade instead of a lower one. */
    public static final String MATERIAL_HIGH_GRADE = "material_high_grade.";
    /** Chance that an elite gets one part of an elite-exclusive material (riftsteel; D10). */
    public static final String ELITE_EXCLUSIVE_PART_CHANCE = "elite_exclusive_part_chance";
    public static final String BOSS_HEALTH = "boss_health";
    public static final String BOSS_DAMAGE = "boss_damage";
    public static final String PERMIT_CAPACITY = "permit_capacity";
    /** Loot weight a player can carry before {@link #LOAD_SLOW_START} counts (D14). */
    public static final String CARRY_CAPACITY = "carry_capacity";
    /** Extra capacity per level of the load-bearing armor modifier. */
    public static final String CARRY_CAPACITY_PER_LEVEL = "carry_capacity_per_level";
    /** Weight of one loot item that has no entry in the expedition_weight data map. */
    public static final String LOOT_WEIGHT_DEFAULT = "loot_weight_default";
    /** Share of the capacity from which the player slows down. */
    public static final String LOAD_SLOW_START = "load_slow_start";
    /** Speed lost at exactly full load (0.2 = 20 % slower), reached linearly from the start. */
    public static final String LOAD_SLOW_FULL = "load_slow_full";
    /** Speed lost when overloaded; overloaded players also cannot sprint. */
    public static final String LOAD_SLOW_OVERLOADED = "load_slow_overloaded";
    /** Safe pocket slots (loot kept on death) given for the run, before the pocket-lining armor modifier. */
    public static final String SAFE_POCKET_SLOTS = "safe_pocket_slots";
    /** Most safe pocket slots a player can have, whatever the permit and the armor add up to (D14). */
    public static final String SAFE_POCKET_MAX = "safe_pocket_max";
    /** Seconds a downed player lasts before bleeding out (D15); held while they are being revived or self-rescue. */
    public static final String DOWNED_BLEED_SECONDS = "downed_bleed_seconds";
    /** How long a teammate channels to revive a downed player, in seconds. */
    public static final String REVIVE_SECONDS = "revive_seconds";
    /** Furthest a reviving teammate may be from the downed player, in blocks. */
    public static final String REVIVE_RANGE = "revive_range";
    /** Share of the (lowered) maximum health a revived player stands up with. */
    public static final String REVIVE_HEALTH = "revive_health";
    /** Seconds a revived player takes no damage. */
    public static final String REVIVE_INVULNERABLE_SECONDS = "revive_invulnerable_seconds";
    /** Share of the maximum health lost for the rest of the run with every revive. */
    public static final String REVIVE_MAX_HEALTH_STEP = "revive_max_health_step";
    /** Lowest share of the maximum health revives can bring a player down to. */
    public static final String REVIVE_MAX_HEALTH_FLOOR = "revive_max_health_floor";

    public static final String[] RINGS = { "inner", "middle", "outer" };
    public static final String[] CONTAINER_KINDS = { "supply", "armory", "valuables", "safe" };
    /** Objective room kinds (D8): boss room, vault room, safe room; theme objective rooms name theirs. */
    public static final String[] OBJECTIVE_KINDS = { "boss", "vault", "safe" };

    private static final Map<String, Double> DEFAULTS = new HashMap<>();

    static {
        DEFAULTS.put(DURATION_SECONDS, 1200.0D);
        DEFAULTS.put(EXTRACTION_CHANNEL_SECONDS, 10.0D);
        DEFAULTS.put(EXTRACTION_RADIUS, 2.5D);
        DEFAULTS.put(EXTRACTION_POINTS, 3.0D);
        DEFAULTS.put(CHANNEL_HURT_PAUSE_SECONDS, 1.0D);
        DEFAULTS.put(CONDITIONAL_EXTRACTION_CHANCE, 0.5D);
        DEFAULTS.put(TIMED_CYCLE_SECONDS, 300.0D);
        DEFAULTS.put(TIMED_OPEN_SECONDS, 120.0D);
        DEFAULTS.put(GRID_RADIUS, 3.0D);
        DEFAULTS.put(ROOMS_MIN, 14.0D);
        DEFAULTS.put(ROOMS_MAX, 18.0D);
        DEFAULTS.put(LOOP_CHANCE, 0.15D);
        DEFAULTS.put(OBJECTIVE_ROOMS, 1.0D);
        DEFAULTS.put(OBJECTIVE_WEIGHT + "boss", 4.0D);
        DEFAULTS.put(OBJECTIVE_WEIGHT + "vault", 3.0D);
        DEFAULTS.put(OBJECTIVE_WEIGHT + "safe", 3.0D);
        DEFAULTS.put(OBJECTIVE_MIN + "boss", 0.0D);
        DEFAULTS.put(OBJECTIVE_MIN + "vault", 0.0D);
        DEFAULTS.put(OBJECTIVE_MIN + "safe", 0.0D);
        DEFAULTS.put(ORE_TYPES, 1.0D);
        DEFAULTS.put(ORE_CHANCE, 0.6D);
        DEFAULTS.put(CONTAINER_CHANCE, 1.0D);
        DEFAULTS.put(TRAP_CHANCE + "inner", 0.0D);
        DEFAULTS.put(TRAP_CHANCE + "middle", 0.05D);
        DEFAULTS.put(TRAP_CHANCE + "outer", 0.1D);
        DEFAULTS.put(MOB_HEALTH, 1.0D);
        DEFAULTS.put(MOB_DAMAGE, 1.0D);
        DEFAULTS.put(MOB_RANGED_DAMAGE, 1.0D);
        DEFAULTS.put(MOB_ARMOR, 0.0D);
        DEFAULTS.put(RING_SCALING + "inner", 1.0D);
        DEFAULTS.put(RING_SCALING + "middle", 1.25D);
        DEFAULTS.put(RING_SCALING + "outer", 1.5D);
        DEFAULTS.put(ELITE_CHANCE, 0.03D);
        DEFAULTS.put(ROAMING_START, 1.0D);
        DEFAULTS.put(ROAMING_PER_MINUTE, 0.25D);
        DEFAULTS.put(ROAMING_MAX, 8.0D);
        DEFAULTS.put(ROAMING_INTERVAL_SECONDS, 30.0D);
        DEFAULTS.put(ROAMING_DESPAWN_DISTANCE, 64.0D);
        DEFAULTS.put(EXTRACTION_WAVE_MOBS, 2.0D);
        DEFAULTS.put(EXTRACTION_WAVE_COOLDOWN, 60.0D);
        DEFAULTS.put(REVEAL_TIME, 1.0D);
        DEFAULTS.put(PAID_EXTRACTION_PRICE, 500.0D);
        DEFAULTS.put(MATERIAL_GRADE_MIN, 1.0D);
        DEFAULTS.put(MATERIAL_GRADE_MAX, 2.0D);
        DEFAULTS.put(MATERIAL_HIGH_GRADE + "inner", 0.3D);
        DEFAULTS.put(MATERIAL_HIGH_GRADE + "middle", 0.5D);
        DEFAULTS.put(MATERIAL_HIGH_GRADE + "outer", 0.7D);
        DEFAULTS.put(ELITE_EXCLUSIVE_PART_CHANCE, 0.0D);
        DEFAULTS.put(BOSS_HEALTH, 8.0D);
        DEFAULTS.put(BOSS_DAMAGE, 1.5D);
        DEFAULTS.put(PERMIT_CAPACITY, 2.0D);
        DEFAULTS.put(CARRY_CAPACITY, 60.0D);
        DEFAULTS.put(CARRY_CAPACITY_PER_LEVEL, 10.0D);
        DEFAULTS.put(LOOT_WEIGHT_DEFAULT, 0.25D);
        DEFAULTS.put(LOAD_SLOW_START, 0.5D);
        DEFAULTS.put(LOAD_SLOW_FULL, 0.2D);
        DEFAULTS.put(LOAD_SLOW_OVERLOADED, 0.35D);
        DEFAULTS.put(SAFE_POCKET_SLOTS, 1.0D);
        DEFAULTS.put(SAFE_POCKET_MAX, 3.0D);
        DEFAULTS.put(DOWNED_BLEED_SECONDS, 90.0D);
        DEFAULTS.put(REVIVE_SECONDS, 5.0D);
        DEFAULTS.put(REVIVE_RANGE, 3.0D);
        DEFAULTS.put(REVIVE_HEALTH, 0.3D);
        DEFAULTS.put(REVIVE_INVULNERABLE_SECONDS, 3.0D);
        DEFAULTS.put(REVIVE_MAX_HEALTH_STEP, 0.2D);
        DEFAULTS.put(REVIVE_MAX_HEALTH_FLOOR, 0.4D);
    }

    private int tier;
    private ResourceLocation theme;
    private final Map<String, Double> values = new HashMap<>();

    private RunParams() {
    }

    /** Parameters of a voucher tier, before modifiers. */
    public static RunParams forTier(int tier) {
        RunParams params = new RunParams();
        params.tier = Math.max(1, tier);
        ExpeditionTier definition = ExpeditionData.tier(params.tier);
        params.theme = definition.theme();
        params.values.putAll(definition.params());
        return params;
    }

    public int tier() {
        return tier;
    }

    public ResourceLocation theme() {
        return theme;
    }

    public double get(String key) {
        Double value = values.get(key);
        if (value != null) {
            return value;
        }
        Double fallback = DEFAULTS.get(key);
        return fallback != null ? fallback : 0.0D;
    }

    public int getInt(String key) {
        return Mth.floor(get(key) + 1.0E-6D);
    }

    /** Every known key: defaults plus whatever the tier data defines. */
    public java.util.Set<String> keys() {
        java.util.Set<String> keys = new java.util.HashSet<>(DEFAULTS.keySet());
        keys.addAll(values.keySet());
        return keys;
    }

    public void set(String key, double value) {
        values.put(key, value);
    }

    public int durationTicks() {
        return Math.max(20, Mth.floor(get(DURATION_SECONDS) * 20.0D));
    }

    public int extractionChannelTicks() {
        return Math.max(1, Mth.floor(get(EXTRACTION_CHANNEL_SECONDS) * 20.0D));
    }

    /** A duration parameter in ticks, at least one. */
    public int ticks(String key) {
        return Math.max(1, Mth.floor(get(key) * 20.0D));
    }

    public double extractionRadius() {
        return get(EXTRACTION_RADIUS);
    }

    /** Multiplier for mob strength in a ring (0 = start room, 1..3 = inner/middle/outer). */
    public double ringScaling(int ring) {
        return ring <= 0 ? 1.0D : get(RING_SCALING + RINGS[Math.min(ring, 3) - 1]);
    }

    /** Chance of the highest material grade in a ring; the start room counts as the inner ring. */
    public double materialHighGrade(int ring) {
        return get(MATERIAL_HIGH_GRADE + RINGS[Mth.clamp(ring, 1, 3) - 1]);
    }

    public double trapChance(int ring) {
        return ring <= 0 ? 0.0D : get(TRAP_CHANCE + RINGS[Math.min(ring, 3) - 1]);
    }

    /** Container kind weight in a ring (1..3). */
    public double containerWeight(int ring, String kind) {
        return ring <= 0 ? (kind.equals("supply") ? 1.0D : 0.0D)
                : get(CONTAINERS + RINGS[Math.min(ring, 3) - 1] + "." + kind);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Tier", tier);
        tag.putString("Theme", theme.toString());
        CompoundTag valueTag = new CompoundTag();
        values.forEach(valueTag::putDouble);
        tag.put("Values", valueTag);
        return tag;
    }

    public static RunParams load(CompoundTag tag) {
        RunParams params = new RunParams();
        params.tier = Math.max(1, tag.getInt("Tier"));
        ResourceLocation theme = ResourceLocation.tryParse(tag.getString("Theme"));
        params.theme = theme != null ? theme : ExpeditionData.tier(params.tier).theme();
        CompoundTag valueTag = tag.getCompound("Values");
        for (String key : valueTag.getAllKeys()) {
            params.values.put(key, valueTag.getDouble(key));
        }
        return params;
    }

    @Nullable
    public static Double defaultValue(String key) {
        return DEFAULTS.get(key);
    }
}
