package com.gugucraft.guguaddons.dungeon.gen;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import javax.annotation.Nullable;

import com.gugucraft.guguaddons.registry.ModWorldgen;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * Turns blocks whose own {@code rotate()} ignores the rotation although their state depends on direction, e.g.
 * Handcrafted tables (the joined {@code shape} such as {@code north_east_corner}) or Tinkers' platforms (connection
 * flags). Processors run before the template rotates each state, and for these blocks that step changes nothing, so
 * turning them here leaves them right in a rotated room. Blocks that rotate themselves are left alone.
 */
public class RotationFixProcessor extends StructureProcessor {
    public static final RotationFixProcessor INSTANCE = new RotationFixProcessor();
    public static final MapCodec<RotationFixProcessor> CODEC = MapCodec.unit(() -> INSTANCE);

    private static final Set<String> HORIZONTAL = Set.of("north", "east", "south", "west");

    @Nullable
    @Override
    public StructureTemplate.StructureBlockInfo processBlock(LevelReader level, BlockPos offset, BlockPos pos,
            StructureTemplate.StructureBlockInfo rawInfo, StructureTemplate.StructureBlockInfo info,
            StructurePlaceSettings settings) {
        Rotation rotation = settings.getRotation();
        BlockState state = info.state();
        if (rotation == Rotation.NONE || state.getProperties().isEmpty() || state.rotate(rotation) != state) {
            return info;
        }
        BlockState turned = turn(state, rotation);
        return turned == state ? info : new StructureTemplate.StructureBlockInfo(info.pos(), turned, info.nbt());
    }

    /** The state as it should look after the rotation, judged from property names and values alone. */
    static BlockState turn(BlockState state, Rotation rotation) {
        boolean quarter = rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90;
        BlockState result = state;
        for (Property<?> property : state.getProperties()) {
            String name = property.getName();
            if (HORIZONTAL.contains(name)) {
                // per-side flags or sides (north=true...): the value moves to the side it now faces
                Property<?> target = state.getBlock().getStateDefinition()
                        .getProperty(rotation.rotate(Direction.byName(name)).getName());
                result = target == null ? result : moveValue(state, property, result, target);
            } else if (property instanceof BooleanProperty && (name.equals("x") || name.equals("z"))) {
                // arms along an axis (girders)
                Property<?> other = state.getBlock().getStateDefinition().getProperty(name.equals("x") ? "z" : "x");
                result = !quarter || other == null ? result : moveValue(state, property, result, other);
            } else {
                result = turnValue(state, result, property, rotation, quarter);
            }
        }
        return result;
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static BlockState moveValue(BlockState from, Property source, BlockState to, Property target) {
        Comparable value = from.getValue(source);
        return target.getPossibleValues().contains(value) ? to.setValue(target, value) : to;
    }

    @SuppressWarnings("unchecked")
    private static <T extends Comparable<T>> BlockState turnValue(BlockState from, BlockState to,
            Property<T> property, Rotation rotation, boolean quarter) {
        T value = from.getValue(property);
        Object turned;
        if (value instanceof Direction direction) {
            turned = direction.getAxis().isHorizontal() ? rotation.rotate(direction) : null;
        } else if (value instanceof Direction.Axis axis) {
            turned = quarter && axis != Direction.Axis.Y
                    ? (axis == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X)
                    : null;
        } else {
            turned = byWords(property, property.getName(value), rotation);
        }
        return turned != null && property.getPossibleValues().contains(turned) ? to.setValue(property, (T) turned)
                : to;
    }

    /** Enum values named with directions ("north_east_corner", "east_west_center"): turn the direction words. */
    @Nullable
    private static <T extends Comparable<T>> T byWords(Property<T> property, String name, Rotation rotation) {
        String[] words = name.split("_");
        boolean any = false;
        for (int i = 0; i < words.length; i++) {
            if (HORIZONTAL.contains(words[i])) {
                words[i] = rotation.rotate(Direction.byName(words[i])).getName();
                any = true;
            }
        }
        if (!any) {
            return null;
        }
        for (T candidate : property.getPossibleValues()) {
            if (sameWords(words, property.getName(candidate).split("_"))) {
                return candidate;
            }
        }
        return null;
    }

    /** Same words in the same places, except that the direction words may come in any order. */
    private static boolean sameWords(String[] wanted, String[] candidate) {
        if (wanted.length != candidate.length) {
            return false;
        }
        List<String> wantedDirections = new ArrayList<>();
        List<String> candidateDirections = new ArrayList<>();
        for (int i = 0; i < wanted.length; i++) {
            boolean a = HORIZONTAL.contains(wanted[i]);
            boolean b = HORIZONTAL.contains(candidate[i]);
            if (a != b || !a && !wanted[i].equals(candidate[i])) {
                return false;
            }
            if (a) {
                wantedDirections.add(wanted[i]);
                candidateDirections.add(candidate[i]);
            }
        }
        Collections.sort(wantedDirections);
        Collections.sort(candidateDirections);
        return wantedDirections.equals(candidateDirections);
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return ModWorldgen.ROTATION_FIX_PROCESSOR.get();
    }
}
