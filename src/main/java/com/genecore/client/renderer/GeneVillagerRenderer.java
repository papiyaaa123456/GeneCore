package com.genecore.client.renderer;

import com.genecore.client.TextureOverrides;
import com.genecore.genecore.MobAppearance;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.VillagerRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.npc.Villager;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/** Vanilla villager renderer with genetic body scaling layered after vanilla baby/profession scale. */
@OnlyIn(Dist.CLIENT)
public class GeneVillagerRenderer extends VillagerRenderer {
    public GeneVillagerRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(Villager entity) {
        return TextureOverrides.entity(super.getTextureLocation(entity));
    }

    @Override
    protected void scale(Villager entity, PoseStack poseStack, float partialTickTime) {
        super.scale(entity, poseStack, partialTickTime);
        MobAppearance app = MobAppearance.of(entity);
        poseStack.scale(app.scaleX(), app.scaleY(), app.scaleZ());
    }

    @Override
    protected float getShadowRadius(Villager entity) {
        return super.getShadowRadius(entity) * MobAppearance.of(entity).maxScale();
    }
}
