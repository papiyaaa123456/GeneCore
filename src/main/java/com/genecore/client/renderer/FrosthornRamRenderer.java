package com.genecore.client.renderer;

import com.genecore.client.TextureOverrides;

import com.genecore.GeneCore;
import com.genecore.client.model.FrosthornRamModel;
import com.genecore.entities.FrosthornRamEntity;
import com.genecore.genecore.MobAppearance;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Dedicated renderer for the frosthorn_ram original species, using its own model and 128x128 texture. */
public class FrosthornRamRenderer extends MobRenderer<FrosthornRamEntity, FrosthornRamModel> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(GeneCore.rl("frosthorn_ram"), "main");

    public FrosthornRamRenderer(EntityRendererProvider.Context context) {
        super(context, new FrosthornRamModel(context.bakeLayer(LAYER)), 0.45F);
    }

    @Override
    public ResourceLocation getTextureLocation(FrosthornRamEntity entity) {
        return TextureOverrides.entity(GeneCore.rl("textures/entity/frosthorn_ram.png"));
    }

    @Override
    protected void scale(FrosthornRamEntity entity, PoseStack poseStack, float partialTickTime) {
        float baby = entity.isBaby() ? 0.5F : 1.0F;
        MobAppearance app = MobAppearance.of(entity);
        poseStack.scale(baby * app.scaleX(), baby * app.scaleY(), baby * app.scaleZ());
    }
}
