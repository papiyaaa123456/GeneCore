package com.genecore.client.renderer;

import com.genecore.client.TextureOverrides;

import com.genecore.GeneCore;
import com.genecore.client.model.CrystalbackBorerModel;
import com.genecore.entities.CrystalbackBorerEntity;
import com.genecore.genecore.MobAppearance;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Dedicated renderer for the crystalback_borer original species, using its own model and 128x128 texture. */
public class CrystalbackBorerRenderer extends MobRenderer<CrystalbackBorerEntity, CrystalbackBorerModel> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(GeneCore.rl("crystalback_borer"), "main");

    public CrystalbackBorerRenderer(EntityRendererProvider.Context context) {
        super(context, new CrystalbackBorerModel(context.bakeLayer(LAYER)), 0.4F);
    }

    @Override
    public ResourceLocation getTextureLocation(CrystalbackBorerEntity entity) {
        return TextureOverrides.entity(GeneCore.rl("textures/entity/crystalback_borer.png"));
    }

    @Override
    protected void scale(CrystalbackBorerEntity entity, PoseStack poseStack, float partialTickTime) {
        float baby = entity.isBaby() ? 0.5F : 1.0F;
        MobAppearance app = MobAppearance.of(entity);
        poseStack.scale(baby * app.scaleX(), baby * app.scaleY(), baby * app.scaleZ());
    }
}
