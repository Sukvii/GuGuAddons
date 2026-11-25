package com.gugucraft.guguaddons.block.custom.expedition;

import java.util.Locale;

import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.BlockPos;

/** Container marker; {@code kind=random} lets the run pick by ring weights, other kinds force a container type. */
public class ContainerMarkerBlock extends MarkerBlock {
    public enum Kind implements StringRepresentable {
        RANDOM,
        SUPPLY,
        ARMORY,
        VALUABLES,
        SAFE;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final EnumProperty<Kind> KIND = EnumProperty.create("kind", Kind.class);

    public ContainerMarkerBlock(Properties properties) {
        super(Type.CONTAINER, properties);
        registerDefaultState(stateDefinition.any().setValue(KIND, Kind.RANDOM));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(KIND);
    }

    /** Creative builders cycle the kind by using the marker. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hitResult) {
        if (!player.getAbilities().mayBuild) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            Kind[] kinds = Kind.values();
            Kind next = kinds[(state.getValue(KIND).ordinal() + 1) % kinds.length];
            level.setBlock(pos, state.setValue(KIND, next), Block.UPDATE_CLIENTS);
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    "message.guguaddons.expedition.marker_kind",
                    net.minecraft.network.chat.Component.translatable("container.guguaddons.expedition_"
                            + next.getSerializedName())), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
