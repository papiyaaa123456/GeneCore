package com.genecore.client;

import com.genecore.GeneCore;
import com.genecore.client.model.GeneAccessoryModel;
import com.genecore.client.model.MutantMobModel;
import com.genecore.entities.LumenWeaverEntity;
import com.genecore.genecore.MobAppearance;
import com.genecore.genecore.MutantVariant;
import com.genecore.genecore.MutantVariantEngine;
import com.genecore.registry.ModAttachments;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Sheep;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * Draws every appearance-changing gene as visible textured geometry on any living entity.
 *
 * <p>Dedicated chicken/cow/sheep mutant models already render the classic crystal/armor/feather/
 * spike/glow addons and the native variant parts, so those are skipped only when the species model
 * owns them. Every other trait (hide, thorn armor, frost armor, luminous, bioluminescence, claws,
 * fins, spideret, tail club, venom fangs) and all classic traits on other hosts are drawn here.
 * The layer is attached to every living renderer, which makes the same visuals appear in the
 * embryo editor preview without duplicating animal models.</p>
 */
@OnlyIn(Dist.CLIENT)
public class GeneAccessoryLayer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
    private static final ResourceLocation CRYSTAL = tex("gene_crystal.png");
    private static final ResourceLocation ARMOR = tex("gene_armor.png");
    private static final ResourceLocation THORN = tex("gene_thorn.png");
    private static final ResourceLocation FEATHER = tex("gene_feather.png");
    private static final ResourceLocation HIDE = tex("gene_hide.png");
    private static final ResourceLocation FROST = tex("gene_frost.png");
    private static final ResourceLocation SILK = tex("gene_silk.png");
    private static final ResourceLocation TAIL = tex("gene_tail.png");
    private static final ResourceLocation FANG = tex("gene_fang.png");
    private static final ResourceLocation CLAW = tex("gene_claw.png");
    private static final ResourceLocation FIN = tex("gene_fin.png");
    private static final ResourceLocation LUMINOUS = tex("gene_luminous.png");
    private static final ResourceLocation BIOLUM = tex("gene_biolum.png");
    private static final ResourceLocation GLOW = tex("gene_glow.png");
    private static final ResourceLocation VENOM = tex("gene_venom.png");

    private final GeneAccessoryModel model;

    public GeneAccessoryLayer(RenderLayerParent<T, M> parent, GeneAccessoryModel model) {
        super(parent);
        this.model = model;
    }

    private static ResourceLocation tex(String name) {
        return GeneCore.rl("textures/entity/" + name);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, T entity, float limbSwing,
            float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (!entity.hasData(ModAttachments.GENETIC_PROFILE.get())
                || entity.getData(ModAttachments.GENETIC_PROFILE.get()).isEmpty()) {
            return;
        }
        MobAppearance app = MobAppearance.of(entity);
        if (!app.hasAccessoryGeometry()) {
            return;
        }
        boolean speciesModel = this.getParentModel() instanceof MutantMobModel;
        // The lumen weaver's own model already owns its fangs, spinneret and eight legs; the
        // generic ground-level claw/venom parts would only appear as floating dots under it.
        boolean lumenWeaver = entity instanceof LumenWeaverEntity;
        MutantVariant variant = MutantVariantEngine.variantOf(entity);
        int alpha = app.stage().alphaByte();
        int white = tint(0xFFFFFF, alpha);
        // Per-host body anchor: the shared mesh was authored around y~6-12 model pixels, which is
        // buried inside the low-slung cow/sheep torso (top around y=2) and floats slightly above a
        // chicken's back (top around y=13). Lift/drop the non-ground parts so every trait actually
        // sits on the host's silhouette instead of staying hidden inside it.
        float bodyLift;
        if (entity instanceof Cow || entity instanceof Sheep) {
            bodyLift = -0.30F;
        } else if (entity instanceof Chicken) {
            bodyLift = 0.16F;
        } else {
            bodyLift = 0.0F;
        }

        // Fit the shared vanilla-proportioned mesh to the entity's hitbox and anchor its feet
        // (model y = 24 px) to the ground even when miniature/slender scaling is active.
        float widthScale = clamp(entity.getBbWidth() / 0.65F, 0.55F, 1.35F);
        float heightScale = clamp(entity.getBbHeight() / 1.5F, 0.55F, 1.35F);
        poseStack.pushPose();
        poseStack.translate(0.0F, 1.5F * (1.0F - heightScale), 0.0F);
        poseStack.scale(widthScale, heightScale, widthScale);
        try {
            poseStack.pushPose();
            poseStack.translate(0.0F, bodyLift, 0.0F);
            try {
                if (app.crystal() && !speciesModel) {
                    draw(poseStack, buffer, packedLight, CRYSTAL, this.model.crystal,
                            tint(app.crystalPrimary(), alpha), false, false);
                }
                if (app.armor() && !speciesModel) {
                    draw(poseStack, buffer, packedLight, ARMOR, this.model.armor, white, false, false);
                }
                if (app.spike() && !speciesModel) {
                    int spikeColor = app.toxicSpines() ? tint(0xFF86EFAC, alpha) : white;
                    draw(poseStack, buffer, packedLight, FANG, this.model.spikes, spikeColor, false, false);
                }
                if (app.feather() && !speciesModel) {
                    draw(poseStack, buffer, packedLight, FEATHER, this.model.feathers, white, false, false);
                }
                if (app.hide()) {
                    draw(poseStack, buffer, packedLight, HIDE, this.model.hide, white, false, false);
                }
                if (app.thorn() && variant != MutantVariant.THORN_COW) {
                    draw(poseStack, buffer, packedLight, THORN, this.model.thorn,
                            tint(0xFFA855F7, alpha), false, false);
                }
                if (app.frost() && variant != MutantVariant.FROST_CRYSTAL_SHEEP) {
                    draw(poseStack, buffer, packedLight, FROST, this.model.frost,
                            tint(app.crystalPrimary(), alpha), false, false);
                }
                if (app.luminous() && variant != MutantVariant.LUMINOUS_CHICKEN) {
                    draw(poseStack, buffer, LightTexture.FULL_BRIGHT, LUMINOUS, this.model.luminous,
                            white, true, false);
                }
                if (app.bioluminescence()) {
                    draw(poseStack, buffer, LightTexture.FULL_BRIGHT, BIOLUM, this.model.biolum,
                            tint(0xFF9FF7E8, alpha), true, false);
                }
                if (app.glow()) {
                    draw(poseStack, buffer, LightTexture.FULL_BRIGHT, GLOW, this.model.glow,
                            tint(app.glowColor(), alpha), true, false);
                }
                if (app.fins()) {
                    draw(poseStack, buffer, packedLight, FIN, this.model.fins,
                            tint(0xFF7DD3FC, Math.max(alpha, 180)), false, true);
                }
                if (app.silk() && !lumenWeaver) {
                    draw(poseStack, buffer, packedLight, SILK, this.model.silk,
                            tint(0xFFB5F5EC, alpha), false, false);
                }
                if (app.tailClub()) {
                    draw(poseStack, buffer, packedLight, TAIL, this.model.tail, white, false, false);
                }
                if (app.venomFangs() && !lumenWeaver) {
                    draw(poseStack, buffer, packedLight, FANG, this.model.fangs,
                            tint(0xFFE9D5FF, alpha), false, false);
                    draw(poseStack, buffer, LightTexture.FULL_BRIGHT, VENOM, this.model.venomDrops,
                            white, true, false);
                }
            } finally {
                poseStack.popPose();
            }
            // Ground-level talons stay anchored to the feet rather than following the body lift.
            if (app.claws() && !lumenWeaver) {
                draw(poseStack, buffer, packedLight, CLAW, this.model.claws,
                        tint(0xFFD6F3FF, alpha), false, false);
            }
        } finally {
            poseStack.popPose();
        }
    }

    private static void draw(PoseStack poseStack, MultiBufferSource buffer, int light,
            ResourceLocation texture, ModelPart part, int color, boolean emissive, boolean translucent) {
        if (part == null) {
            return;
        }
        texture = TextureOverrides.overlay(texture);
        RenderType type = emissive
                ? RenderType.entityTranslucentEmissive(texture)
                : translucent ? RenderType.entityTranslucent(texture) : RenderType.entityCutoutNoCull(texture);
        VertexConsumer consumer = buffer.getBuffer(type);
        part.render(poseStack, consumer, light, OverlayTexture.NO_OVERLAY, color);
    }

    private static int tint(int rgb, int alpha) {
        return ((Math.max(0, Math.min(255, alpha)) & 0xFF) << 24) | (rgb & 0xFFFFFF);
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    /** Adds the accessory geometry layer to a living entity renderer. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void attach(EntityRenderer<?> renderer, GeneAccessoryModel model) {
        if (renderer instanceof LivingEntityRenderer livingRenderer) {
            livingRenderer.addLayer(new GeneAccessoryLayer(livingRenderer, model));
        }
    }
}
