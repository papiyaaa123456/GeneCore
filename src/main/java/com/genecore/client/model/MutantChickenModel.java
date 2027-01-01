package com.genecore.client.model;

import com.genecore.client.TextureOverrides;

import java.util.ArrayList;
import java.util.List;

import com.genecore.GeneCore;
import com.genecore.genecore.GrowthStage;
import com.genecore.genecore.MobAppearance;
import com.genecore.genecore.MutantVariant;
import com.genecore.genecore.MutantVariantEngine;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.model.ChickenModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.animal.Chicken;

/**
 * Vanilla chicken model extended with real crystal geometry: ice crystal comb, back cluster,
 * tail/wing shards, feather quills and an emissive eye/crystal overlay. The base parts are copied
 * verbatim from {@link ChickenModel} so idle, walking, wing flap, head rotation and baby scaling
 * stay identical to vanilla; all added parts are children of the animated vanilla parts.
 */
public class MutantChickenModel extends ChickenModel<Chicken> implements MutantMobModel<Chicken> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(GeneCore.rl("mutant_chicken"), "main");
    private static final ResourceLocation PARTS_TEXTURE = GeneCore.rl("textures/entity/crystal_chicken_parts.png");
    private static final ResourceLocation GLOW_TEXTURE = GeneCore.rl("textures/entity/crystal_chicken_glow.png");
    /** Stage 13 luminous chicken feather patches are emissive and UV-mapped into its 64x32 texture. */
    private static final ResourceLocation LUMINOUS_TEXTURE = GeneCore.rl("textures/entity/luminous_chicken.png");

    private final List<ModelPart> baseParts;
    private final List<ModelPart> crystalCrest;
    private final List<ModelPart> crystalBack;
    private final List<ModelPart> crystalAccent;
    private final List<ModelPart> featherBody;
    private final List<ModelPart> featherWings;
    private final List<ModelPart> armorParts;
    private final List<ModelPart> spikeParts;
    private final List<ModelPart> eyeGlowParts;
    private final List<ModelPart> crystalGlowParts;
    private final List<ModelPart> luminousParts;
    private final List<ModelPart> allAddons = new ArrayList<>();

    public MutantChickenModel(ModelPart root) {
        super(root);
        ModelPart head = root.getChild("head");
        ModelPart body = root.getChild("body");
        ModelPart rightWing = root.getChild("right_wing");
        ModelPart leftWing = root.getChild("left_wing");
        this.baseParts = List.of(head, root.getChild("beak"), root.getChild("red_thing"), body,
                root.getChild("right_leg"), root.getChild("left_leg"), rightWing, leftWing);

        this.crystalCrest = List.of(head.getChild("crystal_crest"));
        this.crystalBack = List.of(body.getChild("crystal_back"));
        this.crystalAccent = List.of(body.getChild("crystal_tail"),
                rightWing.getChild("crystal_wing_shards"), leftWing.getChild("crystal_wing_shards"));
        this.featherBody = List.of(body.getChild("feather_plumes"));
        this.featherWings = List.of(rightWing.getChild("wing_feathers"), leftWing.getChild("wing_feathers"));
        this.armorParts = List.of(body.getChild("armor_back"));
        this.spikeParts = List.of(body.getChild("bone_spikes"));
        this.eyeGlowParts = List.of(head.getChild("eye_glow"));
        this.crystalGlowParts = List.of(head.getChild("crystal_core"), body.getChild("crystal_back_core"));
        this.luminousParts = List.of(head.getChild("luminous_crest"), body.getChild("luminous_feathers"),
                rightWing.getChild("luminous_wing_patch"), leftWing.getChild("luminous_wing_patch"));
        this.allAddons.addAll(this.crystalCrest);
        this.allAddons.addAll(this.crystalBack);
        this.allAddons.addAll(this.crystalAccent);
        this.allAddons.addAll(this.featherBody);
        this.allAddons.addAll(this.featherWings);
        this.allAddons.addAll(this.armorParts);
        this.allAddons.addAll(this.spikeParts);
        this.allAddons.addAll(this.eyeGlowParts);
        this.allAddons.addAll(this.crystalGlowParts);
        this.allAddons.addAll(this.luminousParts);
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // ---- vanilla chicken geometry (exact copy of ChickenModel#createBodyLayer, 64x32 UV) ----
        PartDefinition head = root.addOrReplaceChild("head",
                CubeListBuilder.create().texOffs(0, 0).addBox(-2.0F, -6.0F, -2.0F, 4.0F, 6.0F, 3.0F),
                PartPose.offset(0.0F, 15.0F, -4.0F));
        root.addOrReplaceChild("beak",
                CubeListBuilder.create().texOffs(14, 0).addBox(-2.0F, -4.0F, -4.0F, 4.0F, 2.0F, 2.0F),
                PartPose.offset(0.0F, 15.0F, -4.0F));
        root.addOrReplaceChild("red_thing",
                CubeListBuilder.create().texOffs(14, 4).addBox(-1.0F, -2.0F, -3.0F, 2.0F, 2.0F, 2.0F),
                PartPose.offset(0.0F, 15.0F, -4.0F));
        PartDefinition body = root.addOrReplaceChild("body",
                CubeListBuilder.create().texOffs(0, 9).addBox(-3.0F, -4.0F, -3.0F, 6.0F, 8.0F, 6.0F),
                PartPose.offsetAndRotation(0.0F, 16.0F, 0.0F, (float) (Math.PI / 2), 0.0F, 0.0F));
        CubeListBuilder legs = CubeListBuilder.create().texOffs(26, 0).addBox(-1.0F, 0.0F, -3.0F, 3.0F, 5.0F, 3.0F);
        root.addOrReplaceChild("right_leg", legs, PartPose.offset(-2.0F, 19.0F, 1.0F));
        root.addOrReplaceChild("left_leg", legs, PartPose.offset(1.0F, 19.0F, 1.0F));
        PartDefinition rightWing = root.addOrReplaceChild("right_wing",
                CubeListBuilder.create().texOffs(24, 13).addBox(0.0F, 0.0F, -3.0F, 1.0F, 4.0F, 6.0F),
                PartPose.offset(-4.0F, 13.0F, 0.0F));
        PartDefinition leftWing = root.addOrReplaceChild("left_wing",
                CubeListBuilder.create().texOffs(24, 13).addBox(-1.0F, 0.0F, -3.0F, 1.0F, 4.0F, 6.0F),
                PartPose.offset(4.0F, 13.0F, 0.0F));

        // ---- stage 2 addon geometry; UV tiles live in crystal_chicken_parts.png (64x32) ----
        // Tile A (0,0 16x16): primary crystal; tile B (16,0 16x16): accent crystal; tile C (32,0): feathers.
        head.addOrReplaceChild("crystal_crest", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-1.0F, -10.5F, -1.4F, 2.0F, 4.5F, 2.0F)
                        .texOffs(0, 0).addBox(-2.6F, -8.8F, -1.0F, 1.5F, 2.6F, 1.5F)
                        .texOffs(0, 0).addBox(1.1F, -8.2F, -1.7F, 1.5F, 2.0F, 1.5F)
                        .texOffs(0, 0).addBox(-0.6F, -7.4F, 0.0F, 1.2F, 1.6F, 1.4F)
                        .texOffs(0, 0).addBox(-0.7F, -8.6F, -2.3F, 1.4F, 2.2F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("crystal_core", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-1.06F, -10.45F, -1.46F, 2.12F, 4.35F, 2.12F)
                        .texOffs(0, 0).addBox(-2.66F, -8.75F, -1.05F, 1.62F, 2.4F, 1.6F)
                        .texOffs(0, 0).addBox(1.04F, -8.15F, -1.75F, 1.62F, 1.85F, 1.6F),
                PartPose.ZERO);
        head.addOrReplaceChild("eye_glow", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-2.16F, -4.5F, -1.75F, 0.16F, 1.4F, 1.2F)
                        .texOffs(0, 0).addBox(2.0F, -4.5F, -1.75F, 0.16F, 1.4F, 1.2F)
                        .texOffs(0, 0).addBox(-1.85F, -4.4F, -2.16F, 0.75F, 1.3F, 0.16F)
                        .texOffs(0, 0).addBox(1.1F, -4.4F, -2.16F, 0.75F, 1.3F, 0.16F),
                PartPose.ZERO);

        body.addOrReplaceChild("crystal_back", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-1.1F, -1.1F, 2.8F, 2.2F, 2.2F, 3.4F)
                        .texOffs(0, 0).addBox(-2.7F, -0.9F, 2.8F, 1.3F, 1.5F, 2.2F)
                        .texOffs(0, 0).addBox(1.4F, -0.8F, 2.8F, 1.3F, 1.6F, 2.5F)
                        .texOffs(0, 0).addBox(-0.6F, 1.3F, 2.9F, 1.2F, 1.2F, 1.9F),
                PartPose.ZERO);
        body.addOrReplaceChild("crystal_back_core", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-1.16F, -1.16F, 2.86F, 2.32F, 2.32F, 3.3F)
                        .texOffs(0, 0).addBox(-2.76F, -0.96F, 3.1F, 1.44F, 1.62F, 2.05F),
                PartPose.ZERO);
        body.addOrReplaceChild("crystal_tail", CubeListBuilder.create()
                        .texOffs(16, 0).addBox(-1.0F, 4.1F, 0.8F, 2.0F, 2.2F, 1.5F)
                        .texOffs(16, 0).addBox(-0.4F, 4.3F, -1.1F, 0.9F, 1.6F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("feather_plumes", CubeListBuilder.create()
                        .texOffs(32, 0).addBox(-1.9F, 3.3F, 1.4F, 1.2F, 2.8F, 0.8F)
                        .texOffs(32, 0).addBox(0.7F, 3.3F, 1.4F, 1.2F, 2.8F, 0.8F)
                        .texOffs(32, 0).addBox(-0.6F, 3.6F, 0.3F, 1.2F, 2.5F, 0.8F),
                PartPose.ZERO);
        // Stage 3: independent armor (metal tile 48,0) and bone spike (tile 0,16) groups.
        body.addOrReplaceChild("armor_back", CubeListBuilder.create()
                        .texOffs(48, 0).addBox(-2.6F, -2.4F, 2.7F, 5.2F, 1.8F, 1.2F)
                        .texOffs(48, 0).addBox(-2.3F, 0.0F, 2.7F, 4.6F, 1.6F, 1.1F)
                        .texOffs(48, 0).addBox(-1.8F, 2.0F, 2.7F, 3.6F, 1.2F, 1.0F)
                        .texOffs(48, 0).addBox(-3.6F, -2.0F, -1.4F, 0.8F, 2.0F, 3.0F)
                        .texOffs(48, 0).addBox(2.8F, -2.0F, -1.4F, 0.8F, 2.0F, 3.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("bone_spikes", CubeListBuilder.create()
                        .texOffs(0, 16).addBox(-0.7F, -2.8F, 2.9F, 1.4F, 1.2F, 1.5F)
                        .texOffs(0, 16).addBox(-0.6F, 1.4F, 2.9F, 1.2F, 1.1F, 1.5F)
                        .texOffs(0, 16).addBox(-0.5F, 2.7F, 2.8F, 1.0F, 1.0F, 1.4F),
                PartPose.ZERO);

        rightWing.addOrReplaceChild("crystal_wing_shards", CubeListBuilder.create()
                        .texOffs(16, 0).addBox(-0.2F, 3.0F, 1.4F, 1.4F, 2.2F, 1.2F)
                        .texOffs(16, 0).addBox(-0.1F, 1.1F, 2.9F, 1.2F, 1.6F, 1.6F),
                PartPose.ZERO);
        rightWing.addOrReplaceChild("wing_feathers", CubeListBuilder.create()
                        .texOffs(32, 0).addBox(-0.1F, 0.5F, 2.5F, 1.1F, 3.0F, 1.0F),
                PartPose.ZERO);
        leftWing.addOrReplaceChild("crystal_wing_shards", CubeListBuilder.create()
                        .texOffs(16, 0).addBox(-1.2F, 3.0F, 1.4F, 1.4F, 2.2F, 1.2F)
                        .texOffs(16, 0).addBox(-1.1F, 1.1F, 2.9F, 1.2F, 1.6F, 1.6F),
                PartPose.ZERO);
        leftWing.addOrReplaceChild("wing_feathers", CubeListBuilder.create()
                        .texOffs(32, 0).addBox(-1.0F, 0.5F, 2.5F, 1.1F, 3.0F, 1.0F),
                PartPose.ZERO);

        // ---- Stage 13 luminous chicken: raised glowing feather/plumage patches as children of the
        // animated head, body and wings. UVs stay inside 64x32 luminous_chicken.png: crest/body
        // feathers tile (32,16 16x16), wing patches tile (48,16 16x16). Rendered emissive. ----
        head.addOrReplaceChild("luminous_crest", CubeListBuilder.create()
                        .texOffs(48, 0).addBox(-0.8F, -7.4F, -1.6F, 1.6F, 2.0F, 1.6F)
                        .texOffs(48, 0).addBox(-0.6F, -8.8F, -1.0F, 1.2F, 1.4F, 1.2F)
                        .texOffs(48, 0).addBox(-0.5F, -8.2F, 0.2F, 1.0F, 1.4F, 1.4F),
                PartPose.ZERO);
        body.addOrReplaceChild("luminous_feathers", CubeListBuilder.create()
                        .texOffs(48, 0).addBox(-2.4F, -3.2F, 2.8F, 1.6F, 2.0F, 0.3F)
                        .texOffs(48, 0).addBox(0.6F, -2.6F, 2.8F, 1.6F, 2.2F, 0.3F)
                        .texOffs(48, 0).addBox(-3.1F, -2.8F, -1.6F, 0.3F, 2.0F, 2.0F)
                        .texOffs(48, 0).addBox(2.8F, -2.8F, -1.6F, 0.3F, 2.0F, 2.0F)
                        .texOffs(48, 0).addBox(-1.4F, 4.1F, -1.2F, 2.8F, 0.3F, 2.4F),
                PartPose.ZERO);
        rightWing.addOrReplaceChild("luminous_wing_patch", CubeListBuilder.create()
                        .texOffs(48, 16).addBox(1.0F, 0.4F, -2.2F, 0.26F, 2.6F, 4.4F),
                PartPose.ZERO);
        leftWing.addOrReplaceChild("luminous_wing_patch", CubeListBuilder.create()
                        .texOffs(48, 16).addBox(-1.26F, 0.4F, -2.2F, 0.26F, 2.6F, 4.4F),
                PartPose.ZERO);

        return LayerDefinition.create(mesh, 64, 32);
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight, int packedOverlay, int color) {
        // Normal renderer pass: draw only the vanilla geometry with the selected base skin.
        this.baseParts.forEach(part -> part.skipDraw = false);
        this.hideAddons();
        super.renderToBuffer(poseStack, buffer, packedLight, packedOverlay, color);
    }

    @Override
    public void renderAddons(PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay, Chicken entity) {
        MobAppearance app = MobAppearance.of(entity);
        boolean luminous = MutantVariantEngine.variantOf(entity) == MutantVariant.LUMINOUS_CHICKEN;
        if (!app.crystal() && !app.feather() && !app.armor() && !app.spike() && !app.glow() && !luminous) {
            return;
        }
        this.baseParts.forEach(part -> part.skipDraw = true);
        GrowthStage stage = app.stage();
        int alpha = stage.alphaByte();
        boolean juvenile = stage == GrowthStage.JUVENILE;
        boolean adolescent = stage == GrowthStage.ADOLESCENT;
        try {
            // Stage 8: juvenile = crest / body feathers only with stage alpha; adolescent = adds back
            // crystal and wing feathers; adult = complete Stage 2 geometry, opaque and fully glowing.
            this.renderSolid(poseStack, buffer, packedLight, packedOverlay, this.crystalCrest,
                    app.crystal(), tint(app.crystalPrimary(), alpha));
            this.renderSolid(poseStack, buffer, packedLight, packedOverlay, this.crystalBack,
                    app.crystal() && !juvenile, tint(app.crystalPrimary(), alpha));
            this.renderSolid(poseStack, buffer, packedLight, packedOverlay, this.crystalAccent,
                    app.crystal() && !juvenile && !adolescent, tint(app.crystalAccent(), alpha));
            this.renderSolid(poseStack, buffer, packedLight, packedOverlay, this.featherBody,
                    app.feather(), tint(0xFFFFFF, alpha));
            this.renderSolid(poseStack, buffer, packedLight, packedOverlay, this.featherWings,
                    app.feather() && !juvenile, tint(0xFFFFFF, alpha));
            this.renderSolid(poseStack, buffer, packedLight, packedOverlay, this.armorParts,
                    app.armor(), tint(0xFFFFFF, alpha));
            this.renderSolid(poseStack, buffer, packedLight, packedOverlay, this.spikeParts,
                    app.spike(), tint(0xFFFFFF, alpha));
            this.renderGlow(poseStack, buffer, packedOverlay, this.eyeGlowParts,
                    app.glow(), tint(app.glowColor(), alpha));
            this.renderGlow(poseStack, buffer, packedOverlay, this.crystalGlowParts,
                    app.glow() && app.crystal() && !juvenile, tint(app.glowColor(), alpha));
            // Stage 13: luminous feather patches render emissive with full-bright lighting.
            this.renderVariantGlow(poseStack, buffer, packedOverlay, this.luminousParts,
                    luminous, tint(0xFFFFFF, alpha), LUMINOUS_TEXTURE);
        } finally {
            this.baseParts.forEach(part -> part.skipDraw = false);
            this.hideAddons();
        }
    }

    private void renderSolid(PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay,
            List<ModelPart> parts, boolean visible, int color) {
        if (!visible || parts.isEmpty()) {
            return;
        }
        this.hideAddons();
        parts.forEach(part -> part.visible = true);
        boolean translucent = ((color >>> 24) & 0xFF) < 250;
        VertexConsumer consumer = buffer.getBuffer(translucent
                ? RenderType.entityTranslucent(TextureOverrides.overlay(PARTS_TEXTURE))
                : RenderType.entityCutoutNoCull(TextureOverrides.overlay(PARTS_TEXTURE)));
        super.renderToBuffer(poseStack, consumer, packedLight, packedOverlay, color);
    }

    private void renderVariantGlow(PoseStack poseStack, MultiBufferSource buffer, int packedOverlay,
            List<ModelPart> parts, boolean visible, int color, ResourceLocation texture) {
        if (!visible || parts.isEmpty()) {
            return;
        }
        this.hideAddons();
        parts.forEach(part -> part.visible = true);
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityTranslucentEmissive(TextureOverrides.overlay(texture)));
        super.renderToBuffer(poseStack, consumer, LightTexture.FULL_BRIGHT, packedOverlay, color);
    }

    private static int tint(int rgb, int alpha) {
        return ((Math.max(0, Math.min(255, alpha)) & 0xFF) << 24) | (rgb & 0xFFFFFF);
    }

    private void renderGlow(PoseStack poseStack, MultiBufferSource buffer, int packedOverlay,
            List<ModelPart> parts, boolean visible, int color) {
        if (!visible || parts.isEmpty()) {
            return;
        }
        this.hideAddons();
        parts.forEach(part -> part.visible = true);
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityTranslucentEmissive(TextureOverrides.overlay(GLOW_TEXTURE)));
        super.renderToBuffer(poseStack, consumer, LightTexture.FULL_BRIGHT, packedOverlay, color);
    }

    private void hideAddons() {
        this.allAddons.forEach(part -> part.visible = false);
    }
}