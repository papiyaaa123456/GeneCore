package com.genecore.client.model;

import com.genecore.entities.CrystalbackBorerEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/** Custom crystalback borer: low armored burrower with crystal plates, borer snout and digging claws. */
public class CrystalbackBorerModel extends EntityModel<CrystalbackBorerEntity> {
    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart body;
    private final ModelPart tail;
    private final ModelPart rightFrontLeg;
    private final ModelPart leftFrontLeg;
    private final ModelPart rightHindLeg;
    private final ModelPart leftHindLeg;

    public CrystalbackBorerModel(ModelPart root) {
        this.root = root;
        this.body = root.getChild("body");
        this.head = root.getChild("head");
        this.tail = root.getChild("tail");
        this.rightFrontLeg = root.getChild("right_front_leg");
        this.leftFrontLeg = root.getChild("left_front_leg");
        this.rightHindLeg = root.getChild("right_hind_leg");
        this.leftHindLeg = root.getChild("left_hind_leg");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        PartDefinition body = root.addOrReplaceChild("body",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, -3.0F, -6.0F, 8.0F, 6.0F, 12.0F),
                PartPose.offset(0.0F, 16.0F, 0.0F));
        body.addOrReplaceChild("crystal_main", CubeListBuilder.create()
                        .texOffs(0, 24).addBox(-1.5F, -5.0F, -1.5F, 3.0F, 5.0F, 3.0F),
                PartPose.offsetAndRotation(0.0F, -3.0F, 0.0F, 0.15F, 0.0F, 0.0F));
        body.addOrReplaceChild("crystal_front", CubeListBuilder.create()
                        .texOffs(14, 24).addBox(-1.0F, -3.0F, -1.0F, 2.0F, 3.0F, 2.0F),
                PartPose.offsetAndRotation(0.0F, -3.0F, -4.0F, 0.2F, 0.0F, 0.0F));
        body.addOrReplaceChild("crystal_back", CubeListBuilder.create()
                        .texOffs(24, 24).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 4.0F, 2.0F),
                PartPose.offsetAndRotation(0.0F, -3.0F, 4.0F, 0.15F, 0.0F, 0.0F));
        body.addOrReplaceChild("crystal_left", CubeListBuilder.create()
                        .texOffs(34, 24).addBox(-1.0F, -3.0F, -1.5F, 2.0F, 3.0F, 3.0F),
                PartPose.offsetAndRotation(-2.5F, -3.0F, 1.0F, 0.0F, 0.0F, -0.3F));
        body.addOrReplaceChild("crystal_right", CubeListBuilder.create()
                        .texOffs(46, 24).addBox(-1.0F, -3.0F, -1.5F, 2.0F, 3.0F, 3.0F),
                PartPose.offsetAndRotation(2.5F, -3.0F, 1.0F, 0.0F, 0.0F, 0.3F));

        PartDefinition head = root.addOrReplaceChild("head",
                CubeListBuilder.create().texOffs(44, 0).addBox(-2.5F, -2.5F, -3.0F, 5.0F, 5.0F, 4.0F),
                PartPose.offset(0.0F, 14.0F, -6.0F));
        head.addOrReplaceChild("snout",
                CubeListBuilder.create().texOffs(64, 0).addBox(-2.0F, -1.5F, -4.0F, 4.0F, 3.0F, 4.0F),
                PartPose.offset(0.0F, 1.0F, -3.0F));
        head.addOrReplaceChild("claw_left",
                CubeListBuilder.create().texOffs(82, 0).addBox(-1.0F, 0.0F, -4.0F, 1.0F, 2.0F, 4.0F),
                PartPose.offsetAndRotation(-2.5F, 2.0F, -3.0F, 0.6F, 0.0F, 0.0F));
        head.addOrReplaceChild("claw_right",
                CubeListBuilder.create().texOffs(93, 0).addBox(0.0F, 0.0F, -4.0F, 1.0F, 2.0F, 4.0F),
                PartPose.offsetAndRotation(2.5F, 2.0F, -3.0F, 0.6F, 0.0F, 0.0F));
        head.addOrReplaceChild("eye_left",
                CubeListBuilder.create().texOffs(112, 0).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 1.0F, 1.0F),
                PartPose.offset(-1.8F, -1.0F, -3.1F));
        head.addOrReplaceChild("eye_right",
                CubeListBuilder.create().texOffs(112, 0).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 1.0F, 1.0F),
                PartPose.offset(1.8F, -1.0F, -3.1F));

        int[][] legUv = {{0, 40}, {14, 40}, {28, 40}, {42, 40}};
        String[] legNames = {"right_front_leg", "left_front_leg", "right_hind_leg", "left_hind_leg"};
        float[] legX = {-3.5F, 3.5F, -3.5F, 3.5F};
        float[] legZ = {-4.0F, -4.0F, 4.0F, 4.0F};
        for (int i = 0; i < 4; i++) {
            root.addOrReplaceChild(legNames[i],
                    CubeListBuilder.create().texOffs(legUv[i][0], legUv[i][1])
                            .addBox(-1.5F, 0.0F, -1.5F, 3.0F, 4.0F, 3.0F),
                    PartPose.offset(legX[i], 16.0F, legZ[i]));
        }

        root.addOrReplaceChild("tail",
                CubeListBuilder.create().texOffs(60, 24).addBox(-2.0F, -2.0F, 0.0F, 4.0F, 4.0F, 5.0F),
                PartPose.offset(0.0F, 15.0F, 6.0F));
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(CrystalbackBorerEntity entity, float limbSwing, float limbSwingAmount,
            float ageInTicks, float netHeadYaw, float headPitch) {
        this.head.yRot = netHeadYaw * Mth.DEG_TO_RAD;
        this.head.xRot = headPitch * Mth.DEG_TO_RAD;
        float stride = limbSwing * 0.9F;
        this.rightFrontLeg.xRot = Mth.cos(stride) * 1.3F * limbSwingAmount;
        this.leftFrontLeg.xRot = Mth.cos(stride + (float) Math.PI) * 1.3F * limbSwingAmount;
        this.rightHindLeg.xRot = Mth.cos(stride + (float) Math.PI) * 1.3F * limbSwingAmount;
        this.leftHindLeg.xRot = Mth.cos(stride) * 1.3F * limbSwingAmount;
        this.tail.yRot = Mth.sin(ageInTicks * 0.2F) * 0.3F;
        this.body.y = 16.0F + Mth.sin(ageInTicks * 0.1F) * 0.1F;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight,
            int packedOverlay, int color) {
        this.root.render(poseStack, buffer, packedLight, packedOverlay, color);
    }
}
