package com.gugucraft.guguaddons.compat.tconstruct;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.dungeon.DungeonTags;

import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.TagsUpdatedEvent;

/**
 * Builds Tinkers' tools and parts with random materials of Tinkers' material tags (the expedition material grades,
 * D19), assembled like Tinkers' own mob equipment ({@code MobEquipment.apply}), and lets mobs fire Tinkers'
 * crossbows. Tinkers' is not a compile dependency (the pack uses a self-maintained port), so the few calls go
 * through reflection; if anything is missing, tools come out without materials and launchers count as none.
 */
@EventBusSubscriber(modid = GuGuAddons.MODID)
public final class TinkersBridge {
    /** Kinds of Tinkers' launcher a mob can be given. */
    public enum Launcher {
        NONE,
        BOW,
        CROSSBOW
    }

    private static volatile boolean launchersResolved;
    private static volatile Class<?> bowClass;
    private static volatile Class<?> crossbowClass;
    private static Method persistentData;
    private static Method dataContains;
    private static Method dataCompound;
    private static Method fireCrossbow;
    private static ResourceLocation crossbowAmmoKey;

    private static boolean resolved;
    private static boolean available;
    private static Method toolStackFrom;
    private static Method getDefinition;
    private static Method hasMaterials;
    private static Method setMaterials;
    private static Method createStack;
    private static Method materialStats;
    private static Method buildMaterials;

    private static boolean materialsResolved;
    private static Method registryInstance;
    private static Method tagValues;
    private static Method statsOf;
    private static Method identifier;
    private static Method fixedMaterial;
    private static Method firstWithStat;
    private static Class<?> materialItem;
    private static Method canUseMaterial;

    /** Registry key of Tinkers' materials, whose tags live in {@code data/<ns>/tinkering/tags/materials/}. */
    private static final ResourceKey<Registry<Object>> MATERIALS = ResourceKey
            .createRegistryKey(ResourceLocation.fromNamespaceAndPath("tconstruct", "materials"));
    /** Materials of a tag usable for a stat type (tools) or an item (parts); cleared when data reloads. */
    private static final Map<CacheKey, List<ResourceLocation>> CHOICES = new ConcurrentHashMap<>();

    private record CacheKey(ResourceLocation tag, Object target) {
    }

    private TinkersBridge() {
    }

    @SubscribeEvent
    public static void onTagsUpdated(TagsUpdatedEvent event) {
        // Tinkers' reloads its materials and their tags with the other server data, before this event.
        CHOICES.clear();
    }

    /**
     * A Tinkers' tool of the given item, or null if the item does not exist. Each part takes a random material of
     * the first Tinkers' material tag in {@code materialTags} that has one for it (the later tags are fallbacks);
     * with {@code exclusiveTag}, one random part that can be made of it is.
     */
    @Nullable
    public static ItemStack buildTool(ResourceLocation itemId, List<ResourceLocation> materialTags,
            @Nullable ResourceLocation exclusiveTag, RandomSource random) {
        Item item = BuiltInRegistries.ITEM.get(itemId);
        if (item == Items.AIR) {
            return null;
        }
        ItemStack stack = new ItemStack(item);
        if (!resolve() || !resolveMaterials()) {
            return stack;
        }
        try {
            Object tool = toolStackFrom.invoke(null, stack);
            Object definition = getDefinition.invoke(tool);
            if (!(boolean) hasMaterials.invoke(definition)) {
                return (ItemStack) createStack.invoke(tool);
            }
            List<?> stats = (List<?>) materialStats.invoke(null, definition);
            List<Object> materials = new ArrayList<>(stats.size());
            for (Object stat : stats) {
                List<ResourceLocation> choices = List.of();
                for (ResourceLocation tag : materialTags) {
                    choices = statChoices(tag, stat);
                    if (!choices.isEmpty()) {
                        break;
                    }
                }
                materials.add(choices.isEmpty() ? firstWithStat.invoke(null)
                        : fixedMaterial.invoke(null, choices.get(random.nextInt(choices.size()))));
            }
            if (exclusiveTag != null) {
                List<Integer> parts = new ArrayList<>();
                for (int i = 0; i < stats.size(); i++) {
                    if (!statChoices(exclusiveTag, stats.get(i)).isEmpty()) {
                        parts.add(i);
                    }
                }
                if (!parts.isEmpty()) {
                    int part = parts.get(random.nextInt(parts.size()));
                    List<ResourceLocation> choices = statChoices(exclusiveTag, stats.get(part));
                    materials.set(part, fixedMaterial.invoke(null, choices.get(random.nextInt(choices.size()))));
                }
            }
            Object materialNbt = buildMaterials.invoke(null, stats, materials, random);
            setMaterials.invoke(tool, materialNbt);
            return (ItemStack) createStack.invoke(tool);
        } catch (ReflectiveOperationException | RuntimeException e) {
            GuGuAddons.LOGGER.warn("Failed to build Tinkers' tool {}", itemId, e);
            return stack;
        }
    }

