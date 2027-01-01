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

import net.minecraft.client.model.CowModel;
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
import net.minecraft.world.entity.animal.Cow;

/**
 * Vanilla cow model extended with a segmented dark armor shell (back plates, raised ridges and
 * shoulder pauldrons), large stepped bone horns, emblematic bone spikes, crystal growths, feather
 * plumes and an emissive cyan energy-crack / eye overlay. Base geometry and quadruped animation are
 * copied from {@link CowModel}; all add-on groups are children of the base head/body parts.
 */
public class MutantCowModel extends CowModel<Cow> implements MutantMobModel<Cow> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(GeneCore.rl("mutant_cow"), "main");
    private static final ResourceLocation PARTS_TEXTURE = GeneCore.rl("textures/entity/armored_cow_parts.png");
    private static final ResourceLocation GLOW_TEXTURE = GeneCore.rl("textures/entity/armored_cow_glow.png");
    /** Stage 13 thorn cow addon geometry is UV-mapped into its 64x32 variant texture. */
    private static final ResourceLocation THORN_TEXTURE = GeneCore.rl("textures/entity/thorn_cow.png");

    private final List<ModelPart> baseParts;
    private final List<ModelPart> hornParts;
    private final List<ModelPart> armorBackParts;
    private final List<ModelPart> armorShoulderParts;
    private final List<ModelPart> crystalParts;
    private final List<ModelPart> crystalHead;
    private final List<ModelPart> crystalBack;
    private final List<ModelPart> featherParts;
    private final List<ModelPart> spikeParts;
    private final List<ModelPart> armorCrackParts;
    private final List<ModelPart> eyeGlowParts;
    private final List<ModelPart> crystalCoreParts;
    private final List<ModelPart> thornParts;
    private final List<ModelPart> allAddons = new ArrayList<>();
    private final ModelPart boneSpikes;

    public MutantCowModel(ModelPart root) {
        super(root);
        ModelPart head = root.getChild("head");
        ModelPart body = root.getChild("body");
        this.baseParts = List.of(head, body, root.getChild("right_hind_leg"), root.getChild("left_hind_leg"),
                root.getChild("right_front_leg"), root.getChild("left_front_leg"));

        this.hornParts = List.of(head.getChild("bone_horns"));
        this.eyeGlowParts = List.of(head.getChild("eye_glow"));
        this.crystalParts = List.of(head.getChild("crystal_head"), body.getChild("crystal_back"));
        this.crystalHead = List.of(head.getChild("crystal_head"));
        this.crystalBack = List.of(body.getChild("crystal_back"));
        this.crystalCoreParts = List.of(head.getChild("crystal_head_core"), body.getChild("crystal_back_core"));
        this.armorBackParts = List.of(body.getChild("armor_back"));
        this.armorShoulderParts = List.of(body.getChild("armor_shoulder"));
        this.armorCrackParts = List.of(body.getChild("armor_glow"));
        this.boneSpikes = body.getChild("bone_spikes");
        this.spikeParts = List.of(this.boneSpikes);
        this.featherParts = List.of(body.getChild("feather_plumes"));
        this.thornParts = List.of(body.getChild("thorn_spikes"), head.getChild("thorn_crown"));

        this.allAddons.addAll(this.hornParts);
        this.allAddons.addAll(this.eyeGlowParts);
        this.allAddons.addAll(this.crystalParts);
        this.allAddons.addAll(this.crystalCoreParts);
        this.allAddons.addAll(this.armorBackParts);
        this.allAddons.addAll(this.armorShoulderParts);
        this.allAddons.addAll(this.armorCrackParts);
        this.allAddons.addAll(this.spikeParts);
        this.allAddons.addAll(this.featherParts);
        this.allAddons.addAll(this.thornParts);
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // ---- vanilla cow geometry (exact copy of CowModel#createBodyLayer, 64x32 UV) ----
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-4.0F, -4.0F, -6.0F, 8.0F, 8.0F, 6.0F)
                        .texOffs(22, 0).addBox("right_horn", -5.0F, -5.0F, -4.0F, 1.0F, 3.0F, 1.0F)
                        .texOffs(22, 0).addBox("left_horn", 4.0F, -5.0F, -4.0F, 1.0F, 3.0F, 1.0F),
                PartPose.offset(0.0F, 4.0F, -8.0F));
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create()
                        .texOffs(18, 4).addBox(-6.0F, -10.0F, -7.0F, 12.0F, 18.0F, 10.0F)
                        .texOffs(52, 0).addBox(-2.0F, 2.0F, -8.0F, 4.0F, 6.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, 5.0F, 2.0F, (float) (Math.PI / 2), 0.0F, 0.0F));
        CubeListBuilder legs = CubeListBuilder.create().texOffs(0, 16).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F);
        root.addOrReplaceChild("right_hind_leg", legs, PartPose.offset(-4.0F, 12.0F, 7.0F));
        root.addOrReplaceChild("left_hind_leg", legs, PartPose.offset(4.0F, 12.0F, 7.0F));
        root.addOrReplaceChild("right_front_leg", legs, PartPose.offset(-4.0F, 12.0F, -6.0F));
        root.addOrReplaceChild("left_front_leg", legs, PartPose.offset(4.0F, 12.0F, -6.0F));

        // ---- stage 2 addon geometry; tiles in armored_cow_parts.png (64x32) ----
        // Tile MetalDark (0,0 32x16), Bone (32,0 16x16), Crystal (48,0 16x16), Feather (32,16 16x16).
        head.addOrReplaceChild("bone_horns", CubeListBuilder.create()
                        .texOffs(32, 0).addBox(-5.9F, -5.4F, -4.2F, 1.7F, 2.0F, 1.9F)
                        .texOffs(32, 0).addBox(-7.2F, -6.8F, -4.0F, 1.5F, 2.0F, 1.7F)
                        .texOffs(32, 0).addBox(-7.7F, -8.5F, -3.7F, 1.3F, 1.9F, 1.5F)
                        .texOffs(32, 0).addBox(-7.5F, -10.0F, -3.3F, 1.0F, 1.7F, 1.2F)
                        .texOffs(32, 0).addBox(4.2F, -5.4F, -4.2F, 1.7F, 2.0F, 1.9F)
                        .texOffs(32, 0).addBox(5.7F, -6.8F, -4.0F, 1.5F, 2.0F, 1.7F)
                        .texOffs(32, 0).addBox(6.4F, -8.5F, -3.7F, 1.3F, 1.9F, 1.5F)
                        .texOffs(32, 0).addBox(6.5F, -10.0F, -3.3F, 1.0F, 1.7F, 1.2F),
                PartPose.ZERO);
        head.addOrReplaceChild("eye_glow", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-3.3F, -1.3F, -6.16F, 1.1F, 1.0F, 0.16F)
                        .texOffs(0, 0).addBox(2.2F, -1.3F, -6.16F, 1.1F, 1.0F, 0.16F),
                PartPose.ZERO);
        head.addOrReplaceChild("crystal_head", CubeListBuilder.create()
                        .texOffs(48, 0).addBox(-1.2F, -6.7F, -4.8F, 2.4F, 2.5F, 2.2F)
                        .texOffs(48, 0).addBox(1.2F, -5.8F, -3.6F, 1.2F, 1.6F, 1.4F)
                        .texOffs(48, 0).addBox(-2.4F, -5.7F, -3.4F, 1.2F, 1.5F, 1.3F),
                PartPose.ZERO);
        head.addOrReplaceChild("crystal_head_core", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-1.26F, -6.76F, -4.86F, 2.52F, 2.42F, 2.32F),
                PartPose.ZERO);

        body.addOrReplaceChild("armor_back", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-5.8F, -9.5F, 3.3F, 11.6F, 4.5F, 1.8F)
                        .texOffs(0, 0).addBox(-5.4F, -4.6F, 3.2F, 10.8F, 4.2F, 1.7F)
                        .texOffs(0, 0).addBox(-5.0F, 0.0F, 3.2F, 10.0F, 4.4F, 1.6F)
                        .texOffs(0, 0).addBox(-4.0F, 4.8F, 3.2F, 8.0F, 2.4F, 1.4F)
                        .texOffs(0, 0).addBox(-3.5F, -7.8F, 5.1F, 7.0F, 1.8F, 0.9F)
                        .texOffs(0, 0).addBox(-3.0F, -3.4F, 4.9F, 6.0F, 1.6F, 0.8F)
                        .texOffs(0, 0).addBox(-2.8F, 0.8F, 4.8F, 5.6F, 1.6F, 0.8F),
                PartPose.ZERO);
        body.addOrReplaceChild("armor_shoulder", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-7.4F, -8.5F, -4.8F, 1.4F, 5.0F, 6.5F)
                        .texOffs(0, 0).addBox(-8.2F, -7.4F, -3.2F, 0.8F, 3.0F, 3.6F)
                        .texOffs(0, 0).addBox(6.0F, -8.5F, -4.8F, 1.4F, 5.0F, 6.5F)
                        .texOffs(0, 0).addBox(7.4F, -7.4F, -3.2F, 0.8F, 3.0F, 3.6F),
                PartPose.ZERO);
        body.addOrReplaceChild("armor_glow", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-4.8F, -7.2F, 6.02F, 2.8F, 0.42F, 0.12F)
                        .texOffs(0, 0).addBox(-0.9F, -7.4F, 6.02F, 0.42F, 1.2F, 0.12F)
                        .texOffs(0, 0).addBox(1.2F, -3.2F, 5.72F, 0.42F, 1.5F, 0.12F)
                        .texOffs(0, 0).addBox(-2.4F, 1.1F, 5.62F, 2.4F, 0.42F, 0.12F)
                        .texOffs(0, 0).addBox(1.2F, 2.2F, 4.72F, 0.42F, 2.0F, 0.12F)
                        .texOffs(0, 0).addBox(-8.34F, -6.8F, -2.6F, 0.14F, 0.5F, 3.0F)
                        .texOffs(0, 0).addBox(-8.34F, -5.6F, -0.8F, 0.14F, 2.2F, 0.5F)
                        .texOffs(0, 0).addBox(8.2F, -6.8F, -2.6F, 0.14F, 0.5F, 3.0F)
                        .texOffs(0, 0).addBox(8.2F, -5.6F, -0.8F, 0.14F, 2.2F, 0.5F),
                PartPose.ZERO);
        body.addOrReplaceChild("bone_spikes", CubeListBuilder.create()
                        .texOffs(32, 0).addBox(-1.0F, -6.5F, 3.1F, 2.0F, 2.2F, 2.2F)
                        .texOffs(32, 0).addBox(-0.8F, -0.6F, 3.1F, 1.6F, 2.2F, 1.8F)
                        .texOffs(32, 0).addBox(-0.8F, 4.6F, 3.1F, 1.6F, 1.8F, 1.6F),
                PartPose.ZERO);
        body.addOrReplaceChild("crystal_back", CubeListBuilder.create()
                        .texOffs(48, 0).addBox(-1.2F, 7.2F, 3.0F, 2.4F, 2.2F, 2.8F)
                        .texOffs(48, 0).addBox(-2.6F, 6.4F, 3.2F, 1.2F, 1.5F, 1.8F)
                        .texOffs(48, 0).addBox(1.5F, 6.6F, 3.2F, 1.2F, 1.6F, 2.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("crystal_back_core", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-1.26F, 7.14F, 3.06F, 2.52F, 2.12F, 2.9F),
                PartPose.ZERO);
        body.addOrReplaceChild("feather_plumes", CubeListBuilder.create()
                        .texOffs(32, 16).addBox(-2.2F, 5.4F, 2.6F, 1.3F, 3.0F, 0.8F)
                        .texOffs(32, 16).addBox(0.9F, 5.4F, 2.6F, 1.3F, 3.0F, 0.8F)
                        .texOffs(32, 16).addBox(-0.7F, 5.8F, 1.5F, 1.4F, 2.6F, 0.8F)
                        .texOffs(32, 16).addBox(-1.5F, 6.6F, 0.4F, 1.2F, 2.2F, 0.7F),
                PartPose.ZERO);

        // ---- Stage 13 thorn cow: real stepped 3D spike geometry (children of body/head so the
        // vanilla walk/head animation carries them). UVs stay inside the 64x32 thorn_cow.png:
        // dorsal/flank spike tiles (48,16 16x16) and head crown tile (32,16 16x16). ----
        body.addOrReplaceChild("thorn_spikes", CubeListBuilder.create()
                        // dorsal ridge, stepped outward along body local +z
                        .texOffs(48, 16).addBox(-3.0F, -7.0F, 3.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(48, 16).addBox(-2.7F, -6.7F, 4.8F, 1.4F, 1.4F, 2.2F)
                        .texOffs(48, 16).addBox(-2.4F, -6.4F, 6.6F, 0.8F, 0.8F, 1.8F)
                        .texOffs(48, 16).addBox(1.2F, -6.0F, 3.0F, 2.0F, 2.0F, 2.0F)
                        .texOffs(48, 16).addBox(1.5F, -5.7F, 4.8F, 1.4F, 1.4F, 2.0F)
                        .texOffs(48, 16).addBox(1.8F, -5.4F, 6.4F, 0.8F, 0.8F, 1.8F)
                        .texOffs(48, 16).addBox(-1.0F, -1.0F, 3.0F, 2.0F, 2.0F, 2.2F)
                        .texOffs(48, 16).addBox(-0.6F, -0.6F, 5.0F, 1.2F, 1.2F, 2.4F)
                        .texOffs(48, 16).addBox(-1.2F, 4.2F, 3.0F, 2.4F, 2.4F, 2.0F)
                        .texOffs(48, 16).addBox(-0.7F, 4.7F, 4.8F, 1.4F, 1.4F, 2.0F)
                        // left / right flank stepped spikes (x beyond the 12-wide body)
                        .texOffs(48, 16).addBox(-8.2F, -3.0F, -1.0F, 1.6F, 2.4F, 2.4F)
                        .texOffs(48, 16).addBox(-9.6F, -2.6F, -0.6F, 1.4F, 1.4F, 1.4F)
                        .texOffs(48, 16).addBox(6.6F, -2.0F, -2.0F, 1.6F, 2.4F, 2.4F)
                        .texOffs(48, 16).addBox(8.0F, -1.6F, -1.6F, 1.4F, 1.4F, 1.4F),
                PartPose.ZERO);
        head.addOrReplaceChild("thorn_crown", CubeListBuilder.create()
                        .texOffs(48, 16).addBox(-3.2F, -4.2F, -4.8F, 1.6F, 1.6F, 1.6F)
                        .texOffs(48, 16).addBox(-3.4F, -5.4F, -4.4F, 1.1F, 1.6F, 1.1F)
                        .texOffs(48, 16).addBox(1.6F, -4.2F, -4.8F, 1.6F, 1.6F, 1.6F)
                        .texOffs(48, 16).addBox(2.3F, -5.4F, -4.4F, 1.1F, 1.6F, 1.1F)
                        .texOffs(48, 16).addBox(-1.0F, -5.0F, -5.8F, 2.0F, 2.0F, 2.0F)
                        .texOffs(48, 16).addBox(-0.6F, -6.4F, -5.4F, 1.2F, 1.6F, 1.4F)
                        .texOffs(48, 16).addBox(-0.4F, -7.8F, -5.0F, 0.8F, 1.6F, 1.0F),
                PartPose.ZERO);

        return LayerDefinition.create(mesh, 64, 32);
    }

    @Override
    public void setupAnim(Cow entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        super.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
        MobAppearance app = MobAppearance.of(entity);
        // Spine spikes sit directly on the hide, or emerge through the armor shell when armored.
        this.boneSpikes.z = app.armor() ? 1.4F : 0.0F;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight, int packedOverlay, int color) {
        this.baseParts.forEach(part -> part.skipDraw = false);
        this.hideAddons();
        super.renderToBuffer(poseStack, buffer, packedLight, packedOverlay, color);
    }

    @Override
    public void renderAddons(PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay, Cow entity) {
        MobAppearance app = MobAppearance.of(entity);
        boolean thorn = MutantVariantEngine.variantOf(entity) == MutantVariant.THORN_COW;
        // Only skip the base pass when at least one renderable addon list is active. Giant alone
        // scales the whole renderer and has no addon geometry, so it must keep the normal cow visible.
        if (!app.crystal() && !app.armor() && !app.spike() && !app.horn() && !app.feather() && !app.glow()
                && !thorn) {
            return;
        }
        this.baseParts.forEach(part -> part.skipDraw = true);
        GrowthStage stage = app.stage();
        int alpha = stage.alphaByte();
        boolean juvenile = stage == GrowthStage.JUVENILE;
        boolean adolescent = stage == GrowthStage.ADOLESCENT;
        int white = tint(0xFFFFFF, alpha);
        int crystalTint = tint(app.crystalPrimary(), alpha);
        int glowTint = tint(app.glowColor(), alpha);
        try {
            // Stage 8: juvenile = head crystal + back armor only (no horns/shoulder/cracks);
            // adolescent = adds horns, shoulder armor, back crystal, cracks and crystal cores;
            // adult = full Stage 2 armor/crystal geometry with opaque alpha and full glow.
            this.renderSolid(poseStack, buffer, packedLight, packedOverlay, this.hornParts,
                    app.horn() && !juvenile, white);
            this.renderSolid(poseStack, buffer, packedLight, packedOverlay, this.armorBackParts,
                    app.armor(), white);
            this.renderSolid(poseStack, buffer, packedLight, packedOverlay, this.armorShoulderParts,
                    app.armor() && !juvenile, white);
            this.renderSolid(poseStack, buffer, packedLight, packedOverlay, this.crystalHead,
                    app.crystal(), crystalTint);
            this.renderSolid(poseStack, buffer, packedLight, packedOverlay, this.crystalBack,
                    app.crystal() && !juvenile, crystalTint);
            this.renderSolid(poseStack, buffer, packedLight, packedOverlay, this.featherParts,
                    app.feather(), white);
            this.renderSolid(poseStack, buffer, packedLight, packedOverlay, this.spikeParts,
                    app.spike(), white);
            this.renderGlow(poseStack, buffer, packedOverlay, this.armorCrackParts,
                    app.armor() && !juvenile, glowTint);
            this.renderGlow(poseStack, buffer, packedOverlay, this.eyeGlowParts,
                    app.glow(), glowTint);
            this.renderGlow(poseStack, buffer, packedOverlay, this.crystalCoreParts,
                    app.glow() && app.crystal() && !juvenile, glowTint);
            // Stage 13: thorn cow spikes use the variant's own 64x32 texture, not the Stage-2 parts atlas.
            this.renderVariantSolid(poseStack, buffer, packedLight, packedOverlay, this.thornParts,
                    thorn, tint(0xFFFFFF, alpha), THORN_TEXTURE);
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

    private void renderVariantSolid(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
            int packedOverlay, List<ModelPart> parts, boolean visible, int color, ResourceLocation texture) {
        if (!visible || parts.isEmpty()) {
            return;
        }
        this.hideAddons();
        parts.forEach(part -> part.visible = true);
        boolean translucent = ((color >>> 24) & 0xFF) < 250;
        VertexConsumer consumer = buffer.getBuffer(translucent
                ? RenderType.entityTranslucent(TextureOverrides.overlay(texture))
                : RenderType.entityCutoutNoCull(TextureOverrides.overlay(texture)));
        super.renderToBuffer(poseStack, consumer, packedLight, packedOverlay, color);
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