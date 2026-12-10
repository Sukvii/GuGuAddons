package com.gugucraft.guguaddons.dungeon;

import java.util.ArrayList;
import java.util.List;

import com.gugucraft.guguaddons.GuGuAddons;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;

/**
 * Expedition material grades (D19). The pack sorts Tinkers' materials by real strength into five Tinkers' material
 * tags, {@code guguaddons:expedition/grade_1..5}; a material in none of them never shows up in the dungeon. A run
 * uses the grade range from its params. Mob gear and armory parts share it: a normal mob or an armory crate takes
 * the highest grade with a per-ring chance and a lower one otherwise, elites and bosses always the highest.
 */
public final class MaterialGrades {
    /** Exclusive materials a tier-3 elite may get one part of (D10); kept out of every grade. */
    public static final ResourceLocation ELITE_EXCLUSIVE = tag("elite_exclusive");

    private MaterialGrades() {
    }

    public static ResourceLocation gradeTag(int grade) {
        return tag("grade_" + grade);
    }

    private static ResourceLocation tag(String name) {
        return ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID, "expedition/" + name);
    }

    /**
     * The grade for a mob or a crate in a ring (0, the start room, counts as inner); {@code top} for elites and
     * bosses. Below the top grade, the lower grades are equally likely.
     */
    public static int pick(RunParams params, int ring, boolean top, RandomSource random) {
        int min = Math.max(1, params.getInt(RunParams.MATERIAL_GRADE_MIN));
        int max = Math.max(min, params.getInt(RunParams.MATERIAL_GRADE_MAX));
        if (top || min == max || random.nextDouble() < params.materialHighGrade(ring)) {
            return max;
        }
        return min + random.nextInt(max - min);
    }

    /**
     * Tags to draw from for {@code grade}: its own first, then the rest of the run's range, nearest first and the
     * higher one on a tie, for parts the grade has no material for.
     */
    public static List<ResourceLocation> tagsFrom(RunParams params, int grade) {
        int min = Math.max(1, params.getInt(RunParams.MATERIAL_GRADE_MIN));
        int max = Math.max(min, params.getInt(RunParams.MATERIAL_GRADE_MAX));
        List<ResourceLocation> tags = new ArrayList<>(max - min + 1);
        tags.add(gradeTag(grade));
        for (int distance = 1; distance <= max - min; distance++) {
            if (grade + distance <= max) {
                tags.add(gradeTag(grade + distance));
            }
            if (grade - distance >= min) {
                tags.add(gradeTag(grade - distance));
            }
        }
        return tags;
    }
}
