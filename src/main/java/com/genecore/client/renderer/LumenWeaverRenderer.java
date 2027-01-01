package com.genecore.client.renderer;

import com.genecore.client.TextureOverrides;

import com.genecore.GeneCore;
import com.genecore.client.model.LumenWeaverModel;
import com.genecore.entities.LumenWeaverEntity;
import com.genecore.genecore.MobAppearance;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Dedicated renderer for the lumen_weaver original species, using its own model and 128x128 texture. */
public class LumenWeaverRenderer extends MobRenderer<LumenWeaverEntity, LumenWeaverModel> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(GeneCore.rl("lumen_weaver"), "main");

    public LumenWeaverRenderer(EntityRendererProvider.Context context) {
        super(context, new LumenWeaverModel(context.bakeLayer(LAYER)), 0.5F);
    }

    @Override
    public ResourceLocation getTextureLocation(LumenWeaverEntity entity) {
        return TextureOverrides.entity(GeneCore.rl("textures/entity/lumen_weaver.png"));
    }

    @Override
    protected void scale(LumenWeaverEntity entity, PoseStack poseStack, float partialTickTime) {
        float baby = entity.isBaby() ? 0.5F : 1.0F;
        MobAppearance app = MobAppearance.of(entity);
        poseStack.scale(baby * app.scaleX(), baby * app.scaleY(), baby * app.scaleZ());
    }
}
