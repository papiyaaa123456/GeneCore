package com.genecore.genecore;

import javax.annotation.Nullable;

import com.genecore.foundation.phenotype.ResolvedAppearance;
import com.genecore.foundation.phenotype.ResolvedPhenotype;
import com.genecore.registry.ModAttachments;

import net.minecraft.world.entity.LivingEntity;

/**
 * Legacy read-only projection of {@link ResolvedAppearance} for models/renderers that still query
 * individual visual flags. It performs no gene-id checks: every field is copied from the resolved
 * appearance result (trait definitions + species adapter produced it).
 */
public record MobAppearance(
        boolean crystal,
        boolean armor,
        boolean heavyArmor,
        boolean horn,
        boolean spike,
        boolean glow,
        boolean feather,
        boolean giant,
        boolean hide,
        boolean luminous,
        boolean thorn,
        boolean frost,
        boolean bioluminescence,
        boolean toxicSpines,
        boolean miniature,
        boolean slender,
        boolean claws,
        boolean fins,
        boolean translucent,
        boolean silk,
        boolean tailClub,
        boolean venomFangs,
        int crystalPrimary,
        int crystalAccent,
        int glowColor,
        float bodyScale,
        GrowthStage stage) {

    /** Adult giant size hard cap; growth-stage scaling can only lower it, never exceed it. */
    public static final float MAX_BODY_SCALE = 1.40F;
    /** Adult miniature floor so tiny creatures remain readable and never vanish. */
    public static final float MINIATURE_MIN_SCALE = 0.55F;

    public static final MobAppearance NONE = new MobAppearance(false, false, false, false, false, false, false,
            false, false, false, false, false, false, false, false, false, false, false, false, false, false,
            false, 0xFF7DE3FF, 0xFF38BDF8, 0xFFB8F5FF, 1.0F, GrowthStage.ADULT);

    public static MobAppearance of(LivingEntity entity) {
        if (entity == null || !entity.hasData(ModAttachments.GENETIC_PROFILE.get())) {
            return NONE;
        }
        return from(entity, entity.getData(ModAttachments.GENETIC_PROFILE.get()));
    }

    public static MobAppearance from(LivingEntity entity, @Nullable GeneticProfile profile) {
        if (entity == null || profile == null || profile.isEmpty()) {
            return NONE;
        }
        ResolvedPhenotype phenotype = PhenotypeRuntime.of(entity, profile);
        ResolvedAppearance a = phenotype.appearance();
        if (a.isEmpty() && !a.hasFlag("horn") && !a.hasFlag("heavyArmor")) {
            return NONE;
        }
        GrowthStage stage = GrowthSystem.stageOrAdult(entity);
        boolean slender = a.hasFlag("slender") && a.hasCapability("body_proportion");
        return new MobAppearance(
                a.hasFlag("crystal"), a.hasFlag("armor"), a.hasFlag("heavyArmor"), a.hasFlag("horn"),
                a.hasFlag("spike"), a.hasFlag("glow"), a.hasFlag("feather"), a.hasFlag("giant"),
                a.hasFlag("hide"), a.hasFlag("luminous"), a.hasFlag("thorn"), a.hasFlag("frost"),
                a.hasFlag("bioluminescence"), a.hasFlag("toxicSpines"), a.hasFlag("miniature"), slender,
                a.hasFlag("claws"), a.hasFlag("fins"), a.hasFlag("translucent"), a.hasFlag("silk"),
                a.hasFlag("tailClub"), a.hasFlag("venomFangs"), a.primaryColor(), a.accentColor(),
                a.glowColor(), a.bodyScale(), stage);
    }

    /** Non-uniform horizontal body scale: hollow bones make the frame narrower. */
    public float scaleX() {
        return this.bodyScale * (this.slender ? 0.72F : 1.0F);
    }

    /** Taller slender frame; giant/miniature remain the base uniform scale. */
    public float scaleY() {
        return this.bodyScale * (this.slender ? 1.12F : 1.0F);
    }

    /** Slightly compressed depth keeps the slender silhouette readable from the side. */
    public float scaleZ() {
        return this.bodyScale * (this.slender ? 0.78F : 1.0F);
    }

    public float maxScale() {
        return Math.max(this.scaleX(), Math.max(this.scaleY(), this.scaleZ()));
    }

    public boolean hasAnyFeature() {
        return this.crystal || this.armor || this.horn || this.spike || this.glow || this.feather || this.giant
                || this.hide || this.luminous || this.thorn || this.frost || this.bioluminescence || this.toxicSpines
                || this.miniature || this.slender || this.claws || this.fins || this.translucent || this.silk
                || this.tailClub || this.venomFangs;
    }

    /** Whether a gene needs the generic world-space accessory geometry layer. */
    public boolean hasAccessoryGeometry() {
        return this.crystal || this.armor || this.horn || this.spike || this.glow || this.feather
                || this.hide || this.luminous || this.thorn || this.frost || this.bioluminescence
                || this.toxicSpines || this.claws || this.fins || this.silk || this.tailClub
                || this.venomFangs;
    }
}
