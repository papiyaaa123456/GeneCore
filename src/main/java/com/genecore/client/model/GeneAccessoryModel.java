package com.genecore.client.model;

import com.genecore.GeneCore;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Shared blocky accessory mesh for every appearance gene that is not covered by a dedicated
 * species model. All coordinates follow the vanilla model layout (y=24 pixels is the ground,
 * smaller y is higher; -z is the front/head, +z is the rear/tail) so the same mesh fits all
 * living entities and the embryo editor's entity preview.
 *
 * <p>Each visual trait has its own ModelPart group rendered with its own drawn 64x64 texture.</p>
 */
public final class GeneAccessoryModel {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(GeneCore.rl("gene_accessory"), "main");

    public final ModelPart crystal;
    public final ModelPart armor;
    public final ModelPart spikes;
    public final ModelPart feathers;
    public final ModelPart hide;
    public final ModelPart thorn;
    public final ModelPart frost;
    public final ModelPart luminous;
    public final ModelPart biolum;
    public final ModelPart glow;
    public final ModelPart claws;
    public final ModelPart fins;
    public final ModelPart silk;
    public final ModelPart tail;
    public final ModelPart fangs;
    public final ModelPart venomDrops;

    public GeneAccessoryModel(ModelPart root) {
        this.crystal = root.getChild("crystal");
        this.armor = root.getChild("armor");
        this.spikes = root.getChild("spikes");
        this.feathers = root.getChild("feathers");
        this.hide = root.getChild("hide");
        this.thorn = root.getChild("thorn");
        this.frost = root.getChild("frost");
        this.luminous = root.getChild("luminous");
        this.biolum = root.getChild("biolum");
        this.glow = root.getChild("glow");
        this.claws = root.getChild("claws");
        this.fins = root.getChild("fins");
        this.silk = root.getChild("silk");
        this.tail = root.getChild("tail");
        this.fangs = root.getChild("fangs");
        this.venomDrops = root.getChild("venom_drops");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // CRYSTAL: tall back shards, shoulder shards and a forehead shard.
        root.addOrReplaceChild("crystal", CubeListBuilder.create().texOffs(0, 0)
                        .addBox(-1.0F, 1.5F, 0.5F, 2.0F, 7.0F, 2.0F)
                        .addBox(-3.6F, 3.0F, 1.6F, 1.6F, 5.0F, 1.6F)
                        .addBox(2.0F, 3.0F, 1.6F, 1.6F, 5.0F, 1.6F)
                        .addBox(-1.0F, 6.0F, 5.0F, 2.0F, 5.0F, 2.0F)
                        .addBox(-4.7F, 7.0F, -1.0F, 1.3F, 4.0F, 1.3F)
                        .addBox(3.4F, 7.0F, -1.0F, 1.3F, 4.0F, 1.3F)
                        .addBox(-0.8F, 7.8F, -5.6F, 1.6F, 3.2F, 1.6F),
                PartPose.ZERO);

        // ARMOR: broad back plate, upper ridge, flank slabs, head helm and crest.
        root.addOrReplaceChild("armor", CubeListBuilder.create().texOffs(0, 0)
                        .addBox(-4.6F, 7.0F, -3.0F, 9.2F, 1.6F, 7.0F)
                        .addBox(-3.4F, 5.4F, -1.5F, 6.8F, 1.6F, 4.0F)
                        .addBox(-5.1F, 8.6F, -1.0F, 1.2F, 5.0F, 5.0F)
                        .addBox(3.9F, 8.6F, -1.0F, 1.2F, 5.0F, 5.0F)
                        .addBox(-3.2F, 8.4F, -6.2F, 6.4F, 1.4F, 3.6F)
                        .addBox(-0.8F, 6.7F, -5.3F, 1.6F, 1.9F, 4.2F),
                PartPose.ZERO);

        // SPIKES / TOXIC SPINES: staggered dorsal spines with side bristles.
        root.addOrReplaceChild("spikes", CubeListBuilder.create().texOffs(0, 0)
                        .addBox(-0.8F, 2.4F, -3.2F, 1.6F, 5.2F, 1.6F)
                        .addBox(-0.8F, 3.4F, -0.2F, 1.6F, 4.8F, 1.6F)
                        .addBox(-0.8F, 4.4F, 2.8F, 1.6F, 4.2F, 1.6F)
                        .addBox(-0.8F, 5.6F, 5.4F, 1.6F, 3.4F, 1.4F)
                        .addBox(-4.4F, 7.4F, 1.2F, 1.2F, 3.0F, 1.2F)
                        .addBox(3.2F, 7.4F, 1.2F, 1.2F, 3.0F, 1.2F),
                PartPose.ZERO);

        // FEATHER COAT: raised back plumage, side plumes and a fanned tail.
        root.addOrReplaceChild("feathers", CubeListBuilder.create().texOffs(0, 0)
                        .addBox(-2.2F, 4.6F, 1.0F, 4.4F, 1.5F, 6.0F)
                        .addBox(-3.0F, 3.6F, 3.4F, 1.5F, 2.2F, 5.0F)
                        .addBox(1.5F, 3.6F, 3.4F, 1.5F, 2.2F, 5.0F)
                        .addBox(-2.8F, 5.4F, 6.4F, 5.6F, 1.5F, 4.0F)
                        .addBox(-3.9F, 4.6F, 8.0F, 1.6F, 1.8F, 3.6F)
                        .addBox(2.3F, 4.6F, 8.0F, 1.6F, 1.8F, 3.6F),
                PartPose.ZERO);

        // HIDE: thick brown leather saddle, neck ruff, flank slabs and tail guard.
        root.addOrReplaceChild("hide", CubeListBuilder.create().texOffs(0, 0)
                        .addBox(-4.6F, 7.4F, -3.0F, 9.2F, 1.6F, 7.4F)
                        .addBox(-3.8F, 6.8F, -5.2F, 7.6F, 1.5F, 3.0F)
                        .addBox(-5.1F, 9.0F, -1.5F, 1.2F, 4.6F, 5.0F)
                        .addBox(3.9F, 9.0F, -1.5F, 1.2F, 4.6F, 5.0F)
                        .addBox(-1.6F, 10.8F, 6.0F, 3.2F, 1.3F, 3.6F),
                PartPose.ZERO);

        // THORN ARMOR: purple crown thorns, back vines and flank thorns.
        root.addOrReplaceChild("thorn", CubeListBuilder.create().texOffs(0, 0)
                        .addBox(-3.2F, 7.2F, -5.4F, 1.3F, 3.2F, 1.3F)
                        .addBox(1.9F, 7.2F, -5.4F, 1.3F, 3.2F, 1.3F)
                        .addBox(-0.8F, 6.6F, -5.8F, 1.6F, 3.6F, 1.6F)
                        .addBox(-0.8F, 3.0F, 0.4F, 1.8F, 4.8F, 1.8F)
                        .addBox(-0.8F, 4.2F, 3.4F, 1.6F, 4.2F, 1.6F)
                        .addBox(-4.8F, 7.4F, 0.2F, 1.4F, 3.2F, 1.4F)
                        .addBox(3.4F, 7.4F, 0.2F, 1.4F, 3.2F, 1.4F)
                        .addBox(-4.7F, 10.0F, 2.8F, 1.2F, 2.8F, 1.2F)
                        .addBox(3.5F, 10.0F, 2.8F, 1.2F, 2.8F, 1.2F),
                PartPose.ZERO);

        // FROST ARMOR: icy crown on the head and crystalline shards on the back.
        root.addOrReplaceChild("frost", CubeListBuilder.create().texOffs(0, 0)
                        .addBox(-2.8F, 7.4F, -5.5F, 1.3F, 3.4F, 1.3F)
                        .addBox(1.5F, 7.4F, -5.5F, 1.3F, 3.4F, 1.3F)
                        .addBox(-0.8F, 6.6F, -5.8F, 1.6F, 4.2F, 1.5F)
                        .addBox(-1.0F, 2.8F, 0.8F, 2.0F, 6.0F, 2.0F)
                        .addBox(-3.9F, 4.4F, 1.6F, 1.5F, 4.0F, 1.5F)
                        .addBox(2.4F, 4.4F, 1.6F, 1.5F, 4.0F, 1.5F)
                        .addBox(-0.8F, 6.2F, 5.2F, 1.6F, 4.0F, 1.6F),
                PartPose.ZERO);

        // LUMINOUS: raised glowing back crest, cheek glow and tail streak.
        root.addOrReplaceChild("luminous", CubeListBuilder.create().texOffs(0, 0)
                        .addBox(-2.2F, 5.8F, -1.5F, 4.4F, 1.2F, 6.5F)
                        .addBox(-1.2F, 3.8F, 2.2F, 2.4F, 2.0F, 4.0F)
                        .addBox(-3.4F, 8.8F, -5.9F, 1.0F, 1.4F, 1.6F)
                        .addBox(2.4F, 8.8F, -5.9F, 1.0F, 1.4F, 1.6F)
                        .addBox(-1.2F, 9.6F, 6.8F, 2.4F, 1.2F, 3.0F),
                PartPose.ZERO);

        // BIOLUMINESCENCE: symmetric glowing spots along flanks, back and head.
        root.addOrReplaceChild("biolum", CubeListBuilder.create().texOffs(0, 0)
                        .addBox(-5.0F, 8.0F, -2.6F, 0.9F, 1.4F, 2.0F)
                        .addBox(4.1F, 8.0F, -2.6F, 0.9F, 1.4F, 2.0F)
                        .addBox(-5.0F, 9.0F, 1.4F, 0.9F, 1.4F, 2.0F)
                        .addBox(4.1F, 9.0F, 1.4F, 0.9F, 1.4F, 2.0F)
                        .addBox(-1.4F, 5.0F, 0.6F, 2.8F, 1.0F, 2.2F)
                        .addBox(-1.2F, 6.4F, 5.0F, 2.4F, 1.0F, 2.4F)
                        .addBox(-3.2F, 9.8F, -5.8F, 1.0F, 1.0F, 1.8F)
                        .addBox(2.2F, 9.8F, -5.8F, 1.0F, 1.0F, 1.8F),
                PartPose.ZERO);

        // GLOW: emissive nodes across the body and eyes/forehead.
        root.addOrReplaceChild("glow", CubeListBuilder.create().texOffs(0, 0)
                        .addBox(-1.6F, 6.2F, -2.0F, 3.2F, 0.9F, 5.5F)
                        .addBox(-0.9F, 5.0F, 2.4F, 1.8F, 0.9F, 3.0F)
                        .addBox(-4.7F, 9.2F, 0.4F, 0.8F, 1.2F, 1.6F)
                        .addBox(3.9F, 9.2F, 0.4F, 0.8F, 1.2F, 1.6F)
                        .addBox(-0.8F, 8.4F, -6.0F, 1.6F, 1.2F, 1.2F),
                PartPose.ZERO);

        // CLIMBING CLAWS: three talons on each front paw and smaller hind talons.
        root.addOrReplaceChild("claws", CubeListBuilder.create().texOffs(0, 0)
                        .addBox(-4.4F, 21.2F, -5.8F, 1.0F, 2.2F, 2.6F)
                        .addBox(-3.3F, 21.5F, -6.4F, 0.9F, 2.0F, 2.8F)
                        .addBox(-2.3F, 21.8F, -5.8F, 0.9F, 1.8F, 2.4F)
                        .addBox(1.4F, 21.8F, -5.8F, 0.9F, 1.8F, 2.4F)
                        .addBox(2.4F, 21.5F, -6.4F, 0.9F, 2.0F, 2.8F)
                        .addBox(3.4F, 21.2F, -5.8F, 1.0F, 2.2F, 2.6F)
                        .addBox(-4.2F, 21.8F, 3.8F, 0.9F, 1.8F, 2.2F)
                        .addBox(-3.2F, 22.0F, 4.4F, 0.8F, 1.6F, 2.0F)
                        .addBox(2.4F, 22.0F, 4.4F, 0.8F, 1.6F, 2.0F)
                        .addBox(3.3F, 21.8F, 3.8F, 0.9F, 1.8F, 2.2F),
                PartPose.ZERO);

        // AQUATIC FINS: dorsal sail, paired side fins and tail fin.
        root.addOrReplaceChild("fins", CubeListBuilder.create().texOffs(0, 0)
                        .addBox(-0.5F, 2.2F, 0.0F, 1.0F, 5.0F, 4.2F)
                        .addBox(0.0F, 3.6F, 3.8F, 1.0F, 2.6F, 3.0F)
                        .addBox(-5.8F, 8.4F, -0.8F, 1.4F, 3.6F, 4.0F)
                        .addBox(-6.8F, 9.5F, 0.2F, 1.0F, 2.2F, 2.4F)
                        .addBox(4.4F, 8.4F, -0.8F, 1.4F, 3.6F, 4.0F)
                        .addBox(5.8F, 9.5F, 0.2F, 1.0F, 2.2F, 2.4F)
                        .addBox(-0.5F, 9.0F, 7.0F, 1.0F, 3.0F, 3.4F)
                        .addBox(-0.4F, 7.6F, 10.0F, 0.8F, 1.8F, 2.2F)
                        .addBox(-0.4F, 11.4F, 10.0F, 0.8F, 1.8F, 2.2F),
                PartPose.ZERO);

        // SILK SPINNERET: rear spinneret cone with trailing silk strands.
        root.addOrReplaceChild("silk", CubeListBuilder.create().texOffs(0, 0)
                        .addBox(-1.2F, 10.4F, 5.5F, 2.4F, 2.4F, 2.5F)
                        .addBox(-0.6F, 11.0F, 7.8F, 1.2F, 1.2F, 2.2F)
                        .addBox(-2.0F, 10.7F, 9.4F, 0.5F, 0.5F, 4.2F)
                        .addBox(1.5F, 10.7F, 9.4F, 0.5F, 0.5F, 4.2F)
                        .addBox(-0.3F, 11.4F, 9.7F, 0.6F, 0.6F, 3.4F)
                        .addBox(-2.4F, 9.6F, 8.8F, 0.4F, 0.4F, 2.6F)
                        .addBox(2.0F, 9.6F, 8.8F, 0.4F, 0.4F, 2.6F),
                PartPose.ZERO);

        // ARMORED TAIL: segmented tail rings ending in a heavy spiked club.
        root.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(0, 0)
                        .addBox(-1.2F, 11.4F, 5.4F, 2.4F, 2.4F, 5.0F)
                        .addBox(-1.9F, 11.8F, 7.2F, 3.8F, 3.3F, 2.0F)
                        .addBox(-2.8F, 10.4F, 9.9F, 5.6F, 5.0F, 5.0F)
                        .addBox(-3.4F, 11.6F, 11.2F, 1.0F, 1.0F, 1.0F)
                        .addBox(2.4F, 11.6F, 11.2F, 1.0F, 1.0F, 1.0F)
                        .addBox(-0.6F, 8.6F, 11.2F, 1.2F, 1.8F, 1.2F)
                        .addBox(-0.6F, 15.4F, 11.2F, 1.2F, 1.8F, 1.2F),
                PartPose.ZERO);

        // VENOM FANGS: paired descending fangs in front of the mouth.
        root.addOrReplaceChild("fangs", CubeListBuilder.create().texOffs(0, 0)
                        .addBox(-2.5F, 8.8F, -6.4F, 1.0F, 3.0F, 1.0F)
                        .addBox(-2.3F, 11.4F, -6.6F, 0.6F, 1.6F, 0.6F)
                        .addBox(1.5F, 8.8F, -6.4F, 1.0F, 3.0F, 1.0F)
                        .addBox(1.7F, 11.4F, -6.6F, 0.6F, 1.6F, 0.6F),
                PartPose.ZERO);

        // VENOM DROPS: emissive toxin beads hanging below the fangs.
        root.addOrReplaceChild("venom_drops", CubeListBuilder.create().texOffs(0, 0)
                        .addBox(-2.3F, 12.9F, -6.7F, 0.5F, 1.4F, 0.5F)
                        .addBox(1.8F, 12.9F, -6.7F, 0.5F, 1.4F, 0.5F),
                PartPose.ZERO);

        return LayerDefinition.create(mesh, 64, 64);
    }
}
