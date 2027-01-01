package com.genecore.client.model;

import com.genecore.entities.LumenWeaverEntity;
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

/** Custom lumen weaver: eight-legged spider with glowing abdomen plate, fangs and luminous eyes. */
public class LumenWeaverModel extends EntityModel<LumenWeaverEntity> {
    private static final float[] RIGHT_LEG_YAW = {0.45F, 0.2F, -0.2F, -0.45F};
    private static final float[] LEFT_LEG_YAW = {-0.45F, -0.2F, 0.2F, 0.45F};

    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart abdomen;
    private final ModelPart[] rightLegs = new ModelPart[4];
    private final ModelPart[] leftLegs = new ModelPart[4];

    public LumenWeaverModel(ModelPart root) {
        this.root = root;
        this.head = root.getChild("head");
        this.abdomen = root.getChild("abdomen");
        for (int i = 0; i < 4; i++) {
            this.rightLegs[i] = root.getChild("right_leg_" + i);
            this.leftLegs[i] = root.getChild("left_leg_" + i);
        }
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        root.addOrReplaceChild("thorax",
                CubeListBuilder.create().texOffs(0, 0).addBox(-3.0F, -3.0F, -3.0F, 6.0F, 6.0F, 6.0F),
                PartPose.offset(0.0F, 15.0F, -3.0F));
        PartDefinition abdomen = root.addOrReplaceChild("abdomen",
                CubeListBuilder.create().texOffs(26, 0).addBox(-4.0F, -4.0F, 0.0F, 8.0F, 8.0F, 9.0F),
                PartPose.offset(0.0F, 14.0F, 3.0F));
        abdomen.addOrReplaceChild("spinneret",
                CubeListBuilder.create().texOffs(62, 0).addBox(-1.5F, -1.5F, 0.0F, 3.0F, 3.0F, 3.0F),
                PartPose.offset(0.0F, 1.0F, 9.0F));
        abdomen.addOrReplaceChild("glow_plate",
                CubeListBuilder.create().texOffs(78, 0).addBox(-2.0F, -0.5F, 0.0F, 4.0F, 1.0F, 6.0F),
                PartPose.offset(0.0F, -4.0F, 1.5F));

        PartDefinition head = root.addOrReplaceChild("head",
                CubeListBuilder.create().texOffs(0, 12).addBox(-2.0F, -2.0F, -2.0F, 4.0F, 4.0F, 4.0F),
                PartPose.offset(0.0F, 15.0F, -6.0F));
        head.addOrReplaceChild("fang_left",
                CubeListBuilder.create().texOffs(20, 12).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 3.0F, 1.0F),
                PartPose.offsetAndRotation(-1.5F, 1.5F, -2.0F, 0.5F, 0.0F, 0.0F));
        head.addOrReplaceChild("fang_right",
                CubeListBuilder.create().texOffs(25, 12).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 3.0F, 1.0F),
                PartPose.offsetAndRotation(1.5F, 1.5F, -2.0F, 0.5F, 0.0F, 0.0F));
        head.addOrReplaceChild("eye_left_big",
                CubeListBuilder.create().texOffs(30, 12).addBox(-0.6F, -0.6F, 0.0F, 1.2F, 1.2F, 0.5F),
                PartPose.offset(-1.2F, -1.1F, -2.3F));
        head.addOrReplaceChild("eye_right_big",
                CubeListBuilder.create().texOffs(30, 12).addBox(-0.6F, -0.6F, 0.0F, 1.2F, 1.2F, 0.5F),
                PartPose.offset(1.2F, -1.1F, -2.3F));
        head.addOrReplaceChild("eye_left_small",
                CubeListBuilder.create().texOffs(37, 12).addBox(-0.4F, -0.4F, 0.0F, 0.8F, 0.8F, 0.5F),
                PartPose.offset(-1.9F, -0.2F, -2.2F));
        head.addOrReplaceChild("eye_right_small",
                CubeListBuilder.create().texOffs(37, 12).addBox(-0.4F, -0.4F, 0.0F, 0.8F, 0.8F, 0.5F),
                PartPose.offset(1.9F, -0.2F, -2.2F));

        int[] upperUv = {0, 20, 40, 60};
        int[] shinUv = {0, 22, 44, 66};
        float[] legZ = {-4.0F, -1.8F, 0.4F, 2.6F};
        for (int i = 0; i < 4; i++) {
            // Model space has +Y pointing DOWN (standard Minecraft entity-model space). Both sides
            // slope slightly down from the body and bend the shin further down so all eight feet
            // rest on the ground plane (y=24) instead of sticking up above the back.
            PartDefinition right = root.addOrReplaceChild("right_leg_" + i,
                    CubeListBuilder.create().texOffs(upperUv[i], 24)
                            .addBox(0.0F, -0.75F, -0.75F, 6.0F, 1.5F, 1.5F),
                    PartPose.offsetAndRotation(3.0F, 15.0F, legZ[i], 0.0F, RIGHT_LEG_YAW[i], 0.35F));
            right.addOrReplaceChild("shin",
                    CubeListBuilder.create().texOffs(shinUv[i], 36)
                            .addBox(0.0F, -0.75F, -0.75F, 7.0F, 1.5F, 1.5F),
                    PartPose.offsetAndRotation(5.6F, 0.0F, 0.0F, 0.0F, 0.0F, 0.85F));
            PartDefinition left = root.addOrReplaceChild("left_leg_" + i,
                    CubeListBuilder.create().texOffs(upperUv[i], 24)
                            .addBox(-6.0F, -0.75F, -0.75F, 6.0F, 1.5F, 1.5F),
                    PartPose.offsetAndRotation(-3.0F, 15.0F, legZ[i], 0.0F, LEFT_LEG_YAW[i], -0.35F));
            left.addOrReplaceChild("shin",
                    CubeListBuilder.create().texOffs(shinUv[i], 36)
                            .addBox(-7.0F, -0.75F, -0.75F, 7.0F, 1.5F, 1.5F),
                    PartPose.offsetAndRotation(-5.6F, 0.0F, 0.0F, 0.0F, 0.0F, -0.85F));
        }
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(LumenWeaverEntity entity, float limbSwing, float limbSwingAmount,
            float ageInTicks, float netHeadYaw, float headPitch) {
        this.head.yRot = netHeadYaw * Mth.DEG_TO_RAD * 0.6F;
        this.head.xRot = headPitch * Mth.DEG_TO_RAD * 0.6F;
        float phase = limbSwing * 2.0F;
        for (int i = 0; i < 4; i++) {
            float p = phase + i * 1.4F;
            float lift = Mth.cos(p) * limbSwingAmount;
            float sweep = Mth.sin(p) * limbSwingAmount * 0.22F;
            this.rightLegs[i].yRot = RIGHT_LEG_YAW[i] + sweep;
            this.rightLegs[i].zRot = 0.35F + lift * 0.35F;
            this.leftLegs[i].yRot = LEFT_LEG_YAW[i] - sweep;
            this.leftLegs[i].zRot = -0.35F - lift * 0.35F;
        }
        this.abdomen.y = 14.0F + Mth.sin(ageInTicks * 0.12F) * 0.1F;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight,
            int packedOverlay, int color) {
        this.root.render(poseStack, buffer, packedLight, packedOverlay, color);
    }
}