    /** Whether some part of a Tinkers' tool or armor piece can be made of a material of the tag. */
    public static boolean hasPartFor(Item item, ResourceLocation materialTag) {
        if (!resolve() || !resolveMaterials()) {
            return false;
        }
        try {
            Object definition = getDefinition.invoke(toolStackFrom.invoke(null, new ItemStack(item)));
            if (!(boolean) hasMaterials.invoke(definition)) {
                return false;
            }
            for (Object stat : (List<?>) materialStats.invoke(null, definition)) {
                if (!statChoices(materialTag, stat).isEmpty()) {
                    return true;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            GuGuAddons.LOGGER.warn("Failed to read the parts of Tinkers' tool {}", item, e);
        }
        return false;
    }

    /** Whether the stack is a Tinkers' part (or repair kit) that is made of one material. */
    public static boolean isMaterialItem(ItemStack stack) {
        return !stack.isEmpty() && resolveMaterials() && materialItem.isInstance(stack.getItem());
    }

    /** Materials of a Tinkers' material tag that a part can be made of; empty if none or not a part. */
    public static List<ResourceLocation> partMaterials(Item item, ResourceLocation materialTag) {
        if (!resolveMaterials() || !materialItem.isInstance(item)) {
            return List.of();
        }
        return CHOICES.computeIfAbsent(new CacheKey(materialTag, item), key -> {
            List<ResourceLocation> choices = new ArrayList<>();
            try {
                for (ResourceLocation material : tagMaterials(materialTag)) {
                    if ((boolean) canUseMaterial.invoke(item, material)) {
                        choices.add(material);
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                GuGuAddons.LOGGER.warn("Failed to list materials of {} for {}", materialTag, item, e);
            }
            return List.copyOf(choices);
        });
    }

    /** Sets the material of a Tinkers' part, the way Tinkers' stores it. */
    public static void setPartMaterial(ItemStack stack, ResourceLocation material) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putString("Material", material.toString()));
    }

    private static List<ResourceLocation> statChoices(ResourceLocation materialTag, Object statType) {
        return CHOICES.computeIfAbsent(new CacheKey(materialTag, statType), key -> {
            List<ResourceLocation> choices = new ArrayList<>();
            try {
                Object registry = registryInstance.invoke(null);
                for (ResourceLocation material : tagMaterials(materialTag)) {
                    if (((Optional<?>) statsOf.invoke(registry, material, statType)).isPresent()) {
                        choices.add(material);
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                GuGuAddons.LOGGER.warn("Failed to list materials of {} for {}", materialTag, statType, e);
            }
            return List.copyOf(choices);
        });
    }

    /** The material ids (Tinkers' {@code MaterialId}, a ResourceLocation) in a material tag. */
    private static List<ResourceLocation> tagMaterials(ResourceLocation materialTag)
            throws ReflectiveOperationException {
        Object registry = registryInstance.invoke(null);
        List<?> materials = (List<?>) tagValues.invoke(registry, TagKey.create(MATERIALS, materialTag));
        List<ResourceLocation> ids = new ArrayList<>(materials.size());
        for (Object material : materials) {
            ids.add((ResourceLocation) identifier.invoke(material));
        }
        return ids;
    }

    private static synchronized boolean resolveMaterials() {
        if (materialsResolved) {
            return materialItem != null;
        }
        materialsResolved = true;
        if (!resolve()) {
            return false;
        }
        try {
            String library = "slimeknights.tconstruct.library.";
            Class<?> registry = Class.forName(library + "materials.IMaterialRegistry");
            Class<?> material = Class.forName(library + "materials.definition.IMaterial");
            Class<?> materialId = Class.forName(library + "materials.definition.MaterialId");
            Class<?> variantId = Class.forName(library + "materials.definition.MaterialVariantId");
            Class<?> statsId = Class.forName(library + "materials.stats.MaterialStatsId");
            Class<?> randomMaterial = Class.forName(library + "materials.RandomMaterial");
            Class<?> part = Class.forName(library + "tools.part.IMaterialItem");
            registryInstance = Class.forName(library + "materials.MaterialRegistry").getMethod("getInstance");
            tagValues = registry.getMethod("getTagValues", TagKey.class);
            statsOf = registry.getMethod("getMaterialStats", materialId, statsId);
            identifier = material.getMethod("getIdentifier");
            fixedMaterial = randomMaterial.getMethod("fixed", variantId);
            firstWithStat = randomMaterial.getMethod("firstWithStat");
            canUseMaterial = part.getMethod("canUseMaterial", materialId);
            materialItem = part;
        } catch (ReflectiveOperationException | LinkageError e) {
            GuGuAddons.LOGGER.info("Tinkers' material tags not available for expedition gear ({})", e.toString());
            materialItem = null;
        }
        return materialItem != null;
    }

    /** Which Tinkers' launcher the stack is, if any. Cheap: mob models ask every frame. */
    public static Launcher launcher(ItemStack stack) {
        if (stack.isEmpty() || !(launchersResolved ? bowClass != null : resolveLaunchers())) {
            return Launcher.NONE;
        }
        if (bowClass.isInstance(stack.getItem())) {
            return Launcher.BOW;
        }
        return crossbowClass.isInstance(stack.getItem()) ? Launcher.CROSSBOW : Launcher.NONE;
    }

    /**
     * A stat of a Tinkers' tool as it stands on the stack (materials and modifiers, not conditional bonuses), read
     * from the stack's data; {@code fallback} if missing.
     */
    public static float stat(ItemStack stack, String stat, float fallback) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return fallback;
        }
        CompoundTag stats = data.copyTag().getCompound("tic_stats");
        return stats.contains(stat) ? stats.getFloat(stat) : fallback;
    }

    private static boolean modifiersResolved;
    private static Method getModifierLevel;
    private static Constructor<?> modifierId;

    /** Level of a modifier on a Tinkers' tool or armor piece; 0 if absent, not a Tinkers' item, or no Tinkers. */
    public static int modifierLevel(ItemStack stack, ResourceLocation modifier) {
        if (stack.isEmpty() || !stack.is(DungeonTags.TINKERS_MODIFIABLE) || !resolveModifiers()) {
            return 0;
        }
        try {
            Object tool = toolStackFrom.invoke(null, stack);
            return (int) getModifierLevel.invoke(tool, modifierId.newInstance(modifier));
        } catch (ReflectiveOperationException | RuntimeException e) {
            return 0;
        }
    }

    private static synchronized boolean resolveModifiers() {
        if (modifiersResolved) {
            return getModifierLevel != null;
        }
        modifiersResolved = true;
        if (!resolve()) {
            return false;
        }
        try {
            Class<?> id = Class.forName("slimeknights.tconstruct.library.modifiers.ModifierId");
            modifierId = id.getConstructor(ResourceLocation.class);
            getModifierLevel = Class.forName("slimeknights.tconstruct.library.tools.nbt.ToolStack")
                    .getMethod("getModifierLevel", id);
        } catch (ReflectiveOperationException | LinkageError e) {
            GuGuAddons.LOGGER.info("Tinkers' modifier levels not available ({})", e.toString());
            getModifierLevel = null;
        }
        return getModifierLevel != null;
    }

    /** Ticks a full draw of this launcher takes (Tinkers: 20 / draw speed). */
    public static int drawTicks(ItemStack stack) {
        return (int) Math.ceil(20.0F / Math.max(0.1F, stat(stack, "tconstruct:draw_speed", 1.0F)));
    }

    /** Speed of an arrow from this launcher at full draw (Tinkers: velocity x 3, for bows and crossbows). */
    public static float arrowSpeed(ItemStack stack) {
        return 3.0F * stat(stack, "tconstruct:velocity", 1.0F);
    }

    /** Whether a Tinkers' crossbow holds loaded ammo. */
    public static boolean crossbowLoaded(ItemStack stack) {
        if (launcher(stack) != Launcher.CROSSBOW || fireCrossbow == null) {
            return false;
        }
        try {
            Object data = persistentData.invoke(toolStackFrom.invoke(null, stack));
            return (boolean) dataContains.invoke(data, crossbowAmmoKey, 10);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    /**
     * Fires a loaded Tinkers' crossbow held by a non-player through Tinkers' own code (stats, modifiers, ammo), in
     * the direction the shooter faces. Returns false if nothing was fired.
     */
    public static boolean fireCrossbow(ItemStack stack, LivingEntity shooter, InteractionHand hand) {
        if (!crossbowLoaded(stack)) {
            return false;
        }
        try {
            Object tool = toolStackFrom.invoke(null, stack);
            CompoundTag ammo = (CompoundTag) dataCompound.invoke(persistentData.invoke(tool), crossbowAmmoKey);
            fireCrossbow.invoke(null, tool, shooter, false, hand, ammo);
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            GuGuAddons.LOGGER.warn("Failed to fire a Tinkers' crossbow for {}", shooter, e);
            return false;
        }
    }

    private static synchronized boolean resolveLaunchers() {
        if (launchersResolved) {
            return bowClass != null;
        }
        launchersResolved = true;
        if (!resolve()) {
            return false;
        }
        try {
            String ranged = "slimeknights.tconstruct.library.tools.item.ranged.";
            Class<?> bow = Class.forName(ranged + "ModifiableBowItem");
            Class<?> crossbow = Class.forName(ranged + "ModifiableCrossbowItem");
            Class<?> toolStack = Class.forName("slimeknights.tconstruct.library.tools.nbt.ToolStack");
            Class<?> toolView = Class.forName("slimeknights.tconstruct.library.tools.nbt.IToolStackView");
            Class<?> dataView = Class.forName("slimeknights.tconstruct.library.tools.nbt.IModDataView");
            persistentData = toolStack.getMethod("getPersistentData");
            dataContains = dataView.getMethod("contains", ResourceLocation.class, int.class);
            dataCompound = dataView.getMethod("getCompound", ResourceLocation.class);
            crossbowAmmoKey = (ResourceLocation) crossbow.getField("KEY_CROSSBOW_AMMO").get(null);
            fireCrossbow = crossbow.getMethod("fireCrossbow", toolView, LivingEntity.class, boolean.class,
                    InteractionHand.class, CompoundTag.class);
            bowClass = bow;
            crossbowClass = crossbow;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            GuGuAddons.LOGGER.info("Tinkers' launchers not available for expedition mobs ({})", e.toString());
            bowClass = null;
        }
        return bowClass != null;
    }

    private static synchronized boolean resolve() {
        if (resolved) {
            return available;
        }
        resolved = true;
        try {
            Class<?> toolStack = Class.forName("slimeknights.tconstruct.library.tools.nbt.ToolStack");
            Class<?> toolDefinition = Class.forName("slimeknights.tconstruct.library.tools.definition.ToolDefinition");
            Class<?> materialNbt = Class.forName("slimeknights.tconstruct.library.tools.nbt.MaterialNBT");
            Class<?> randomMaterial = Class.forName("slimeknights.tconstruct.library.materials.RandomMaterial");
            Class<?> materialHook = Class.forName(
                    "slimeknights.tconstruct.library.tools.definition.module.material.ToolMaterialHook");
            toolStackFrom = toolStack.getMethod("from", ItemStack.class);
            getDefinition = toolStack.getMethod("getDefinition");
            hasMaterials = toolDefinition.getMethod("hasMaterials");
            setMaterials = toolStack.getMethod("setMaterials", materialNbt);
            createStack = toolStack.getMethod("createStack");
            materialStats = materialHook.getMethod("stats", toolDefinition);
            buildMaterials = randomMaterial.getMethod("build", List.class, List.class, RandomSource.class);
            available = true;
        } catch (ReflectiveOperationException | LinkageError e) {
            GuGuAddons.LOGGER.info("Tinkers' Construct not available for expedition mob gear ({})", e.toString());
            available = false;
        }
        return available;
    }
}
