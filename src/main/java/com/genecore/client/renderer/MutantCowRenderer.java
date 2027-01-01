package com.genecore.client.renderer;

import com.genecore.client.CreatureTextures;
import com.genecore.client.TextureOverrides;
import com.genecore.client.model.MutantCowModel;
import com.genecore.genecore.GrowthStage;
import com.genecore.genecore.MobAppearance;
import com.genecore.registry.ModAttachments;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.animal.Cow;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class MutantCowRenderer extends MobRenderer<Cow, MutantCowModel> {
    private static final ResourceLocation COW_LOCATION = ResourceLocation.withDefaultNamespace("textures/entity/cow/cow.png");

    public MutantCowRenderer(EntityRendererProvider.Context context) {
        super(context, new MutantCowModel(context.bakeLayer(MutantCowModel.LAYER)), 0.7F);
        this.addLayer(new MutantAddonLayer<>(this));
    }

    @Override
    public ResourceLocation getTextureLocation(Cow entity) {
        // Stage 13: a real thorn cow variant (thorn_armor or armor active gene) uses its own skin.
        if (com.genecore.genecore.MutantVariantEngine.variantOf(entity) == com.genecore.genecore.MutantVariant.THORN_COW) {
            return TextureOverrides.entity(CreatureTextures.THORN_COW);
        }
        MobAppearance app = MobAppearance.of(entity);
        if (app.armor() && app.stage() == GrowthStage.ADULT) {
            // Stage 8: full armored skin appears in adulthood; younger stages grow armor geometry.
            return TextureOverrides.entity(CreatureTextures.ARMORED_COW);
        }
        if (!app.crystal() && entity.hasData(ModAttachments.GENETIC_PROFILE.get())) {
            ResourceLocation legacy = CreatureTextures.skinFor(entity, entity.getData(ModAttachments.GENETIC_PROFILE.get()));
            if (legacy != null) {
                return TextureOverrides.entity(legacy);
            }
        }
        return TextureOverrides.entity(COW_LOCATION);
    }

    @Override
    protected void scale(Cow entity, PoseStack poseStack, float partialTick) {
        float baby = entity.isBaby() ? 0.5F : 1.0F;
        MobAppearance app = MobAppearance.of(entity);
        poseStack.scale(baby * app.scaleX(), baby * app.scaleY(), baby * app.scaleZ());
    }

    @Override
    protected float getShadowRadius(Cow entity) {
        return super.getShadowRadius(entity) * MobAppearance.of(entity).maxScale();
    }
}