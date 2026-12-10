package com.gugucraft.guguaddons.dungeon.loot;

import java.util.List;
import java.util.Optional;

import com.gugucraft.guguaddons.compat.tconstruct.TinkersBridge;
import com.gugucraft.guguaddons.dungeon.DungeonDimension;
import com.gugucraft.guguaddons.dungeon.MaterialGrades;
import com.gugucraft.guguaddons.dungeon.RunParams;
import com.gugucraft.guguaddons.dungeon.gen.ActiveLayouts;
import com.gugucraft.guguaddons.dungeon.gen.RunLayout;
import com.gugucraft.guguaddons.registry.ModLootFunctions;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.phys.Vec3;

/**
 * Loot function {@code guguaddons:expedition_material} (D19): gives a Tinkers' part or repair kit a random material
 * of the run's grade range, the grade picked by the crate's ring like mob gear (see {@link MaterialGrades}). With
 * {@code filter} (a Tinkers' material tag) only materials also in that tag count, for the compat repair kits. If
 * no material fits, the item is dropped. Outside a run (a {@code /loot} test) the tier 1 params and the inner ring
 * stand in.
 */
public class ExpeditionMaterialFunction extends LootItemConditionalFunction {
    public static final MapCodec<ExpeditionMaterialFunction> CODEC = RecordCodecBuilder.mapCodec(instance -> commonFields(
            instance).and(ResourceLocation.CODEC.optionalFieldOf("filter").forGetter(function -> function.filter))
            .apply(instance, ExpeditionMaterialFunction::new));

    private final Optional<ResourceLocation> filter;

    protected ExpeditionMaterialFunction(List<LootItemCondition> conditions, Optional<ResourceLocation> filter) {
        super(conditions);
        this.filter = filter;
    }

    @Override
    public LootItemFunctionType<ExpeditionMaterialFunction> getType() {
        return ModLootFunctions.EXPEDITION_MATERIAL.get();
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        if (!TinkersBridge.isMaterialItem(stack)) {
            return stack;
        }
        Vec3 origin = context.getParamOrNull(LootContextParams.ORIGIN);
        RunLayout layout = origin != null && DungeonDimension.is(context.getLevel())
                ? ActiveLayouts.get(DungeonDimension.slotAt(origin))
                : null;
        RunParams params = layout != null ? layout.params() : RunParams.forTier(1);
        int ring = layout != null ? layout.ringAt(BlockPos.containing(origin)) : 1;
        int grade = MaterialGrades.pick(params, ring, false, context.getRandom());
        List<ResourceLocation> allowed = filter.map(tag -> TinkersBridge.partMaterials(stack.getItem(), tag))
                .orElse(null);
        for (ResourceLocation tag : MaterialGrades.tagsFrom(params, grade)) {
            List<ResourceLocation> choices = TinkersBridge.partMaterials(stack.getItem(), tag);
            if (allowed != null) {
                choices = choices.stream().filter(allowed::contains).toList();
            }
            if (!choices.isEmpty()) {
                TinkersBridge.setPartMaterial(stack, choices.get(context.getRandom().nextInt(choices.size())));
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }
}
