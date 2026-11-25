package com.gugucraft.guguaddons.dungeon.permit;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

import javax.annotation.Nullable;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.dungeon.RunParams;
import com.gugucraft.guguaddons.dungeon.data.ExpeditionData;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/** Loads permit modifiers and applies them to run parameters (D12). */
@EventBusSubscriber(modid = GuGuAddons.MODID)
public final class ExpeditionModifiers {
    private static final Gson GSON = new GsonBuilder().create();
    private static volatile Map<ResourceLocation, ExpeditionModifier> modifiers = Map.of();
    /** Summaries received from the server (client side). */
    private static volatile Map<ResourceLocation, ExpeditionModifier.Summary> clientSummaries = Map.of();
    private static volatile List<Integer> clientCapacities = List.of();

    private ExpeditionModifiers() {
    }

    @SubscribeEvent
    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new Loader());
    }

    @Nullable
    public static ExpeditionModifier get(ResourceLocation id) {
        return modifiers.get(id);
    }

    /** Summary of a modifier on either side (server data, or what the server sent to this client). */
    @Nullable
    public static ExpeditionModifier.Summary summary(ResourceLocation id) {
        ExpeditionModifier modifier = modifiers.get(id);
        return modifier != null ? modifier.summary() : clientSummaries.get(id);
    }

    /** Summaries for display, good ones first; on a client these come from the server. */
    public static List<ExpeditionModifier.Summary> summaries() {
        List<ExpeditionModifier.Summary> list = new ArrayList<>();
        if (!modifiers.isEmpty()) {
            for (ExpeditionModifier modifier : all()) {
                list.add(modifier.summary());
            }
            return list;
        }
        list.addAll(clientSummaries.values());
        list.sort(Comparator.comparing((ExpeditionModifier.Summary m) -> m.cost() > 0 ? 0 : 1)
                .thenComparing(m -> m.id().toString()));
        return list;
    }

    public static void acceptClientSummaries(List<ExpeditionModifier.Summary> summaries, List<Integer> capacities) {
        clientCapacities = List.copyOf(capacities);
        Map<ResourceLocation, ExpeditionModifier.Summary> map = new HashMap<>();
        for (ExpeditionModifier.Summary summary : summaries) {
            map.put(summary.id(), summary);
        }
        clientSummaries = Map.copyOf(map);
    }

    /** Capacity left given only summaries (usable on the client). */
    public static int freeCapacityFromSummaries(int baseCapacity, List<ResourceLocation> applied) {
        int free = baseCapacity;
        for (ResourceLocation id : applied) {
            ExpeditionModifier.Summary summary = summary(id);
            if (summary != null) {
                free -= summary.cost();
            }
        }
        return free;
    }

    /** All modifiers, good ones first, then by id. */
    public static List<ExpeditionModifier> all() {
        List<ExpeditionModifier> list = new ArrayList<>(modifiers.values());
        list.sort(Comparator.comparing((ExpeditionModifier m) -> m.isGood() ? 0 : 1).thenComparing(m -> m.id().toString()));
        return list;
    }

    /** Base capacity of a permit tier ({@code permit_capacity} in the tier data). */
    public static int baseCapacity(int tier) {
        if (modifiers.isEmpty() && !clientCapacities.isEmpty()) {
            return clientCapacities.get(Mth.clamp(tier, 1, clientCapacities.size()) - 1);
        }
        Double value = ExpeditionData.tier(tier).params().get(RunParams.PERMIT_CAPACITY);
        return value != null ? Mth.floor(value) : 2;
    }

    /** Capacity left on a permit with the given modifiers (negative = over capacity). */
    public static int freeCapacity(int tier, List<ResourceLocation> applied) {
        int free = baseCapacity(tier);
        for (ResourceLocation id : applied) {
            ExpeditionModifier modifier = modifiers.get(id);
            if (modifier != null) {
                free -= modifier.cost();
            }
        }
        return free;
    }

    /** Applies the modifiers in order. Unknown ids are ignored. */
    public static void apply(RunParams params, List<ResourceLocation> applied) {
        for (ResourceLocation id : applied) {
            ExpeditionModifier modifier = modifiers.get(id);
            if (modifier == null) {
                GuGuAddons.LOGGER.warn("Unknown expedition modifier {} on a permit", id);
                continue;
            }
            for (ExpeditionModifier.Change change : modifier.changes()) {
                for (String key : matchingKeys(params, change.key())) {
                    double value = params.get(key);
                    double result = switch (change.op()) {
                        case ADD -> value + change.value();
                        case MULTIPLY -> value * change.value();
                        case SET -> change.value();
                    };
                    params.set(key, Mth.clamp(result, change.min(), change.max()));
                }
            }
        }
    }

    private static List<String> matchingKeys(RunParams params, String pattern) {
        if (!pattern.contains("*")) {
            return List.of(pattern);
        }
        Pattern regex = Pattern.compile(Pattern.quote(pattern).replace("*", "\\E[^.]*\\Q"));
        List<String> keys = new ArrayList<>();
        for (String key : params.keys()) {
            if (regex.matcher(key).matches()) {
                keys.add(key);
            }
        }
        return keys;
    }

    private static final class Loader extends SimpleJsonResourceReloadListener {
        Loader() {
            super(GSON, "expedition_modifier");
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> entries, ResourceManager manager,
                ProfilerFiller profiler) {
            Map<ResourceLocation, ExpeditionModifier> loaded = new HashMap<>();
            entries.forEach((id, json) -> {
                try {
                    loaded.put(id, parse(id, GsonHelper.convertToJsonObject(json, "modifier")));
                } catch (RuntimeException e) {
                    GuGuAddons.LOGGER.error("Failed to load expedition modifier {}", id, e);
                }
            });
            modifiers = Map.copyOf(loaded);
            GuGuAddons.LOGGER.info("Loaded {} expedition modifiers", loaded.size());
        }
    }

    private static ExpeditionModifier parse(ResourceLocation id, JsonObject json) {
        List<ExpeditionModifier.Change> changes = new ArrayList<>();
        for (JsonElement element : GsonHelper.getAsJsonArray(json, "changes", new JsonArray())) {
            JsonObject change = element.getAsJsonObject();
            changes.add(new ExpeditionModifier.Change(
                    GsonHelper.getAsString(change, "key"),
                    ExpeditionModifier.Op.valueOf(GsonHelper.getAsString(change, "op", "add").toUpperCase(
                            java.util.Locale.ROOT)),
                    GsonHelper.getAsDouble(change, "value"),
                    GsonHelper.getAsDouble(change, "min", -1.0E9D),
                    GsonHelper.getAsDouble(change, "max", 1.0E9D)));
        }
        ResourceLocation material = Optional.ofNullable(GsonHelper.getAsString(json, "material", null))
                .map(ResourceLocation::parse).orElse(null);
        return new ExpeditionModifier(id, GsonHelper.getAsInt(json, "cost"), material,
                GsonHelper.getAsInt(json, "count", 1), GsonHelper.getAsInt(json, "min_tier", 1), List.copyOf(changes));
    }
}
