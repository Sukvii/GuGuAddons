package com.gugucraft.guguaddons.dungeon.net;

import java.util.ArrayList;
import java.util.List;

import com.gugucraft.guguaddons.client.dungeon.DungeonClientState;
import com.gugucraft.guguaddons.dungeon.DungeonExtraction;
import com.gugucraft.guguaddons.dungeon.DungeonRun;
import com.gugucraft.guguaddons.dungeon.ExtractionPoint;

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
        registrar.playToClient(DungeonLoadS2CPayload.TYPE, DungeonLoadS2CPayload.STREAM_CODEC,
                DungeonNetwork::handleLoad);
        registrar.playToClient(DungeonDownedS2CPayload.TYPE, DungeonDownedS2CPayload.STREAM_CODEC,
                DungeonNetwork::handleDowned);
    }

    private static void handleDowned(DungeonDownedS2CPayload payload, IPayloadContext context) {
        if (!FMLEnvironment.dist.isClient()) {
            return;
        }
        context.enqueueWork(() -> DungeonClientState.applyDowned(payload));
    }

    public static void sendDowned(ServerPlayer player, DungeonDownedS2CPayload payload) {
        PacketDistributor.sendToPlayer(player, payload);
    }

    private static void handleLoad(DungeonLoadS2CPayload payload, IPayloadContext context) {
        if (!FMLEnvironment.dist.isClient()) {
            return;
        }
        context.enqueueWork(() -> DungeonClientState.applyLoad(payload));
    }

    public static void sendLoad(ServerPlayer player, float load, float capacity) {
        PacketDistributor.sendToPlayer(player, new DungeonLoadS2CPayload(load, capacity));
    }

    private static void handleState(DungeonStateS2CPayload payload, IPayloadContext context) {
        if (!FMLEnvironment.dist.isClient()) {
            return;
        }
        // DungeonClientState is only resolved when this runs, i.e. on the client.
        context.enqueueWork(() -> DungeonClientState.apply(payload));
    }

    public static void sendState(ServerPlayer player, DungeonRun run, long now) {
        List<DungeonStateS2CPayload.Point> points = new ArrayList<>();
        long runTicks = now - run.startTick();
        for (ExtractionPoint point : run.extractionPoints()) {
            points.add(new DungeonStateS2CPayload.Point(point.pos(), point.condition().ordinal(),
                    point.isOpen(runTicks, run.params()), point.ticksUntilOpen(runTicks, run.params())));
        }
        int channel = run.channelTicksOf(player.getUUID());
        PacketDistributor.sendToPlayer(player, new DungeonStateS2CPayload(run.id(), run.remainingTicks(now), points,
                channel, channel > 0 ? run.params().extractionChannelTicks() : 0,
                channel > 0 && DungeonExtraction.isChannelPaused(player.getUUID())));
    }

    public static void sendClear(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, DungeonStateS2CPayload.clear());
    }
}
