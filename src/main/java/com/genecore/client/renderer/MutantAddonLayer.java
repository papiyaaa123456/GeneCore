package com.genecore.client.renderer;

import com.genecore.client.model.MutantMobModel;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/** Generic post-pass that renders a mutant model's extra solid feathered/crystal/armor geometry. */
@OnlyIn(Dist.CLIENT)
public class MutantAddonLayer<T extends LivingEntity, M extends EntityModel<T> & MutantMobModel<T>>
        extends RenderLayer<T, M> {
    public MutantAddonLayer(RenderLayerParent<T, M> renderer) {
        super(renderer);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, T entity, float limbSwing,
            float limbSwingAmount, float partialTicks, float ageInTicks, float netHeadYaw, float headPitch) {
        if (entity.isInvisible()) {
            return;
        }
        this.getParentModel().renderAddons(poseStack, buffer, packedLight,
                LivingEntityRenderer.getOverlayCoords(entity, 0.0F), entity);
    }
}