package com.genecore.client.model;

import com.genecore.entities.EmberbackBoarEntity;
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

/** Custom ember boar: stocky brown body, glowing ember ridge plates, snout, tusks and ears. */
public class EmberbackBoarModel extends EntityModel<EmberbackBoarEntity> {
    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart body;
    private final ModelPart tail;
    private final ModelPart rightFrontLeg;
    private final ModelPart leftFrontLeg;
    private final ModelPart rightHindLeg;
    private final ModelPart leftHindLeg;

    public EmberbackBoarModel(ModelPart root) {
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
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.5F, -4.0F, -6.0F, 9.0F, 8.0F, 12.0F),
                PartPose.offset(0.0F, 15.0F, 0.0F));
        int[][] ridgeUv = {{0, 24}, {12, 24}, {24, 24}, {36, 24}};
        float[] ridgeZ = {-4.5F, -1.5F, 1.5F, 4.5F};
        for (int i = 0; i < 4; i++) {
            body.addOrReplaceChild("ridge_" + i,
                    CubeListBuilder.create().texOffs(ridgeUv[i][0], ridgeUv[i][1])
                            .addBox(-1.0F, -3.0F, -1.5F, 2.0F, 3.0F, 3.0F),
                    PartPose.offsetAndRotation(0.0F, -4.0F, ridgeZ[i], -0.25F, 0.0F, 0.0F));
        }

        PartDefinition head = root.addOrReplaceChild("head",
                CubeListBuilder.create().texOffs(46, 0).addBox(-3.5F, -3.5F, -4.0F, 7.0F, 7.0F, 6.0F),
                PartPose.offset(0.0F, 13.0F, -6.0F));
        head.addOrReplaceChild("snout",
                CubeListBuilder.create().texOffs(74, 0).addBox(-2.0F, -1.5F, -2.0F, 4.0F, 3.0F, 2.0F),
                PartPose.offset(0.0F, 1.0F, -4.0F));
        head.addOrReplaceChild("tusk_left",
                CubeListBuilder.create().texOffs(88, 0).addBox(-1.5F, 0.0F, 0.0F, 1.5F, 4.0F, 1.5F),
                PartPose.offsetAndRotation(-2.5F, 1.5F, -3.5F, -0.35F, 0.0F, 0.0F));
        head.addOrReplaceChild("tusk_right",
                CubeListBuilder.create().texOffs(96, 0).addBox(0.0F, 0.0F, 0.0F, 1.5F, 4.0F, 1.5F),
                PartPose.offsetAndRotation(2.5F, 1.5F, -3.5F, -0.35F, 0.0F, 0.0F));
        head.addOrReplaceChild("ear_left",
                CubeListBuilder.create().texOffs(104, 0).addBox(-2.0F, -3.0F, 0.0F, 2.0F, 3.0F, 1.0F),
                PartPose.offsetAndRotation(-2.5F, -3.5F, 0.0F, 0.0F, 0.0F, -0.4F));
        head.addOrReplaceChild("ear_right",
                CubeListBuilder.create().texOffs(111, 0).addBox(0.0F, -3.0F, 0.0F, 2.0F, 3.0F, 1.0F),
                PartPose.offsetAndRotation(2.5F, -3.5F, 0.0F, 0.0F, 0.0F, 0.4F));
        head.addOrReplaceChild("eye_left",
                CubeListBuilder.create().texOffs(118, 0).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 1.0F, 1.0F),
                PartPose.offset(-2.2F, -1.5F, -4.1F));
        head.addOrReplaceChild("eye_right",
                CubeListBuilder.create().texOffs(118, 0).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 1.0F, 1.0F),
                PartPose.offset(2.2F, -1.5F, -4.1F));

        int[][] legUv = {{0, 40}, {18, 40}, {36, 40}, {54, 40}};
        String[] legNames = {"right_front_leg", "left_front_leg", "right_hind_leg", "left_hind_leg"};
        float[] legX = {-3.0F, 3.0F, -3.0F, 3.0F};
        float[] legZ = {-4.5F, -4.5F, 4.5F, 4.5F};
        for (int i = 0; i < 4; i++) {
            root.addOrReplaceChild(legNames[i],
                    CubeListBuilder.create().texOffs(legUv[i][0], legUv[i][1])
                            .addBox(-2.0F, 0.0F, -2.0F, 4.0F, 9.0F, 4.0F),
                    PartPose.offset(legX[i], 15.0F, legZ[i]));
        }

        root.addOrReplaceChild("tail",
                CubeListBuilder.create().texOffs(72, 40).addBox(-1.0F, -1.0F, 0.0F, 2.0F, 2.0F, 4.0F),
                PartPose.offset(0.0F, 13.0F, 6.0F));
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(EmberbackBoarEntity entity, float limbSwing, float limbSwingAmount,
            float ageInTicks, float netHeadYaw, float headPitch) {
        this.head.yRot = netHeadYaw * Mth.DEG_TO_RAD;
        this.head.xRot = headPitch * Mth.DEG_TO_RAD;
        float stride = limbSwing * 0.6662F;
        this.rightFrontLeg.xRot = Mth.cos(stride) * 1.4F * limbSwingAmount;
        this.leftFrontLeg.xRot = Mth.cos(stride + (float) Math.PI) * 1.4F * limbSwingAmount;
        this.rightHindLeg.xRot = Mth.cos(stride + (float) Math.PI) * 1.4F * limbSwingAmount;
        this.leftHindLeg.xRot = Mth.cos(stride) * 1.4F * limbSwingAmount;
        this.tail.yRot = Mth.sin(ageInTicks * 0.18F) * 0.35F;
        this.body.y = 15.0F + Mth.sin(ageInTicks * 0.09F) * 0.12F;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight,
            int packedOverlay, int color) {
        this.root.render(poseStack, buffer, packedLight, packedOverlay, color);
    }
}
