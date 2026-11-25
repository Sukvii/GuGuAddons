package com.gugucraft.guguaddons.dungeon.permit;

import java.util.ArrayList;
import java.util.List;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.menu.PermitWorkbenchMenu;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Permit modifier summaries for clients, and workbench actions from clients. */
@EventBusSubscriber(modid = GuGuAddons.MODID)
public final class PermitNetwork {
    /** All modifier summaries and the base capacity of each permit tier (index 0 = tier 1). */
    public record ModifierListS2CPayload(List<ExpeditionModifier.Summary> modifiers, List<Integer> capacities)
            implements CustomPacketPayload {
        public static final Type<ModifierListS2CPayload> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID, "expedition_modifiers"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ModifierListS2CPayload> STREAM_CODEC = StreamCodec
                .composite(ExpeditionModifier.Summary.STREAM_CODEC.apply(ByteBufCodecs.list()),
                        ModifierListS2CPayload::modifiers,
                        ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), ModifierListS2CPayload::capacities,
                        ModifierListS2CPayload::new);

        @Override
        public Type<ModifierListS2CPayload> type() {
            return TYPE;
        }
    }

    /** {@code add}: apply {@code modifier}; otherwise remove it. */
    public record WorkbenchActionC2SPayload(int containerId, boolean add, ResourceLocation modifier)
            implements CustomPacketPayload {
        public static final Type<WorkbenchActionC2SPayload> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID, "permit_workbench_action"));
        public static final StreamCodec<RegistryFriendlyByteBuf, WorkbenchActionC2SPayload> STREAM_CODEC = StreamCodec
                .composite(ByteBufCodecs.VAR_INT, WorkbenchActionC2SPayload::containerId,
                        ByteBufCodecs.BOOL, WorkbenchActionC2SPayload::add,
                        ResourceLocation.STREAM_CODEC, WorkbenchActionC2SPayload::modifier,
                        WorkbenchActionC2SPayload::new);

        @Override
        public Type<WorkbenchActionC2SPayload> type() {
            return TYPE;
        }
    }

    private PermitNetwork() {
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(ModifierListS2CPayload.TYPE, ModifierListS2CPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> ExpeditionModifiers.acceptClientSummaries(payload.modifiers(), payload.capacities())));
        registrar.playToServer(WorkbenchActionC2SPayload.TYPE, WorkbenchActionC2SPayload.STREAM_CODEC,
                PermitNetwork::handleAction);
    }

    private static void handleAction(WorkbenchActionC2SPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player && player.containerMenu instanceof PermitWorkbenchMenu menu
                    && menu.containerId == payload.containerId()) {
                if (payload.add()) {
                    menu.apply(player, payload.modifier());
                } else {
                    menu.remove(player, payload.modifier());
                }
            }
        });
    }

    @SubscribeEvent
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        List<ExpeditionModifier.Summary> summaries = new ArrayList<>();
        for (ExpeditionModifier modifier : ExpeditionModifiers.all()) {
            summaries.add(modifier.summary());
        }
        List<Integer> capacities = new ArrayList<>();
        for (int tier = 1; tier <= com.gugucraft.guguaddons.dungeon.data.ExpeditionData.maxTier(); tier++) {
            capacities.add(ExpeditionModifiers.baseCapacity(tier));
        }
        ModifierListS2CPayload payload = new ModifierListS2CPayload(summaries, capacities);
        event.getRelevantPlayers().forEach(player -> PacketDistributor.sendToPlayer(player, payload));
    }
}
