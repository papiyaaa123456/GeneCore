package com.genecore.client;

import com.genecore.client.model.GeneAccessoryModel;
import com.genecore.client.model.MutantMobModel;
import com.genecore.entities.LumenWeaverEntity;
import com.genecore.foundation.phenotype.ResolvedAppearance;
import com.genecore.foundation.phenotype.ResolvedAppearanceLayer;
import com.genecore.genecore.GeneticProfile;
import com.genecore.genecore.GrowthStage;
import com.genecore.genecore.MobAppearance;
import com.genecore.genecore.MutantVariant;
import com.genecore.genecore.MutantVariantEngine;
import com.genecore.genecore.PhenotypeRuntime;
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
 * Generic accessory renderer. It iterates resolved appearance layers and maps adapter-neutral part
 * keys to the shared accessory model; there are no gene-id conditions or texture decisions here.
 */
@OnlyIn(Dist.CLIENT)
public class GeneAccessoryLayer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
    private final GeneAccessoryModel model;

    public GeneAccessoryLayer(RenderLayerParent<T, M> parent, GeneAccessoryModel model) {
        super(parent);
        this.model = model;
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
        boolean hasAccessory = appearance.layers().stream().anyMatch(ResolvedAppearanceLayer::isAccessory);
        if (!hasAccessory) {
            return;
        }
        MobAppearance app = MobAppearance.from(entity, profile);
        boolean speciesModel = this.getParentModel() instanceof MutantMobModel;
        // The lumen weaver's own model already owns its fangs, spinneret and eight legs.
        boolean lumenWeaver = entity instanceof LumenWeaverEntity;
        MutantVariant variant = MutantVariantEngine.variantOf(entity);
        int alpha = app.stage().alphaByte();
        float bodyLift = entity instanceof Cow || entity instanceof Sheep ? -0.30F
                : entity instanceof Chicken ? 0.16F : 0.0F;
        float widthScale = clamp(entity.getBbWidth() / 0.65F, 0.55F, 1.35F);
        float heightScale = clamp(entity.getBbHeight() / 1.5F, 0.55F, 1.35F);
        poseStack.pushPose();
        poseStack.translate(0.0F, 1.5F * (1.0F - heightScale), 0.0F);
        poseStack.scale(widthScale, heightScale, widthScale);
        try {
            poseStack.pushPose();
            poseStack.translate(0.0F, bodyLift, 0.0F);
            try {
                for (ResolvedAppearanceLayer layer : appearance.layers()) {
                    if (!layer.isAccessory() || "claws".equals(layer.partKey())) {
                        continue;
                    }
                    if (shouldSkip(layer.partKey(), speciesModel, lumenWeaver, variant)) {
                        continue;
                    }
                    ModelPart part = partFor(layer.partKey());
                    ResourceLocation texture = ResourceLocation.tryParse(layer.textureKey());
                    if (part == null || texture == null) {
                        continue;
                    }
                    int layerAlpha = "fins".equals(layer.partKey()) ? Math.max(alpha, 180) : alpha;
                    int color = tint(layer.tintArgb(), layerAlpha);
                    boolean translucent = layer.translucent() || "fins".equals(layer.partKey());
                    draw(poseStack, buffer, layer.emissive() ? LightTexture.FULL_BRIGHT : packedLight,
                            texture, part, color, layer.emissive(), translucent);
                }
            } finally {
                poseStack.popPose();
            }
            // Ground-level talons stay anchored to the feet rather than following the body lift.
            if (!lumenWeaver) {
                for (ResolvedAppearanceLayer layer : appearance.layers()) {
                    if (!layer.isAccessory() || !"claws".equals(layer.partKey())) {
                        continue;
                    }
                    ResourceLocation texture = ResourceLocation.tryParse(layer.textureKey());
                    if (texture != null) {
                        draw(poseStack, buffer, packedLight, texture, this.model.claws,
                                tint(layer.tintArgb(), alpha), layer.emissive(), layer.translucent());
                    }
                }
            }
        } finally {
            poseStack.popPose();
        }
    }

    private boolean shouldSkip(String partKey, boolean speciesModel, boolean lumenWeaver, MutantVariant variant) {
        if (speciesModel && ("crystal".equals(partKey) || "armor".equals(partKey) || "spikes".equals(partKey)
                || "feathers".equals(partKey))) {
            return true;
        }
        if ("thorn".equals(partKey) && variant == MutantVariant.THORN_COW) {
            return true;
        }
        if ("frost".equals(partKey) && variant == MutantVariant.FROST_CRYSTAL_SHEEP) {
            return true;
        }
        if ("luminous".equals(partKey) && variant == MutantVariant.LUMINOUS_CHICKEN) {
            return true;
        }
        return lumenWeaver && ("silk".equals(partKey) || "fangs".equals(partKey) || "venomDrops".equals(partKey));
    }

    private ModelPart partFor(String partKey) {
        return switch (partKey) {
            case "crystal" -> this.model.crystal;
            case "armor" -> this.model.armor;
            case "spikes" -> this.model.spikes;
            case "feathers" -> this.model.feathers;
            case "hide" -> this.model.hide;
            case "thorn" -> this.model.thorn;
            case "frost" -> this.model.frost;
            case "luminous" -> this.model.luminous;
            case "biolum" -> this.model.biolum;
            case "glow" -> this.model.glow;
            case "fins" -> this.model.fins;
            case "silk" -> this.model.silk;
            case "tail" -> this.model.tail;
            case "fangs" -> this.model.fangs;
            case "venomDrops" -> this.model.venomDrops;
            case "claws" -> this.model.claws;
            default -> null;
        };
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

    private static int tint(int argb, int alpha) {
        return ((Math.max(0, Math.min(255, alpha)) & 0xFF) << 24) | (argb & 0xFFFFFF);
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
