package com.gugucraft.guguaddons.dungeon;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import javax.annotation.Nullable;

import com.gugucraft.guguaddons.block.custom.expedition.ExpeditionGateBlock;
import com.gugucraft.guguaddons.config.Config;
import com.gugucraft.guguaddons.item.ExpeditionPermitItem;

import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.Team;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The countdown between using the entrance and the run starting. Team members standing near the entrance when it
 * ends enter together; that set is the run's locked roster.
 */
public final class DungeonBoarding {
    private static final class Boarding {
        private final UUID key;
        @Nullable
        private final UUID teamId;
        private final UUID initiator;
        private final ResourceKey<Level> dimension;
        private final BlockPos entrance;
        private final int tier;
        /** The permit taken from the initiator; given back if no run starts. Empty when free entry is on. */
        private final ItemStack permit;
        private final boolean taken;
        private int ticksLeft;

        private Boarding(UUID key, @Nullable UUID teamId, UUID initiator, ResourceKey<Level> dimension,
                BlockPos entrance, int tier, ItemStack permit, boolean taken, int ticksLeft) {
            this.key = key;
            this.teamId = teamId;
            this.initiator = initiator;
            this.dimension = dimension;
            this.entrance = entrance;
            this.tier = tier;
            this.permit = permit;
            this.taken = taken;
            this.ticksLeft = ticksLeft;
        }

        private List<ResourceLocation> modifiers() {
            return permit.isEmpty() ? List.of() : ExpeditionPermitItem.modifiers(permit);
        }
    }

    private static final Map<UUID, Boarding> BOARDINGS = new HashMap<>();

    private DungeonBoarding() {
    }

