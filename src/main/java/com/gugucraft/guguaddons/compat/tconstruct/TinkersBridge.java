package com.gugucraft.guguaddons.compat.tconstruct;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.dungeon.DungeonTags;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

/**
 * Builds Tinkers' tools with random materials of a tier range, the same way Tinkers' own mob equipment does
 * ({@code MobEquipment.apply}), and lets mobs fire Tinkers' crossbows. Tinkers' is not a compile dependency (the
 * pack uses a self-maintained port), so the few calls go through reflection; if anything is missing, tools come
 * out without materials and launchers count as none.
 */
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
    private static Method randomBuilder;
    private static Method builderTier;
    private static Method builderBuild;
    private static Method materialStats;
    private static Method buildMaterials;

    private TinkersBridge() {
    }

    /**
     * A Tinkers' tool of the given item with random materials of tier {@code minTier..maxTier}, or null if the
     * item does not exist.
     */
    @Nullable
    public static ItemStack buildTool(ResourceLocation itemId, int minTier, int maxTier, RandomSource random) {
        Item item = BuiltInRegistries.ITEM.get(itemId);
        if (item == Items.AIR) {
            return null;
        }
        ItemStack stack = new ItemStack(item);
        if (!resolve()) {
            return stack;
        }
        try {
            Object tool = toolStackFrom.invoke(null, stack);
            Object definition = getDefinition.invoke(tool);
            if (!(boolean) hasMaterials.invoke(definition)) {
                return (ItemStack) createStack.invoke(tool);
            }
            Object builder = randomBuilder.invoke(null);
            builder = builderTier.invoke(builder, Math.min(minTier, maxTier), Math.max(minTier, maxTier));
            Object material = builderBuild.invoke(builder);
            List<?> stats = (List<?>) materialStats.invoke(null, definition);
            List<Object> materials = new ArrayList<>();
            for (int i = 0; i < stats.size(); i++) {
                materials.add(material);
            }
            Object materialNbt = buildMaterials.invoke(null, stats, materials, random);
            setMaterials.invoke(tool, materialNbt);
            return (ItemStack) createStack.invoke(tool);
        } catch (ReflectiveOperationException | RuntimeException e) {
            GuGuAddons.LOGGER.warn("Failed to build Tinkers' tool {}", itemId, e);
            return stack;
        }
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
            Class<?> builder = Class.forName("slimeknights.tconstruct.library.materials.RandomMaterial$RandomBuilder");
            Class<?> materialHook = Class.forName(
                    "slimeknights.tconstruct.library.tools.definition.module.material.ToolMaterialHook");
            toolStackFrom = toolStack.getMethod("from", ItemStack.class);
            getDefinition = toolStack.getMethod("getDefinition");
            hasMaterials = toolDefinition.getMethod("hasMaterials");
            setMaterials = toolStack.getMethod("setMaterials", materialNbt);
            createStack = toolStack.getMethod("createStack");
            randomBuilder = randomMaterial.getMethod("random");
            builderTier = builder.getMethod("tier", int.class, int.class);
            builderBuild = builder.getMethod("build");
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
