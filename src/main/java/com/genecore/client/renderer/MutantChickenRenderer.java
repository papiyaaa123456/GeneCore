package com.genecore.client.renderer;

import com.genecore.client.CreatureTextures;
import com.genecore.client.TextureOverrides;
import com.genecore.client.model.MutantChickenModel;
import com.genecore.genecore.GrowthStage;
import com.genecore.genecore.MobAppearance;
import com.genecore.registry.ModAttachments;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.animal.Chicken;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class MutantChickenRenderer extends MobRenderer<Chicken, MutantChickenModel> {
    private static final ResourceLocation CHICKEN_LOCATION = ResourceLocation.withDefaultNamespace("textures/entity/chicken.png");

    public MutantChickenRenderer(EntityRendererProvider.Context context) {
        super(context, new MutantChickenModel(context.bakeLayer(MutantChickenModel.LAYER)), 0.3F);
        this.addLayer(new MutantAddonLayer<>(this));
    }

    @Override
    public ResourceLocation getTextureLocation(Chicken entity) {
        // Stage 13: a real luminous chicken (luminous active gene) uses its own skin.
        if (com.genecore.genecore.MutantVariantEngine.variantOf(entity) == com.genecore.genecore.MutantVariant.LUMINOUS_CHICKEN) {
            return TextureOverrides.entity(CreatureTextures.LUMINOUS_CHICKEN);
        }
        MobAppearance app = MobAppearance.of(entity);
        if (app.crystal() && app.stage() == GrowthStage.ADULT) {
            // Stage 8: the full crystal skin appears only in adulthood; younger stages keep the
            // base/legacy skin and grow crystal geometry addons progressively.
            return TextureOverrides.entity(CreatureTextures.CRYSTAL_CHICKEN);
        }
        if (entity.hasData(ModAttachments.GENETIC_PROFILE.get())) {
            ResourceLocation legacy = CreatureTextures.skinFor(entity, entity.getData(ModAttachments.GENETIC_PROFILE.get()));
            if (legacy != null) {
                return TextureOverrides.entity(legacy);
            }
        }
        return TextureOverrides.entity(CHICKEN_LOCATION);
    }

    @Override
    protected float getBob(Chicken entity, float partialTicks) {
        float flap = Mth.lerp(partialTicks, entity.oFlap, entity.flap);
        float flapSpeed = Mth.lerp(partialTicks, entity.oFlapSpeed, entity.flapSpeed);
        return (Mth.sin(flap) + 1.0F) * flapSpeed;
    }

    @Override
    protected void scale(Chicken entity, PoseStack poseStack, float partialTick) {
        float baby = entity.isBaby() ? 0.5F : 1.0F;
        MobAppearance app = MobAppearance.of(entity);
        poseStack.scale(baby * app.scaleX(), baby * app.scaleY(), baby * app.scaleZ());
    }

    @Override
    protected float getShadowRadius(Chicken entity) {
        return super.getShadowRadius(entity) * MobAppearance.of(entity).maxScale();
    }
}