    /**
     * A player used the entrance, holding {@code held} (a permit, or anything else). Starts the team's countdown
     * (taking one permit), joins it, or cancels it for the initiator.
     */
    public static void request(ServerPlayer player, BlockPos entrance, ItemStack held) {
        UUID teamId = teamIdOf(player);
        UUID key = teamId != null ? teamId : player.getUUID();
        Boarding existing = BOARDINGS.get(key);
        if (existing != null) {
            if (existing.initiator.equals(player.getUUID())) {
                BOARDINGS.remove(key);
                updateGate(player.server, existing);
                refund(player.server, existing);
                for (ServerPlayer member : nearbyMembers(player.server, existing)) {
                    member.displayClientMessage(Component.translatable("message.guguaddons.expedition.boarding.cancelled")
                            .withStyle(ChatFormatting.YELLOW), true);
                }
            } else {
                player.displayClientMessage(Component.translatable("message.guguaddons.expedition.boarding.joined")
                        .withStyle(ChatFormatting.GOLD), true);
            }
            return;
        }
        Optional<Component> problem = DungeonManager.entryProblem(player);
        if (problem.isPresent()) {
            player.sendSystemMessage(problem.get().copy().withStyle(ChatFormatting.RED));
            return;
        }
        int tier;
        ItemStack permit;
        if (held.getItem() instanceof ExpeditionPermitItem permitItem) {
            tier = permitItem.tier();
            permit = held.copyWithCount(1);
            if (!player.hasInfiniteMaterials()) {
                held.shrink(1);
            }
        } else if (!Config.isDungeonPermitRequired()) {
            tier = 1;
            permit = ItemStack.EMPTY;
        } else {
            player.displayClientMessage(Component.translatable("message.guguaddons.expedition.boarding.need_permit")
                    .withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        int countdown = Config.getDungeonBoardingCountdownTicks();
        Boarding boarding = new Boarding(key, teamId, player.getUUID(), player.level().dimension(),
                entrance.immutable(), tier, permit, !permit.isEmpty() && !player.hasInfiniteMaterials(), countdown);
        if (countdown <= 0) {
            finish(player.server, boarding);
            return;
        }
        BOARDINGS.put(key, boarding);
        updateGate(player.server, boarding);
        player.level().playSound(null, entrance, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 1.0F, 0.8F);
        announce(player.server, boarding);
    }

    public static void tick(MinecraftServer server) {
        if (BOARDINGS.isEmpty()) {
            return;
        }
        Iterator<Boarding> it = BOARDINGS.values().iterator();
        List<Boarding> due = new ArrayList<>();
        while (it.hasNext()) {
            Boarding boarding = it.next();
            boarding.ticksLeft--;
            if (boarding.ticksLeft <= 0) {
                it.remove();
                due.add(boarding);
            } else if (boarding.ticksLeft % 20 == 0) {
                announce(server, boarding);
            }
        }
        for (Boarding boarding : due) {
            updateGate(server, boarding);
            finish(server, boarding);
        }
    }

    public static void clear(MinecraftServer server) {
        List<Boarding> boardings = new ArrayList<>(BOARDINGS.values());
        BOARDINGS.clear();
        for (Boarding boarding : boardings) {
            updateGate(server, boarding);
            refund(server, boarding);
        }
    }

    /** Lights the entrance while any countdown started at it is running. */
    private static void updateGate(MinecraftServer server, Boarding changed) {
        ServerLevel level = server.getLevel(changed.dimension);
        if (level == null || !level.isLoaded(changed.entrance)) {
            return;
        }
        BlockState state = level.getBlockState(changed.entrance);
        if (!state.hasProperty(ExpeditionGateBlock.ACTIVE)) {
            return;
        }
        boolean active = false;
        for (Boarding boarding : BOARDINGS.values()) {
            if (boarding.dimension.equals(changed.dimension) && boarding.entrance.equals(changed.entrance)) {
                active = true;
                break;
            }
        }
        if (state.getValue(ExpeditionGateBlock.ACTIVE) != active) {
            level.setBlock(changed.entrance, state.setValue(ExpeditionGateBlock.ACTIVE, active), Block.UPDATE_ALL);
        }
    }

    /** Gives the permit back to the initiator (or drops it at the entrance if they left). */
    private static void refund(MinecraftServer server, Boarding boarding) {
        if (boarding.permit.isEmpty() || !boarding.taken) {
            return;
        }
        ServerPlayer initiator = server.getPlayerList().getPlayer(boarding.initiator);
        if (initiator != null) {
            initiator.getInventory().placeItemBackInInventory(boarding.permit.copy());
            return;
        }
        ServerLevel level = server.getLevel(boarding.dimension);
        if (level != null) {
            net.minecraft.world.Containers.dropItemStack(level, boarding.entrance.getX() + 0.5D,
                    boarding.entrance.getY() + 1.0D, boarding.entrance.getZ() + 0.5D, boarding.permit.copy());
        }
    }

    private static void announce(MinecraftServer server, Boarding boarding) {
        Component message = Component.translatable("message.guguaddons.expedition.boarding.countdown",
                Mth.ceil(boarding.ticksLeft / 20.0F)).withStyle(ChatFormatting.GOLD);
        for (ServerPlayer member : nearbyMembers(server, boarding)) {
            member.displayClientMessage(message, true);
        }
    }

    private static void finish(MinecraftServer server, Boarding boarding) {
        List<ServerPlayer> roster = new ArrayList<>();
        for (ServerPlayer member : nearbyMembers(server, boarding)) {
            Optional<Component> problem = DungeonManager.entryProblem(member);
            if (problem.isPresent()) {
                member.sendSystemMessage(Component.translatable("message.guguaddons.expedition.boarding.left_behind",
                        problem.get()).withStyle(ChatFormatting.RED));
                continue;
            }
            roster.add(member);
        }
        if (roster.isEmpty()) {
            ServerPlayer initiator = server.getPlayerList().getPlayer(boarding.initiator);
            if (initiator != null) {
                initiator.displayClientMessage(Component.translatable("message.guguaddons.expedition.boarding.nobody")
                        .withStyle(ChatFormatting.RED), true);
            }
            refund(server, boarding);
            return;
        }
        if (DungeonManager.startRun(server, boarding.teamId, roster, boarding.tier, boarding.modifiers()) == null) {
            refund(server, boarding);
        }
    }

    /** Online team members (or the initiator alone) in range of the entrance. */
    private static List<ServerPlayer> nearbyMembers(MinecraftServer server, Boarding boarding) {
        double radius = Config.getDungeonBoardingRadius();
        double radiusSq = radius * radius;
        List<ServerPlayer> result = new ArrayList<>();
        for (ServerPlayer player : candidates(server, boarding)) {
            if (player.level().dimension().equals(boarding.dimension)
                    && player.distanceToSqr(boarding.entrance.getCenter()) <= radiusSq) {
                result.add(player);
            }
        }
        return result;
    }

    private static Collection<ServerPlayer> candidates(MinecraftServer server, Boarding boarding) {
        if (boarding.teamId != null && FTBTeamsAPI.api().isManagerLoaded()) {
            Optional<Team> team = FTBTeamsAPI.api().getManager().getTeamByID(boarding.teamId);
            if (team.isPresent()) {
                return team.get().getOnlineMembers();
            }
        }
        ServerPlayer initiator = server.getPlayerList().getPlayer(boarding.initiator);
        return initiator == null ? List.of() : List.of(initiator);
    }

    @Nullable
    private static UUID teamIdOf(ServerPlayer player) {
        if (!FTBTeamsAPI.api().isManagerLoaded()) {
            return null;
        }
        return FTBTeamsAPI.api().getManager().getTeamForPlayer(player).map(Team::getId).orElse(null);
    }
}
