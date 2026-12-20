package com.gugucraft.guguaddons.event;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.block.entity.QuestInterfaceBlockEntity;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

@EventBusSubscriber(modid = GuGuAddons.MODID)
public class QuestStructureEvents {

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!event.getLevel().isClientSide) {
            QuestInterfaceBlockEntity.flushStructureChanges(event.getLevel());
        }
    }

    @SubscribeEvent
    public static void onChunkLoad(net.neoforged.neoforge.event.level.ChunkEvent.Load event) {
        if (event.getLevel() instanceof Level level && !level.isClientSide) {
            QuestInterfaceBlockEntity.markStructureDirtyForChunk(level, event.getChunk().getPos());
        }
    }

    @SubscribeEvent
    public static void onChunkUnload(net.neoforged.neoforge.event.level.ChunkEvent.Unload event) {
        if (event.getLevel() instanceof Level level && !level.isClientSide) {
            // Unload/shutdown path: only mark loaded interfaces dirty. Recomputing
            // here (requestStructureRefresh) can synchronously access neighboring
            // chunks and stall the server thread during "Saving worlds".
            QuestInterfaceBlockEntity.markStructureDirtyForChunk(level, event.getChunk().getPos());
        }
    }
}
