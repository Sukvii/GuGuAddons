package com.gugucraft.guguaddons.dungeon.net;

import java.util.ArrayList;
import java.util.List;

import com.gugucraft.guguaddons.client.dungeon.DungeonClientState;
import com.gugucraft.guguaddons.dungeon.DungeonRun;
import com.gugucraft.guguaddons.dungeon.ExtractionPoint;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class DungeonNetwork {
    private static final String PROTOCOL_VERSION = "1";

    private DungeonNetwork() {
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(PROTOCOL_VERSION);
        registrar.playToClient(DungeonStateS2CPayload.TYPE, DungeonStateS2CPayload.STREAM_CODEC,
                DungeonNetwork::handleState);
    }

    private static void handleState(DungeonStateS2CPayload payload, IPayloadContext context) {
        if (!FMLEnvironment.dist.isClient()) {
            return;
        }
        // DungeonClientState is only resolved when this runs, i.e. on the client.
        context.enqueueWork(() -> DungeonClientState.apply(payload));
    }

    public static void sendState(ServerPlayer player, DungeonRun run, long now) {
        List<BlockPos> points = new ArrayList<>();
        for (ExtractionPoint point : run.extractionPoints()) {
            points.add(point.pos());
        }
        int channel = run.channelTicksOf(player.getUUID());
        PacketDistributor.sendToPlayer(player, new DungeonStateS2CPayload(run.id(), run.remainingTicks(now), points,
                channel, channel > 0 ? run.params().extractionChannelTicks() : 0));
    }

    public static void sendClear(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, DungeonStateS2CPayload.clear());
    }
}
