package com.genecore.client.model;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.LivingEntity;

/** Implemented by the mutant mob models to render their additional geometry in separate passes. */
public interface MutantMobModel<T extends LivingEntity> {
    void renderAddons(PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay, T entity);
}