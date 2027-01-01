package com.genecore.client.renderer;

import com.genecore.client.TextureOverrides;
import com.genecore.client.model.MutantSheepModel;
import com.genecore.genecore.GrowthStage;
import com.genecore.genecore.MobAppearance;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.SheepFurModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.item.DyeColor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * Vanilla sheep wool layer (shearing, dye colour, jeb_ rainbow, invisibility outline) rebuilt for
 * {@link MutantSheepModel}. Crystal sheep already carry their amethyst wool in the Stage-2 base
 * skin and add real crystal clusters as geometry, so the vanilla white fleece shell is skipped for
 * them; armored sheep skip the fleece layer so their Stage-3 armor plates stay visible; normal
 * sheep keep the original behaviour unchanged.
 */
@OnlyIn(Dist.CLIENT)
public class MutantSheepFurLayer extends RenderLayer<Sheep, MutantSheepModel> {
    private static final ResourceLocation SHEEP_FUR_LOCATION = ResourceLocation.withDefaultNamespace("textures/entity/sheep/sheep_fur.png");
    private final SheepFurModel<Sheep> model;

    public MutantSheepFurLayer(RenderLayerParent<Sheep, MutantSheepModel> renderer, EntityModelSet modelSet) {
        super(renderer);
        this.model = new SheepFurModel<>(modelSet.bakeLayer(ModelLayers.SHEEP_FUR));
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, Sheep entity, float limbSwing,
            float limbSwingAmount, float partialTicks, float ageInTicks, float netHeadYaw, float headPitch) {
        if (entity.isSheared()) {
            return;
        }
        MobAppearance app = MobAppearance.of(entity);
        boolean frostVariant = com.genecore.genecore.MutantVariantEngine.variantOf(entity)
                == com.genecore.genecore.MutantVariant.FROST_CRYSTAL_SHEEP;
        if ((app.crystal() || app.armor() || frostVariant) && app.stage() == GrowthStage.ADULT) {
            // Stage 8: adult crystal sheep carry their own amethyst skin and adult armored sheep
            // show plates directly on the hide. Juveniles / adolescents keep the fleece shell;
            // their partial armor and crystal addons render in the later addon layer above it.
            return;
        }
        if (entity.isInvisible()) {
            Minecraft minecraft = Minecraft.getInstance();
            boolean glowing = minecraft.shouldEntityAppearGlowing(entity);
            if (glowing) {
                this.getParentModel().copyPropertiesTo(this.model);
                this.model.prepareMobModel(entity, limbSwing, limbSwingAmount, partialTicks);
                this.model.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
                VertexConsumer consumer = buffer.getBuffer(RenderType.outline(TextureOverrides.entity(SHEEP_FUR_LOCATION)));
                this.model.renderToBuffer(poseStack, consumer, packedLight,
                        LivingEntityRenderer.getOverlayCoords(entity, 0.0F), -16777216);
            }
        } else {
            int color;
            if (entity.hasCustomName() && "jeb_".equals(entity.getName().getString())) {
                int k = entity.tickCount / 25 + entity.getId();
                int l = DyeColor.values().length;
                int i1 = k % l;
                int j1 = (k + 1) % l;
                float f = ((float) (entity.tickCount % 25) + partialTicks) / 25.0F;
                int k1 = Sheep.getColor(DyeColor.byId(i1));
                int l1 = Sheep.getColor(DyeColor.byId(j1));
                color = FastColor.ARGB32.lerp(f, k1, l1);
            } else {
                color = Sheep.getColor(entity.getColor());
            }
            coloredCutoutModelCopyLayerRender(
                    this.getParentModel(),
                    this.model,
                    TextureOverrides.entity(SHEEP_FUR_LOCATION),
                    poseStack,
                    buffer,
                    packedLight,
                    entity,
                    limbSwing,
                    limbSwingAmount,
                    ageInTicks,
                    netHeadYaw,
                    headPitch,
                    partialTicks,
                    color);
        }
    }
}