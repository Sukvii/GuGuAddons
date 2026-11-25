package com.gugucraft.guguaddons.compat.tconstruct;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import com.gugucraft.guguaddons.GuGuAddons;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Builds Tinkers' tools with random materials of a tier range, the same way Tinkers' own mob equipment does
 * ({@code MobEquipment.apply}). Tinkers' is not a compile dependency (the pack uses a self-maintained port), so
 * the few calls go through reflection; if anything is missing, tools come out without materials.
 */
public final class TinkersBridge {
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
