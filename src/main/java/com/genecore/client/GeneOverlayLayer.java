package com.genecore.client;

import com.genecore.GeneCore;
import com.genecore.client.model.MutantMobModel;
import com.genecore.foundation.phenotype.ResolvedAppearance;
import com.genecore.foundation.phenotype.ResolvedAppearanceLayer;
import com.genecore.genecore.GeneticProfile;
import com.genecore.genecore.PhenotypeRuntime;
import com.genecore.registry.ModAttachments;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

/**
 * Consumes the resolved appearance layers (overlay/aura/skin) for any living entity. Layer order,
 * texture keys, colors and emissive/translucent flags are all supplied by the appearance resolver;
 * this class contains no per-gene branches.
 */
public class GeneOverlayLayer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
    /** Solid 64x64 white texture used to tint the whole model visibly for aura layers. */
    private static final ResourceLocation AURA = GeneCore.rl("textures/entity/gene_aura.png");

    public GeneOverlayLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, T entity, float limbSwing,
            float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (!entity.hasData(ModAttachments.GENETIC_PROFILE.get())) {
            return;
        }
        GeneticProfile profile = entity.getData(ModAttachments.GENETIC_PROFILE.get());
        if (profile.isEmpty()) {
            return;
        }
        ResolvedAppearance appearance = PhenotypeRuntime.of(entity, profile).appearance();
        if (appearance.isEmpty()) {
            return;
        }
        boolean speciesModel = this.getParentModel() instanceof MutantMobModel;
        String skinKey = appearance.skinTexture();
        // Species-specific skin is already selected by dedicated renderers; re-draw it only for generic ones.
        if (!speciesModel && skinKey != null) {
            ResourceLocation skin = ResourceLocation.tryParse(skinKey);
            if (skin != null) {
                VertexConsumer skinConsumer = buffer.getBuffer(RenderType.entityCutoutNoCull(TextureOverrides.entity(skin)));
                this.getParentModel().renderToBuffer(poseStack, skinConsumer, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
            }
        }
        for (ResolvedAppearanceLayer layer : appearance.layers()) {
            if (layer.isOverlay()) {
                renderOverlay(poseStack, buffer, packedLight, layer, speciesModel, skinKey != null);
            } else if (layer.isAura()) {
                renderAura(poseStack, buffer, packedLight, layer);
            }
        }
    }

    private void renderOverlay(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
            ResolvedAppearanceLayer layer, boolean speciesModel, boolean hasSkin) {
        ResourceLocation texture = ResourceLocation.tryParse(layer.textureKey());
        if (texture == null) {
            return;
        }
        ResourceLocation overlaid = TextureOverrides.overlay(texture);
        String part = layer.partKey();
        int light = layer.emissive() ? 0xF000F0 : packedLight;
        int color = 0xFFFFFFFF;
        if ("feather".equals(part)) {
            if (speciesModel || hasSkin) {
                return;
            }
            VertexConsumer consumer = buffer.getBuffer(RenderType.entityTranslucent(overlaid));
            this.getParentModel().renderToBuffer(poseStack, consumer, light, OverlayTexture.NO_OVERLAY, color);
            return;
        }
        if ("glow".equals(part)) {
            if (speciesModel) {
                return;
            }
            VertexConsumer consumer = buffer.getBuffer(RenderType.entityTranslucentEmissive(overlaid));
            this.getParentModel().renderToBuffer(poseStack, consumer, 0xF000F0, OverlayTexture.NO_OVERLAY, color);
            return;
        }
        if ("luminous".equals(part)) {
            VertexConsumer consumer = buffer.getBuffer(RenderType.entityTranslucentEmissive(overlaid));
            this.getParentModel().renderToBuffer(poseStack, consumer, 0xF000F0, OverlayTexture.NO_OVERLAY,
                    speciesModel ? 0x99FFFFFF : 0xFFFFFFFF);
            return;
        }
        RenderType type = layer.emissive() ? RenderType.entityTranslucentEmissive(overlaid)
                : layer.translucent() ? RenderType.entityTranslucent(overlaid)
                : RenderType.entityCutoutNoCull(overlaid);
        VertexConsumer consumer = buffer.getBuffer(type);
        this.getParentModel().renderToBuffer(poseStack, consumer, light, OverlayTexture.NO_OVERLAY, color);
    }

    private void renderAura(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
            ResolvedAppearanceLayer layer) {
        if (layer.tintArgb() == 0) {
            return;
        }
        VertexConsumer consumer = layer.emissive()
                ? buffer.getBuffer(RenderType.entityTranslucentEmissive(TextureOverrides.overlay(AURA)))
                : buffer.getBuffer(RenderType.entityTranslucent(TextureOverrides.overlay(AURA)));
        this.getParentModel().renderToBuffer(poseStack, consumer,
                layer.emissive() ? 0xF000F0 : packedLight, OverlayTexture.NO_OVERLAY, layer.tintArgb());
    }

    /** Adds the overlay layer to a living entity renderer (raw types are unavoidable here). */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void attach(net.minecraft.client.renderer.entity.EntityRenderer<?> renderer) {
        if (renderer instanceof LivingEntityRenderer livingRenderer) {
            livingRenderer.addLayer(new GeneOverlayLayer(livingRenderer));
        }
    }
}
