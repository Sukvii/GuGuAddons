package com.gugucraft.guguaddons.registry;

import java.util.function.Supplier;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.dungeon.DeathStash;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class ModAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES = DeferredRegister
            .create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, GuGuAddons.MODID);

    /** Brought-in items held back from a dungeon death, returned on respawn. */
    public static final Supplier<AttachmentType<DeathStash>> DUNGEON_DEATH_STASH = ATTACHMENT_TYPES
            .register("expedition_death_stash", () -> AttachmentType.builder(DeathStash::empty)
                    .serialize(DeathStash.SERIALIZER)
                    .build());

    private ModAttachments() {
    }

    public static void register(IEventBus eventBus) {
        ATTACHMENT_TYPES.register(eventBus);
    }
}
