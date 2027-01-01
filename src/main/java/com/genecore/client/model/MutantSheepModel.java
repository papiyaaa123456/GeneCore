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

import net.minecraft.client.model.SheepModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.animal.Sheep;

/**
 * Vanilla sheep model extended with curved crystal horns, a segmented crystal back cluster and
 * outer crystal wool growths (hidden automatically when the sheep is sheared). Vanilla head/body
 * parts are copied verbatim from {@link SheepModel}, so grazing (prepareMobModel), head rotation,
 * leg animation and baby scaling are preserved; add-ons follow the animated head and body.
 */
public class MutantSheepModel extends SheepModel<Sheep> implements MutantMobModel<Sheep> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(GeneCore.rl("mutant_sheep"), "main");
    private static final ResourceLocation PARTS_TEXTURE = GeneCore.rl("textures/entity/crystal_sheep_parts.png");
    private static final ResourceLocation GLOW_TEXTURE = GeneCore.rl("textures/entity/crystal_sheep_glow.png");
    /** Stage 13 frost crystal sheep addon geometry is UV-mapped into its 64x32 variant texture. */
    private static final ResourceLocation FROST_TEXTURE = GeneCore.rl("textures/entity/frost_crystal_sheep.png");

    private final List<ModelPart> baseParts;
    private final List<ModelPart> hornPrimary;
    private final List<ModelPart> hornAccent;
    private final List<ModelPart> backPrimary;
    private final List<ModelPart> backAccent;
    private final List<ModelPart> woolPrimary;
    private final List<ModelPart> woolAccent;
    private final List<ModelPart> hornCore;
    private final List<ModelPart> backCore;
    private final List<ModelPart> woolCore;
    private final List<ModelPart> eyeGlow;
    private final List<ModelPart> armorParts;
    private final List<ModelPart> spikeParts;
    private final List<ModelPart> frostParts;
    private final List<ModelPart> allAddons = new ArrayList<>();

    public MutantSheepModel(ModelPart root) {
        super(root);
        ModelPart head = root.getChild("head");
        ModelPart body = root.getChild("body");
        this.baseParts = List.of(head, body, root.getChild("right_hind_leg"), root.getChild("left_hind_leg"),
                root.getChild("right_front_leg"), root.getChild("left_front_leg"));

        this.hornPrimary = List.of(head.getChild("crystal_horns"));
        this.hornAccent = List.of(head.getChild("crystal_forehead_shards"));
        this.backPrimary = List.of(body.getChild("crystal_back_cluster"));
        this.backAccent = List.of(body.getChild("crystal_back_accent"));
        this.woolPrimary = List.of(body.getChild("crystal_wool_primary"));
        this.woolAccent = List.of(body.getChild("crystal_wool_accent"));
        this.hornCore = List.of(head.getChild("crystal_horn_core"));
        this.backCore = List.of(body.getChild("crystal_back_core"));
        this.woolCore = List.of(body.getChild("crystal_wool_core"));
        this.eyeGlow = List.of(head.getChild("eye_glow"));
        this.armorParts = List.of(body.getChild("armor_back"));
        this.spikeParts = List.of(body.getChild("bone_spikes"));
        this.frostParts = List.of(head.getChild("frost_crown"), body.getChild("frost_crystals"),
                body.getChild("frost_flank"));

        this.allAddons.addAll(this.hornPrimary);
        this.allAddons.addAll(this.hornAccent);
        this.allAddons.addAll(this.backPrimary);
        this.allAddons.addAll(this.backAccent);
        this.allAddons.addAll(this.woolPrimary);
        this.allAddons.addAll(this.woolAccent);
        this.allAddons.addAll(this.hornCore);
        this.allAddons.addAll(this.backCore);
        this.allAddons.addAll(this.woolCore);
        this.allAddons.addAll(this.eyeGlow);
        this.allAddons.addAll(this.armorParts);
        this.allAddons.addAll(this.spikeParts);
        this.allAddons.addAll(this.frostParts);
    }

    public static LayerDefinition createBodyLayer() {
        // ---- vanilla sheep geometry (exact copy of SheepModel#createBodyLayer, 64x32 UV) ----
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition body = root.addOrReplaceChild("body",
                CubeListBuilder.create().texOffs(28, 8).addBox(-4.0F, -10.0F, -7.0F, 8.0F, 16.0F, 6.0F),
                PartPose.offsetAndRotation(0.0F, 5.0F, 2.0F, (float) (Math.PI / 2), 0.0F, 0.0F));
        PartDefinition head = root.addOrReplaceChild("head",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.0F, -4.0F, -6.0F, 6.0F, 6.0F, 8.0F),
                PartPose.offset(0.0F, 6.0F, -8.0F));
        CubeListBuilder legs = CubeListBuilder.create().texOffs(0, 16).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F);
        root.addOrReplaceChild("right_hind_leg", legs, PartPose.offset(-3.0F, 12.0F, 7.0F));
        root.addOrReplaceChild("left_hind_leg", legs, PartPose.offset(3.0F, 12.0F, 7.0F));
        root.addOrReplaceChild("right_front_leg", legs, PartPose.offset(-3.0F, 12.0F, -5.0F));
        root.addOrReplaceChild("left_front_leg", legs, PartPose.offset(3.0F, 12.0F, -5.0F));

        // ---- stage 2 addon geometry; tiles in crystal_sheep_parts.png (64x32) ----
        // Tile A (0,0 16x16): primary crystal; tile B (16,0 16x16): accent crystal; tile C (32,0): wool crystal.
        head.addOrReplaceChild("crystal_horns", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-4.2F, -6.0F, -3.8F, 1.7F, 2.2F, 1.8F)
                        .texOffs(0, 0).addBox(-5.1F, -7.8F, -3.5F, 1.4F, 2.0F, 1.5F)
                        .texOffs(0, 0).addBox(-5.2F, -9.4F, -2.9F, 1.1F, 1.8F, 1.2F)
                        .texOffs(0, 0).addBox(2.5F, -6.0F, -3.8F, 1.7F, 2.2F, 1.8F)
                        .texOffs(0, 0).addBox(3.7F, -7.8F, -3.5F, 1.4F, 2.0F, 1.5F)
                        .texOffs(0, 0).addBox(4.1F, -9.4F, -2.9F, 1.1F, 1.8F, 1.2F),
                PartPose.ZERO);
        head.addOrReplaceChild("crystal_forehead_shards", CubeListBuilder.create()
                        .texOffs(16, 0).addBox(-2.6F, -5.2F, -2.4F, 1.0F, 1.6F, 1.0F)
                        .texOffs(16, 0).addBox(1.6F, -5.2F, -2.4F, 1.0F, 1.6F, 1.0F)
                        .texOffs(16, 0).addBox(-0.7F, -5.3F, -3.0F, 1.4F, 1.8F, 1.0F),
                PartPose.ZERO);
        head.addOrReplaceChild("crystal_horn_core", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-0.76F, -5.36F, -3.06F, 1.52F, 1.8F, 1.1F)
                        .texOffs(0, 0).addBox(-4.3F, -5.9F, -3.9F, 1.9F, 2.0F, 1.9F)
                        .texOffs(0, 0).addBox(2.4F, -5.9F, -3.9F, 1.9F, 2.0F, 1.9F),
                PartPose.ZERO);
        head.addOrReplaceChild("eye_glow", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-3.16F, -2.2F, -4.6F, 0.16F, 1.0F, 1.0F)
                        .texOffs(0, 0).addBox(3.0F, -2.2F, -4.6F, 0.16F, 1.0F, 1.0F)
                        .texOffs(0, 0).addBox(-2.1F, -2.1F, -6.16F, 0.7F, 0.9F, 0.16F)
                        .texOffs(0, 0).addBox(1.4F, -2.1F, -6.16F, 0.7F, 0.9F, 0.16F),
                PartPose.ZERO);

        body.addOrReplaceChild("crystal_back_cluster", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-1.3F, -1.2F, -4.6F, 2.6F, 2.4F, 3.5F)
                        .texOffs(0, 0).addBox(-0.9F, -5.5F, -3.8F, 1.8F, 1.8F, 2.8F)
                        .texOffs(0, 0).addBox(-0.9F, 0.5F, -3.4F, 1.8F, 2.0F, 2.4F)
                        .texOffs(0, 0).addBox(-0.8F, 3.8F, -3.0F, 1.6F, 1.6F, 2.1F),
                PartPose.ZERO);
        body.addOrReplaceChild("crystal_back_accent", CubeListBuilder.create()
                        .texOffs(16, 0).addBox(1.8F, -4.8F, -2.8F, 1.4F, 1.4F, 1.8F)
                        .texOffs(16, 0).addBox(-3.1F, 0.0F, -2.2F, 1.2F, 1.6F, 1.4F)
                        .texOffs(16, 0).addBox(1.8F, 2.8F, -2.4F, 1.2F, 1.4F, 1.3F),
                PartPose.ZERO);
        body.addOrReplaceChild("crystal_wool_primary", CubeListBuilder.create()
                        .texOffs(32, 0).addBox(-6.3F, -3.8F, -5.4F, 1.5F, 1.8F, 2.2F)
                        .texOffs(32, 0).addBox(4.8F, -5.2F, -4.6F, 1.5F, 1.8F, 2.0F)
                        .texOffs(32, 0).addBox(-0.9F, 5.6F, -3.8F, 1.8F, 1.8F, 2.6F)
                        .texOffs(32, 0).addBox(-3.6F, -7.8F, -3.8F, 1.2F, 1.6F, 1.4F)
                        .texOffs(32, 0).addBox(2.6F, -7.0F, -4.0F, 1.2F, 1.5F, 1.5F),
                PartPose.ZERO);
        body.addOrReplaceChild("crystal_wool_accent", CubeListBuilder.create()
                        .texOffs(16, 0).addBox(-6.0F, 2.4F, -4.0F, 1.3F, 1.7F, 1.8F)
                        .texOffs(16, 0).addBox(4.6F, 0.8F, -3.6F, 1.4F, 1.7F, 1.8F),
                PartPose.ZERO);
        body.addOrReplaceChild("crystal_back_core", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-1.36F, -1.26F, -4.66F, 2.72F, 2.52F, 3.4F)
                        .texOffs(0, 0).addBox(1.74F, -4.86F, -2.86F, 1.52F, 1.52F, 1.9F),
                PartPose.ZERO);
        body.addOrReplaceChild("crystal_wool_core", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-6.4F, -3.9F, -5.5F, 1.7F, 2.0F, 2.4F)
                        .texOffs(0, 0).addBox(4.7F, -5.3F, -4.7F, 1.7F, 2.0F, 2.2F)
                        .texOffs(0, 0).addBox(-1.0F, 5.5F, -3.9F, 2.0F, 2.0F, 2.8F),
                PartPose.ZERO);

        // Stage 3: independent armor (metal tile 48,0) and bone spike (tile 0,16) groups on the
        // dorsal side (body local +z) and flanks. The vanilla fleece layer is skipped while armored
        // so these plates are never buried inside the wool shell.
        body.addOrReplaceChild("armor_back", CubeListBuilder.create()
                        .texOffs(48, 0).addBox(-3.4F, -7.4F, -1.0F, 6.8F, 3.2F, 1.0F)
                        .texOffs(48, 0).addBox(-3.0F, -3.6F, -1.0F, 6.0F, 3.4F, 1.0F)
                        .texOffs(48, 0).addBox(-2.6F, 0.2F, -1.0F, 5.2F, 3.4F, 1.0F)
                        .texOffs(48, 0).addBox(-4.9F, -5.5F, -5.5F, 0.9F, 5.0F, 4.0F)
                        .texOffs(48, 0).addBox(4.0F, -5.5F, -5.5F, 0.9F, 5.0F, 4.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("bone_spikes", CubeListBuilder.create()
                        .texOffs(0, 16).addBox(-0.7F, -6.2F, -0.8F, 1.4F, 1.4F, 1.8F)
                        .texOffs(0, 16).addBox(-0.6F, -2.0F, -0.8F, 1.2F, 1.2F, 1.7F)
                        .texOffs(0, 16).addBox(-0.5F, 1.8F, -0.8F, 1.0F, 1.0F, 1.5F),
                PartPose.ZERO);

        // ---- Stage 13 frost crystal sheep: real frost-crown and crystal cluster geometry, children
        // of the animated head/body. UVs stay inside 64x32 frost_crystal_sheep.png: crystals tile
        // (32,16 16x16), flank shards tile (48,16 16x16). ----
        head.addOrReplaceChild("frost_crown", CubeListBuilder.create()
                        .texOffs(32, 16).addBox(-2.4F, -5.2F, -4.0F, 1.4F, 2.2F, 1.4F)
                        .texOffs(32, 16).addBox(-2.2F, -7.0F, -3.6F, 0.9F, 1.8F, 0.9F)
                        .texOffs(32, 16).addBox(1.0F, -5.2F, -4.0F, 1.4F, 2.2F, 1.4F)
                        .texOffs(32, 16).addBox(1.3F, -7.0F, -3.6F, 0.9F, 1.8F, 0.9F)
                        .texOffs(32, 16).addBox(-0.8F, -5.8F, -5.6F, 1.6F, 2.0F, 1.6F)
                        .texOffs(32, 16).addBox(-0.5F, -7.4F, -5.0F, 1.0F, 1.8F, 1.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("frost_crystals", CubeListBuilder.create()
                        .texOffs(32, 16).addBox(-1.4F, -6.0F, -1.2F, 2.2F, 2.0F, 2.4F)
                        .texOffs(32, 16).addBox(-0.9F, -6.8F, -0.4F, 1.4F, 2.0F, 2.0F)
                        .texOffs(32, 16).addBox(-0.4F, -7.2F, 0.8F, 0.8F, 1.6F, 1.4F)
                        .texOffs(32, 16).addBox(-1.0F, -1.6F, -1.4F, 2.0F, 2.2F, 2.6F)
                        .texOffs(32, 16).addBox(-0.6F, 1.8F, -1.2F, 1.6F, 2.0F, 2.4F)
                        .texOffs(32, 16).addBox(1.6F, -4.2F, -2.0F, 1.4F, 1.4F, 1.8F)
                        .texOffs(32, 16).addBox(-3.0F, 0.6F, -2.0F, 1.4F, 1.4F, 1.8F),
                PartPose.ZERO);
        body.addOrReplaceChild("frost_flank", CubeListBuilder.create()
                        .texOffs(48, 16).addBox(-5.6F, -4.0F, -3.4F, 1.4F, 1.8F, 2.0F)
                        .texOffs(48, 16).addBox(-6.5F, -3.6F, -2.8F, 1.1F, 1.2F, 1.2F)
                        .texOffs(48, 16).addBox(4.2F, -1.4F, -3.2F, 1.4F, 1.8F, 2.0F)
                        .texOffs(48, 16).addBox(5.2F, -1.0F, -2.6F, 1.1F, 1.2F, 1.2F)
                        .texOffs(48, 16).addBox(2.6F, 3.4F, -2.8F, 1.4F, 1.4F, 1.6F),
                PartPose.ZERO);

        return LayerDefinition.create(mesh, 64, 32);
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight, int packedOverlay, int color) {
        this.baseParts.forEach(part -> part.skipDraw = false);
        this.hideAddons();
        super.renderToBuffer(poseStack, buffer, packedLight, packedOverlay, color);
    }

    @Override
    public void renderAddons(PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay, Sheep entity) {
        MobAppearance app = MobAppearance.of(entity);
        boolean showCrystalGlow = app.crystal() && app.glow();
        boolean showHorns = app.crystal() || app.horn();
        boolean frost = MutantVariantEngine.variantOf(entity) == MutantVariant.FROST_CRYSTAL_SHEEP;
        if (!showHorns && !app.crystal() && !app.glow() && !app.armor() && !app.spike() && !frost) {
            return;
        }
        boolean woolVisible = !entity.isSheared();
        this.baseParts.forEach(part -> part.skipDraw = true);
        GrowthStage stage = app.stage();
        int alpha = stage.alphaByte();
        boolean juvenile = stage == GrowthStage.JUVENILE;
        boolean adult = stage == GrowthStage.ADULT;
        int white = tint(0xFFFFFF, alpha);
        int primary = tint(app.crystalPrimary(), alpha);
        int accent = tint(app.crystalAccent(), alpha);
        int glowTint = tint(app.glowColor(), alpha);
        try {
            // Stage 8: juvenile = horn pair only; adolescent = adds forehead shards, back cluster,
            // wool primary and crystal cores; adult = full opacity with accent shards and cores.
            this.renderSolid(poseStack, buffer, packedLight, packedOverlay, this.hornPrimary,
                    showHorns, primary);
            this.renderSolid(poseStack, buffer, packedLight, packedOverlay, this.hornAccent,
                    showHorns && !juvenile, accent);
            this.renderSolid(poseStack, buffer, packedLight, packedOverlay, this.backPrimary,
                    app.crystal() && !juvenile, primary);
            this.renderSolid(poseStack, buffer, packedLight, packedOverlay, this.backAccent,
                    app.crystal() && adult, accent);
            this.renderSolid(poseStack, buffer, packedLight, packedOverlay, this.woolPrimary,
                    app.crystal() && woolVisible && !juvenile, primary);
            this.renderSolid(poseStack, buffer, packedLight, packedOverlay, this.woolAccent,
                    app.crystal() && woolVisible && adult, accent);
            this.renderSolid(poseStack, buffer, packedLight, packedOverlay, this.armorParts,
                    app.armor(), white);
            this.renderSolid(poseStack, buffer, packedLight, packedOverlay, this.spikeParts,
                    app.spike(), white);
            this.renderGlow(poseStack, buffer, packedOverlay, this.eyeGlow,
                    app.glow(), glowTint);
            this.renderGlow(poseStack, buffer, packedOverlay, this.hornCore,
                    showCrystalGlow && !juvenile, glowTint);
            this.renderGlow(poseStack, buffer, packedOverlay, this.backCore,
                    showCrystalGlow && !juvenile, glowTint);
            this.renderGlow(poseStack, buffer, packedOverlay, this.woolCore,
                    showCrystalGlow && woolVisible && adult, glowTint);
            // Stage 13: frost crown / crystal geometry uses the variant's own 64x32 texture.
            this.renderVariantSolid(poseStack, buffer, packedLight, packedOverlay, this.frostParts,
                    frost, white, FROST_TEXTURE);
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