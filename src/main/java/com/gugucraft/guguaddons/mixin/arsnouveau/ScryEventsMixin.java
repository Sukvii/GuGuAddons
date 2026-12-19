package com.gugucraft.guguaddons.mixin.arsnouveau;

import com.gugucraft.guguaddons.client.compat.arsnouveau.ScryingMarkers;
import com.gugucraft.guguaddons.client.compat.arsnouveau.ScryingSearch;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.hollingsworth.arsnouveau.common.event.ScryEvents", remap = false)
public abstract class ScryEventsMixin {
    @Inject(method = "playerTickEvent", at = @At("HEAD"), cancellable = true)
    private static void guguaddons$search(PlayerTickEvent.Post event, CallbackInfo ci) {
        if (event.getEntity() == Minecraft.getInstance().player) {
            ScryingSearch.tick(event.getEntity());
        }
        ci.cancel();
    }

    @Inject(method = "renderScry", at = @At("HEAD"), cancellable = true)
    private static void guguaddons$renderMarkers(RenderLevelStageEvent event, CallbackInfo ci) {
        ScryingMarkers.render(event);
        ci.cancel();
    }
}
