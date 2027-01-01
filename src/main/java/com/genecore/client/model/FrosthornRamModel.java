package com.genecore.client.model;

import com.genecore.entities.FrosthornRamEntity;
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

/** Custom frost ram: woolly blue body, pale ice head and large curled crystal horns. 128x128 texture. */
public class FrosthornRamModel extends EntityModel<FrosthornRamEntity> {
    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart body;
    private final ModelPart tail;
    private final ModelPart rightFrontLeg;
    private final ModelPart leftFrontLeg;
    private final ModelPart rightHindLeg;
    private final ModelPart leftHindLeg;

    public FrosthornRamModel(ModelPart root) {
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
                CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, -4.0F, -5.0F, 8.0F, 8.0F, 10.0F),
                PartPose.offset(0.0F, 16.0F, 0.0F));
        body.addOrReplaceChild("tuft_front",
                CubeListBuilder.create().texOffs(0, 40).addBox(-1.5F, -2.0F, -2.0F, 3.0F, 2.0F, 4.0F),
                PartPose.offset(0.0F, -4.0F, -3.0F));
        body.addOrReplaceChild("tuft_mid",
                CubeListBuilder.create().texOffs(16, 40).addBox(-1.5F, -2.0F, -2.0F, 3.0F, 2.0F, 4.0F),
                PartPose.offset(0.0F, -4.0F, 0.5F));
        body.addOrReplaceChild("tuft_back",
                CubeListBuilder.create().texOffs(32, 40).addBox(-1.5F, -2.0F, -2.0F, 3.0F, 2.0F, 4.0F),
                PartPose.offset(0.0F, -4.0F, 4.0F));

        PartDefinition head = root.addOrReplaceChild("head",
                CubeListBuilder.create().texOffs(40, 0).addBox(-3.0F, -3.0F, -4.0F, 6.0F, 6.0F, 7.0F),
                PartPose.offset(0.0F, 14.0F, -6.0F));
        head.addOrReplaceChild("left_horn", CubeListBuilder.create()
                        .texOffs(70, 0).addBox(-1.5F, -8.0F, -1.5F, 3.0F, 8.0F, 3.0F)
                        .texOffs(84, 0).addBox(-1.0F, -11.0F, -2.5F, 2.0F, 3.0F, 3.0F),
                PartPose.offsetAndRotation(-2.5F, -2.0F, -0.5F, -0.45F, 0.0F, -0.35F));
        head.addOrReplaceChild("right_horn", CubeListBuilder.create()
                        .texOffs(94, 0).addBox(-1.5F, -8.0F, -1.5F, 3.0F, 8.0F, 3.0F)
                        .texOffs(108, 0).addBox(-1.0F, -11.0F, -2.5F, 2.0F, 3.0F, 3.0F),
                PartPose.offsetAndRotation(2.5F, -2.0F, -0.5F, -0.45F, 0.0F, 0.35F));
        head.addOrReplaceChild("left_ear",
                CubeListBuilder.create().texOffs(0, 20).addBox(-2.0F, -1.0F, -0.5F, 2.0F, 2.0F, 1.0F),
                PartPose.offsetAndRotation(-3.0F, -1.0F, -1.0F, 0.0F, -0.4F, 0.0F));
        head.addOrReplaceChild("right_ear",
                CubeListBuilder.create().texOffs(8, 20).addBox(0.0F, -1.0F, -0.5F, 2.0F, 2.0F, 1.0F),
                PartPose.offsetAndRotation(3.0F, -1.0F, -1.0F, 0.0F, 0.4F, 0.0F));
        head.addOrReplaceChild("eye_left",
                CubeListBuilder.create().texOffs(116, 0).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 1.0F, 1.0F),
                PartPose.offset(-2.1F, -1.0F, -4.1F));
        head.addOrReplaceChild("eye_right",
                CubeListBuilder.create().texOffs(116, 0).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 1.0F, 1.0F),
                PartPose.offset(2.1F, -1.0F, -4.1F));

        CubeListBuilder frontLeg = CubeListBuilder.create().texOffs(0, 24).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 8.0F, 4.0F);
        CubeListBuilder hindLeg = CubeListBuilder.create().texOffs(36, 24).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 8.0F, 4.0F);
        CubeListBuilder frontLegLeft = CubeListBuilder.create().texOffs(18, 24).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 8.0F, 4.0F);
        CubeListBuilder hindLegLeft = CubeListBuilder.create().texOffs(54, 24).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 8.0F, 4.0F);
        root.addOrReplaceChild("right_front_leg", frontLeg, PartPose.offset(-3.0F, 16.0F, -4.0F));
        root.addOrReplaceChild("left_front_leg", frontLegLeft, PartPose.offset(3.0F, 16.0F, -4.0F));
        root.addOrReplaceChild("right_hind_leg", hindLeg, PartPose.offset(-3.0F, 16.0F, 4.0F));
        root.addOrReplaceChild("left_hind_leg", hindLegLeft, PartPose.offset(3.0F, 16.0F, 4.0F));

        root.addOrReplaceChild("tail",
                CubeListBuilder.create().texOffs(72, 24).addBox(-1.5F, -1.5F, 0.0F, 3.0F, 3.0F, 6.0F),
                PartPose.offset(0.0F, 15.0F, 5.0F));
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(FrosthornRamEntity entity, float limbSwing, float limbSwingAmount,
            float ageInTicks, float netHeadYaw, float headPitch) {
        this.head.yRot = netHeadYaw * Mth.DEG_TO_RAD;
        this.head.xRot = headPitch * Mth.DEG_TO_RAD;
        float stride = limbSwing * 0.6662F;
        this.rightFrontLeg.xRot = Mth.cos(stride) * 1.4F * limbSwingAmount;
        this.leftFrontLeg.xRot = Mth.cos(stride + (float) Math.PI) * 1.4F * limbSwingAmount;
        this.rightHindLeg.xRot = Mth.cos(stride + (float) Math.PI) * 1.4F * limbSwingAmount;
        this.leftHindLeg.xRot = Mth.cos(stride) * 1.4F * limbSwingAmount;
        this.tail.yRot = Mth.sin(ageInTicks * 0.15F) * 0.25F;
        this.body.y = 16.0F + Mth.sin(ageInTicks * 0.08F) * 0.15F;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight,
            int packedOverlay, int color) {
        this.root.render(poseStack, buffer, packedLight, packedOverlay, color);
    }
}
