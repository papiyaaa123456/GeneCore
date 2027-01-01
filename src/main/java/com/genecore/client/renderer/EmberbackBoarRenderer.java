package com.genecore.client.renderer;

import com.genecore.client.TextureOverrides;

import com.genecore.GeneCore;
import com.genecore.client.model.EmberbackBoarModel;
import com.genecore.entities.EmberbackBoarEntity;
import com.genecore.genecore.MobAppearance;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Dedicated renderer for the emberback_boar original species, using its own model and 128x128 texture. */
public class EmberbackBoarRenderer extends MobRenderer<EmberbackBoarEntity, EmberbackBoarModel> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(GeneCore.rl("emberback_boar"), "main");

    public EmberbackBoarRenderer(EntityRendererProvider.Context context) {
        super(context, new EmberbackBoarModel(context.bakeLayer(LAYER)), 0.45F);
    }

    @Override
    public ResourceLocation getTextureLocation(EmberbackBoarEntity entity) {
        return TextureOverrides.entity(GeneCore.rl("textures/entity/emberback_boar.png"));
    }

    @Override
    protected void scale(EmberbackBoarEntity entity, PoseStack poseStack, float partialTickTime) {
        float baby = entity.isBaby() ? 0.5F : 1.0F;
        MobAppearance app = MobAppearance.of(entity);
        poseStack.scale(baby * app.scaleX(), baby * app.scaleY(), baby * app.scaleZ());
    }
}
