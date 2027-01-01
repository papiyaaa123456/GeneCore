package com.genecore.client;

import com.genecore.GeneCore;
import com.genecore.client.model.MutantMobModel;
import com.genecore.genecore.GeneCatalog;
import com.genecore.genecore.GeneticProfile;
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
 * Renders genetic skin and glow overlays on any living entity by re-drawing its own model with
 * translucent textures: feather coat, bioluminescent/glow film, luminous patches and glassy
 * translucent skin. Works for every mob, including species without a dedicated mutant model and
 * the embryo editor's entity preview.
 */
public class GeneOverlayLayer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
    private static final ResourceLocation FEATHER = GeneCore.rl("textures/entity/feather_overlay.png");
    private static final ResourceLocation GLOW = GeneCore.rl("textures/entity/glow_overlay.png");
    private static final ResourceLocation LUMINOUS = GeneCore.rl("textures/entity/luminous_overlay.png");
    private static final ResourceLocation TRANSLUCENT = GeneCore.rl("textures/entity/gene_translucent.png");
    /** Solid 64x64 white texture used to tint the whole model visibly for every appearance gene. */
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
        boolean speciesModel = this.getParentModel() instanceof MutantMobModel;
        // Species-specific skin (feathered sheep, prism chicken, plumed cow, mutant sheep) is
        // already selected by the dedicated renderer; only re-draw it for generic renderers.
        ResourceLocation skin = CreatureTextures.skinFor(entity, profile);
        if (!speciesModel && skin != null) {
            VertexConsumer skinConsumer = buffer.getBuffer(RenderType.entityCutoutNoCull(TextureOverrides.entity(skin)));
            this.getParentModel().renderToBuffer(poseStack, skinConsumer, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        }
        if (!speciesModel && skin == null && profile.isAppearanceActive(GeneCatalog.CHICKEN_FEATHER)) {
            VertexConsumer consumer = buffer.getBuffer(RenderType.entityTranslucent(TextureOverrides.overlay(FEATHER)));
            this.getParentModel().renderToBuffer(poseStack, consumer, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        }
        if (!speciesModel && (profile.isAppearanceActive(GeneCatalog.GLOW)
                || profile.isAppearanceActive(GeneCatalog.BIOLUMINESCENCE))) {
            VertexConsumer consumer = buffer.getBuffer(RenderType.entityTranslucentEmissive(TextureOverrides.overlay(GLOW)));
            this.getParentModel().renderToBuffer(poseStack, consumer, 0xF000F0, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        }
        if (profile.isAppearanceActive(GeneCatalog.LUMINOUS)) {
            VertexConsumer consumer = buffer.getBuffer(RenderType.entityTranslucentEmissive(TextureOverrides.overlay(LUMINOUS)));
            this.getParentModel().renderToBuffer(poseStack, consumer, 0xF000F0, OverlayTexture.NO_OVERLAY,
                    speciesModel ? 0x99FFFFFF : 0xFFFFFFFF);
        }
        if (profile.isAppearanceActive(GeneCatalog.TRANSLUCENT_SKIN)) {
            VertexConsumer consumer = buffer.getBuffer(RenderType.entityTranslucent(TextureOverrides.overlay(TRANSLUCENT)));
            this.getParentModel().renderToBuffer(poseStack, consumer, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        }
        // Full-model gene aura: every appearance gene remains clearly visible on every host model
        // (including dedicated mutant models whose geometry may hide the shared accessory mesh).
        aura(poseStack, buffer, packedLight, profile, GeneCatalog.CRYSTAL, 0x5538BDF8, true);
        aura(poseStack, buffer, packedLight, profile, GeneCatalog.ARMOR, 0x5594A3B8, false);
        aura(poseStack, buffer, packedLight, profile, GeneCatalog.CHICKEN_FEATHER, 0x60F2E8D0, false);
        aura(poseStack, buffer, packedLight, profile, GeneCatalog.COW_HIDE, 0x607A4F2A, false);
        aura(poseStack, buffer, packedLight, profile, GeneCatalog.SPIKE, 0x55E7D8B8, false);
        aura(poseStack, buffer, packedLight, profile, GeneCatalog.TOXIC_SPINES, 0x6086EFAC, true);
        aura(poseStack, buffer, packedLight, profile, GeneCatalog.GLOW, 0x60B8F5FF, true);
        aura(poseStack, buffer, packedLight, profile, GeneCatalog.BIOLUMINESCENCE, 0x604FE3C1, true);
        aura(poseStack, buffer, packedLight, profile, GeneCatalog.LUMINOUS, 0x709DFF57, true);
        aura(poseStack, buffer, packedLight, profile, GeneCatalog.THORN_ARMOR, 0x60C084FC, false);
        aura(poseStack, buffer, packedLight, profile, GeneCatalog.FROST_ADAPTATION, 0x70BAE6FD, true);
        aura(poseStack, buffer, packedLight, profile, GeneCatalog.CLIMBING_CLAWS, 0x557DD3FC, false);
        aura(poseStack, buffer, packedLight, profile, GeneCatalog.AQUATIC_ADAPTATION, 0x607DD3FC, false);
        aura(poseStack, buffer, packedLight, profile, GeneCatalog.TRANSLUCENT_SKIN, 0x45BFE9F5, true);
        aura(poseStack, buffer, packedLight, profile, GeneCatalog.SILK_SPINNERET, 0x555EEAD4, false);
        aura(poseStack, buffer, packedLight, profile, GeneCatalog.TAIL_CLUB, 0x6078716C, false);
        aura(poseStack, buffer, packedLight, profile, GeneCatalog.VENOM_FANG, 0x557C3AED, true);
    }

    private void aura(PoseStack poseStack, MultiBufferSource buffer, int packedLight, GeneticProfile profile,
            String geneId, int argb, boolean emissive) {
        if (!profile.isAppearanceActive(geneId)) {
            return;
        }
        VertexConsumer consumer = emissive
                ? buffer.getBuffer(RenderType.entityTranslucentEmissive(TextureOverrides.overlay(AURA)))
                : buffer.getBuffer(RenderType.entityTranslucent(TextureOverrides.overlay(AURA)));
        this.getParentModel().renderToBuffer(poseStack, consumer, emissive ? 0xF000F0 : packedLight,
                OverlayTexture.NO_OVERLAY, argb);
    }

    /** Adds the overlay layer to a living entity renderer (raw types are unavoidable here). */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void attach(net.minecraft.client.renderer.entity.EntityRenderer<?> renderer) {
        if (renderer instanceof LivingEntityRenderer livingRenderer) {
            livingRenderer.addLayer(new GeneOverlayLayer(livingRenderer));
        }
    }
}
