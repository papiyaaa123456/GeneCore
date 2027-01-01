package com.genecore.client.renderer;

import com.genecore.client.CreatureTextures;
import com.genecore.client.TextureOverrides;
import com.genecore.client.model.MutantSheepModel;
import com.genecore.genecore.GrowthStage;
import com.genecore.genecore.MobAppearance;
import com.genecore.registry.ModAttachments;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.animal.Sheep;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class MutantSheepRenderer extends MobRenderer<Sheep, MutantSheepModel> {
    private static final ResourceLocation SHEEP_LOCATION = ResourceLocation.withDefaultNamespace("textures/entity/sheep/sheep.png");

    public MutantSheepRenderer(EntityRendererProvider.Context context) {
        super(context, new MutantSheepModel(context.bakeLayer(MutantSheepModel.LAYER)), 0.7F);
        this.addLayer(new MutantSheepFurLayer(this, context.getModelSet()));
        this.addLayer(new MutantAddonLayer<>(this));
    }

    @Override
    public ResourceLocation getTextureLocation(Sheep entity) {
        // Stage 13: a real frost crystal sheep (frost_adaptation or crystal active gene) uses its own skin.
        if (com.genecore.genecore.MutantVariantEngine.variantOf(entity) == com.genecore.genecore.MutantVariant.FROST_CRYSTAL_SHEEP) {
            return TextureOverrides.entity(entity.isSheared() ? SHEEP_LOCATION : CreatureTextures.FROST_CRYSTAL_SHEEP);
        }
        MobAppearance app = MobAppearance.of(entity);
        if (app.crystal() && app.stage() == GrowthStage.ADULT) {
            // Stage 8: full crystal wool skin appears in adulthood; younger stages grow addons.
            return TextureOverrides.entity(entity.isSheared() ? SHEEP_LOCATION : CreatureTextures.CRYSTAL_SHEEP);
        }
        if (entity.hasData(ModAttachments.GENETIC_PROFILE.get())) {
            ResourceLocation legacy = CreatureTextures.skinFor(entity, entity.getData(ModAttachments.GENETIC_PROFILE.get()));
            if (legacy != null) {
                return TextureOverrides.entity(legacy);
            }
        }
        return TextureOverrides.entity(SHEEP_LOCATION);
    }

    @Override
    protected void scale(Sheep entity, PoseStack poseStack, float partialTick) {
        float baby = entity.isBaby() ? 0.5F : 1.0F;
        MobAppearance app = MobAppearance.of(entity);
        poseStack.scale(baby * app.scaleX(), baby * app.scaleY(), baby * app.scaleZ());
    }

    @Override
    protected float getShadowRadius(Sheep entity) {
        return super.getShadowRadius(entity) * MobAppearance.of(entity).maxScale();
    }
}