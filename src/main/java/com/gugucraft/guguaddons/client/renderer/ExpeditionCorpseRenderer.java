package com.gugucraft.guguaddons.client.renderer;

import java.util.HashMap;
import java.util.Map;

import com.gugucraft.guguaddons.entity.ExpeditionCorpseEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

/** Draws an elite's corpse as its own model lying on its back, wearing the gear still inside. */
public class ExpeditionCorpseRenderer extends EntityRenderer<ExpeditionCorpseEntity> {
    private final Map<Integer, LivingEntity> bodies = new HashMap<>();

    public ExpeditionCorpseRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.0F;
    }

    @Override
    public void render(ExpeditionCorpseEntity corpse, float yaw, float partialTick, PoseStack poseStack,
            MultiBufferSource buffers, int light) {
        LivingEntity body = bodyFor(corpse);
        if (body != null) {
            for (int i = 0; i < ExpeditionCorpseEntity.SHOWN_SLOTS.length; i++) {
                body.setItemSlot(ExpeditionCorpseEntity.SHOWN_SLOTS[i], corpse.shown(i));
            }
            body.setYRot(0.0F);
            body.yRotO = 0.0F;
            body.yBodyRot = 0.0F;
            body.yBodyRotO = 0.0F;
            body.yHeadRot = 0.0F;
            body.yHeadRotO = 0.0F;
            body.setXRot(0.0F);
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - corpse.getYRot()));
            poseStack.translate(0.0D, 0.15D, 0.0D);
            poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
            poseStack.translate(0.0D, -body.getBbHeight() * 0.5D, 0.0D);
            try {
                EntityRenderer<? super LivingEntity> renderer = Minecraft.getInstance().getEntityRenderDispatcher()
                        .getRenderer(body);
                renderer.render(body, 0.0F, 0.0F, poseStack, buffers, light);
            } catch (RuntimeException ignored) {
                // A mod renderer that cannot draw a detached body: skip the body, keep the name tag.
            }
            poseStack.popPose();
        }
        super.render(corpse, yaw, partialTick, poseStack, buffers, light);
    }

    private LivingEntity bodyFor(ExpeditionCorpseEntity corpse) {
        LivingEntity body = bodies.get(corpse.getId());
        String type = corpse.bodyType();
        if (body != null && EntityType.getKey(body.getType()).toString().equals(type)) {
            return body;
        }
        Entity created = EntityType.byString(type).map(entityType -> entityType.create(corpse.level())).orElse(null);
        if (created instanceof LivingEntity living) {
            living.setSilent(true);
            bodies.put(corpse.getId(), living);
            if (bodies.size() > 64) {
                bodies.keySet().removeIf(id -> corpse.level().getEntity(id) == null);
            }
            return living;
        }
        return null;
    }

    @Override
    public ResourceLocation getTextureLocation(ExpeditionCorpseEntity entity) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
