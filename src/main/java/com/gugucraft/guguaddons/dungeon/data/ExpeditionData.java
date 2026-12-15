package com.gugucraft.guguaddons.dungeon.data;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.block.custom.expedition.DecorMarkerBlock;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/** Loads expedition themes and tiers from data packs (the pack can override or add them). */
@EventBusSubscriber(modid = GuGuAddons.MODID)
public final class ExpeditionData {
    public static final ResourceLocation DEFAULT_THEME = ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID,
            "research_branch");
    private static final Gson GSON = new GsonBuilder().create();

    private static volatile Map<ResourceLocation, ExpeditionTheme> themes = Map.of();
    private static volatile Map<Integer, ExpeditionTier> tiers = Map.of();

    private ExpeditionData() {
    }

    @SubscribeEvent
    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new ThemeLoader());
        event.addListener(new TierLoader());
    }

    public static ExpeditionTheme theme(ResourceLocation id) {
        ExpeditionTheme theme = themes.get(id);
        if (theme == null) {
            theme = themes.get(DEFAULT_THEME);
        }
        return theme != null ? theme : parseTheme(DEFAULT_THEME, new JsonObject());
    }

    /** The tier definition; tiers above the highest defined one use the highest. */
    public static ExpeditionTier tier(int tier) {
        ExpeditionTier definition = tiers.get(tier);
        if (definition != null) {
            return definition;
        }
        int best = -1;
        for (int defined : tiers.keySet()) {
            if (defined <= tier && defined > best) {
                best = defined;
            }
        }
        if (best >= 0) {
            return tiers.get(best);
        }
        return new ExpeditionTier(tier, DEFAULT_THEME, Map.of());
    }

    public static int maxTier() {
        int max = 1;
        for (int defined : tiers.keySet()) {
            max = Math.max(max, defined);
        }
        return max;
    }

    /* ---------------------------------------------------------------- loaders */

    private static final class ThemeLoader extends SimpleJsonResourceReloadListener {
        ThemeLoader() {
            super(GSON, "expedition_theme");
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> entries, ResourceManager manager,
                ProfilerFiller profiler) {
            Map<ResourceLocation, ExpeditionTheme> loaded = new HashMap<>();
            entries.forEach((id, json) -> {
                try {
                    loaded.put(id, parseTheme(id, GsonHelper.convertToJsonObject(json, "theme")));
                } catch (RuntimeException e) {
                    GuGuAddons.LOGGER.error("Failed to load expedition theme {}", id, e);
                }
            });
            themes = Map.copyOf(loaded);
            GuGuAddons.LOGGER.info("Loaded {} expedition themes", loaded.size());
        }
    }

    private static final class TierLoader extends SimpleJsonResourceReloadListener {
        TierLoader() {
            super(GSON, "expedition_tier");
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> entries, ResourceManager manager,
                ProfilerFiller profiler) {
            Map<Integer, ExpeditionTier> loaded = new HashMap<>();
            entries.forEach((id, json) -> {
                try {
                    JsonObject object = GsonHelper.convertToJsonObject(json, "tier");
                    int tier = GsonHelper.getAsInt(object, "tier");
                    ResourceLocation theme = ResourceLocation.parse(GsonHelper.getAsString(object, "theme",
                            DEFAULT_THEME.toString()));
                    Map<String, Double> params = new HashMap<>();
                    JsonObject paramObject = GsonHelper.getAsJsonObject(object, "params", new JsonObject());
                    for (Map.Entry<String, JsonElement> entry : paramObject.entrySet()) {
                        params.put(entry.getKey(), entry.getValue().getAsDouble());
                    }
                    loaded.put(tier, new ExpeditionTier(tier, theme, Map.copyOf(params)));
                } catch (RuntimeException e) {
                    GuGuAddons.LOGGER.error("Failed to load expedition tier {}", id, e);
                }
            });
            tiers = Map.copyOf(loaded);
            GuGuAddons.LOGGER.info("Loaded {} expedition tiers", loaded.size());
        }
    }

    /* ---------------------------------------------------------------- parsing */

    static ExpeditionTheme parseTheme(ResourceLocation id, JsonObject json) {
        String ns = GuGuAddons.MODID;
        return new ExpeditionTheme(
                id,
                GsonHelper.getAsInt(json, "room_size", 47),
                GsonHelper.getAsInt(json, "tunnel_length", 47),
                GsonHelper.getAsInt(json, "door_width", 5),
                GsonHelper.getAsInt(json, "door_height", 5),
                GsonHelper.getAsInt(json, "door_y", 22),
                block(json, "seal", Blocks.POLISHED_DEEPSLATE),
                block(json, "ore_filler", Blocks.TUFF),
                rooms(json, "start"),
                rooms(json, "tunnels"),
                rooms(json, "rooms"),
                rooms(json, "extraction_rooms"),
                rooms(json, "objective_rooms"),
                weighted(json, "ores"),
                mobs(json, "mobs"),
                mobs(json, "bosses"),
                location(json, "container_loot", ns + ":expedition/container"),
                location(json, "spawner_reward", ns + ":expedition/spawner_reward"),
                location(json, "boss_loot", ns + ":expedition/boss"),
                location(json, "elite_loot", ns + ":expedition/elite"),
                location(json, "vault_loot", ns + ":expedition/vault"),
                location(json, "vault_key", "minecraft:trial_key"),
                location(json, "extraction_keycard", "minecraft:tripwire_hook"),
                GsonHelper.getAsInt(json, "spawner_total_mobs", 6),
                GsonHelper.getAsInt(json, "spawner_simultaneous_mobs", 3),
                gear(GsonHelper.getAsJsonObject(json, "gear", new JsonObject())),
                palette(id, json),
                decor(json));
    }

    /**
     * {@code "palette": [{"target": block, "output": {block: weight}, "rings": {ring: {block: weight}}}]}. Unknown
     * blocks are skipped (a theme may list blocks of mods that are not installed).
     */
    private static Map<Block, ExpeditionTheme.PaletteRule> palette(ResourceLocation themeId, JsonObject json) {
        Map<Block, ExpeditionTheme.PaletteRule> result = new LinkedHashMap<>();
        for (JsonElement element : GsonHelper.getAsJsonArray(json, "palette", new JsonArray())) {
            JsonObject rule = element.getAsJsonObject();
            ResourceLocation targetId = ResourceLocation.parse(GsonHelper.getAsString(rule, "target"));
            Optional<Block> target = BuiltInRegistries.BLOCK.getOptional(targetId);
            if (target.isEmpty()) {
                GuGuAddons.LOGGER.warn("Expedition theme {}: unknown palette target {}", themeId, targetId);
                continue;
            }
            List<ExpeditionTheme.WeightedBlock> output = weightedBlocks(themeId,
                    GsonHelper.getAsJsonObject(rule, "output", new JsonObject()));
            Map<Integer, List<ExpeditionTheme.WeightedBlock>> byRing = new HashMap<>();
            JsonObject rings = GsonHelper.getAsJsonObject(rule, "rings", new JsonObject());
            for (Map.Entry<String, JsonElement> ring : rings.entrySet()) {
                List<ExpeditionTheme.WeightedBlock> blocks = weightedBlocks(themeId, ring.getValue().getAsJsonObject());
                if (!blocks.isEmpty()) {
                    byRing.put(ringIndex(ring.getKey()), blocks);
                }
            }
            if (output.isEmpty() && byRing.isEmpty()) {
                continue;
            }
            result.put(target.get(), new ExpeditionTheme.PaletteRule(target.get(), output, Map.copyOf(byRing)));
        }
        return Map.copyOf(result);
    }

    private static List<ExpeditionTheme.WeightedBlock> weightedBlocks(ResourceLocation themeId, JsonObject json) {
        List<ExpeditionTheme.WeightedBlock> result = new ArrayList<>();
        for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
            ResourceLocation blockId = ResourceLocation.parse(entry.getKey());
            Optional<Block> block = BuiltInRegistries.BLOCK.getOptional(blockId);
            if (block.isEmpty()) {
                GuGuAddons.LOGGER.warn("Expedition theme {}: unknown palette block {}", themeId, blockId);
                continue;
            }
            result.add(new ExpeditionTheme.WeightedBlock(block.get(), Math.max(0, entry.getValue().getAsInt())));
        }
        return List.copyOf(result);
    }

    /** {@code "decor": {"small": [{"template": id, "weight": n, "rings": [...], "random_rotation": bool}], ...}}. */
    private static Map<DecorMarkerBlock.Size, List<ExpeditionTheme.DecorEntry>> decor(JsonObject json) {
        Map<DecorMarkerBlock.Size, List<ExpeditionTheme.DecorEntry>> result = new EnumMap<>(DecorMarkerBlock.Size.class);
        JsonObject pools = GsonHelper.getAsJsonObject(json, "decor", new JsonObject());
        for (DecorMarkerBlock.Size size : DecorMarkerBlock.Size.values()) {
            List<ExpeditionTheme.DecorEntry> entries = new ArrayList<>();
            for (JsonElement element : GsonHelper.getAsJsonArray(pools, size.getSerializedName(), new JsonArray())) {
                JsonObject entry = element.isJsonObject() ? element.getAsJsonObject() : wrap("template", element);
                Set<Integer> rings = new HashSet<>();
                for (JsonElement ring : GsonHelper.getAsJsonArray(entry, "rings", new JsonArray())) {
                    rings.add(ringIndex(ring.getAsString()));
                }
                entries.add(new ExpeditionTheme.DecorEntry(
                        entry.has("template") ? ResourceLocation.parse(GsonHelper.getAsString(entry, "template")) : null,
                        GsonHelper.getAsInt(entry, "weight", 1),
                        Set.copyOf(rings),
                        GsonHelper.getAsBoolean(entry, "random_rotation", false)));
            }
            result.put(size, List.copyOf(entries));
        }
        return Map.copyOf(result);
    }

    private static ResourceLocation location(JsonObject json, String key, String fallback) {
        return ResourceLocation.parse(GsonHelper.getAsString(json, key, fallback));
    }

    private static BlockState block(JsonObject json, String key, Block fallback) {
        if (!json.has(key)) {
            return fallback.defaultBlockState();
        }
        ResourceLocation id = ResourceLocation.parse(GsonHelper.getAsString(json, key));
        return BuiltInRegistries.BLOCK.getOptional(id).map(Block::defaultBlockState)
                .orElse(fallback.defaultBlockState());
    }

    private static List<ExpeditionTheme.RoomEntry> rooms(JsonObject json, String key) {
        List<ExpeditionTheme.RoomEntry> result = new ArrayList<>();
        for (JsonElement element : GsonHelper.getAsJsonArray(json, key, new JsonArray())) {
            JsonObject entry = element.isJsonObject() ? element.getAsJsonObject() : wrap("template", element);
            Set<Integer> rings = new HashSet<>();
            for (JsonElement ring : GsonHelper.getAsJsonArray(entry, "rings", new JsonArray())) {
                rings.add(ringIndex(ring.getAsString()));
            }
            result.add(new ExpeditionTheme.RoomEntry(
                    ResourceLocation.parse(GsonHelper.getAsString(entry, "template")),
                    GsonHelper.getAsInt(entry, "weight", 1),
                    Set.copyOf(rings),
                    GsonHelper.getAsString(entry, "condition", "none"),
                    GsonHelper.getAsString(entry, "kind", ""),
                    GsonHelper.getAsString(entry, "valuables", "")));
        }
        return List.copyOf(result);
    }

    private static List<ExpeditionTheme.Weighted> weighted(JsonObject json, String key) {
        List<ExpeditionTheme.Weighted> result = new ArrayList<>();
        for (JsonElement element : GsonHelper.getAsJsonArray(json, key, new JsonArray())) {
            JsonObject entry = element.isJsonObject() ? element.getAsJsonObject() : wrap("id", element);
            result.add(new ExpeditionTheme.Weighted(ResourceLocation.parse(GsonHelper.getAsString(entry, "id")),
                    GsonHelper.getAsInt(entry, "weight", 1), GsonHelper.getAsInt(entry, "min_tier", 1)));
        }
        return List.copyOf(result);
    }

    private static List<ExpeditionTheme.MobEntry> mobs(JsonObject json, String key) {
        List<ExpeditionTheme.MobEntry> result = new ArrayList<>();
        for (JsonElement element : GsonHelper.getAsJsonArray(json, key, new JsonArray())) {
            JsonObject entry = element.isJsonObject() ? element.getAsJsonObject() : wrap("entity", element);
            result.add(new ExpeditionTheme.MobEntry(
                    ResourceLocation.parse(GsonHelper.getAsString(entry, "entity")),
                    GsonHelper.getAsInt(entry, "weight", 1),
                    ringIndex(GsonHelper.getAsString(entry, "min_ring", "inner")),
                    GsonHelper.getAsInt(entry, "min_tier", 1),
                    GsonHelper.getAsBoolean(entry, "armed", false)));
        }
        return List.copyOf(result);
    }

    private static ExpeditionTheme.Gear gear(JsonObject json) {
        return new ExpeditionTheme.Gear(
                ids(json, "weapons", "tconstruct:sword", "tconstruct:cleaver", "tconstruct:dagger", "tconstruct:hand_axe"),
                ids(json, "bows", "tconstruct:longbow"),
                ids(json, "crossbows", "tconstruct:crossbow"),
                ids(json, "helmets", "tconstruct:plate_helmet"),
                ids(json, "chestplates", "tconstruct:plate_chestplate"),
                ids(json, "leggings", "tconstruct:plate_leggings"),
                ids(json, "boots", "tconstruct:plate_boots"),
                GsonHelper.getAsDouble(json, "armor_chance", 0.35D));
    }

    private static List<ResourceLocation> ids(JsonObject json, String key, String... fallback) {
        List<ResourceLocation> result = new ArrayList<>();
        if (json.has(key)) {
            for (JsonElement element : GsonHelper.getAsJsonArray(json, key)) {
                result.add(ResourceLocation.parse(element.getAsString()));
            }
        } else {
            for (String id : fallback) {
                result.add(ResourceLocation.parse(id));
            }
        }
        return List.copyOf(result);
    }

    private static JsonObject wrap(String key, JsonElement value) {
        JsonObject object = new JsonObject();
        object.add(key, value);
        return object;
    }

    /** start = 0, inner = 1, middle = 2, outer = 3. */
    public static int ringIndex(String name) {
        return switch (name) {
            case "start" -> 0;
            case "middle" -> 2;
            case "outer" -> 3;
            default -> 1;
        };
    }
}
