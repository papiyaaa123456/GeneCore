package com.genecore.client;

import javax.annotation.Nullable;

import com.genecore.GeneCore;
import com.genecore.foundation.phenotype.ResolvedAppearance;
import com.genecore.genecore.GeneticProfile;
import com.genecore.genecore.PhenotypeRuntime;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

/**
 * Selects the host skin from the resolved appearance result. Species skin rules live in the
 * species appearance adapter registry; this renderer adapter only maps the chosen texture key to a
 * resource location and never checks gene ids or entity classes.
 */
public final class CreatureTextures {
    public static final ResourceLocation FEATHERED_SHEEP = GeneCore.rl("textures/entity/feathered_sheep.png");
    public static final ResourceLocation PRISM_CHICKEN = GeneCore.rl("textures/entity/prism_chicken.png");
    public static final ResourceLocation PLUMED_COW = GeneCore.rl("textures/entity/plumed_cow.png");
    public static final ResourceLocation MUTANT_SHEEP = GeneCore.rl("textures/entity/mutant_sheep.png");
    public static final ResourceLocation CRYSTAL_CHICKEN = GeneCore.rl("textures/entity/crystal_chicken.png");
    public static final ResourceLocation CRYSTAL_SHEEP = GeneCore.rl("textures/entity/crystal_sheep.png");
    public static final ResourceLocation ARMORED_COW = GeneCore.rl("textures/entity/armored_cow.png");
    public static final ResourceLocation LUMINOUS_CHICKEN = GeneCore.rl("textures/entity/luminous_chicken.png");
    public static final ResourceLocation THORN_COW = GeneCore.rl("textures/entity/thorn_cow.png");
    public static final ResourceLocation FROST_CRYSTAL_SHEEP = GeneCore.rl("textures/entity/frost_crystal_sheep.png");

    private CreatureTextures() {
    }

    @Nullable
    public static ResourceLocation skinFor(LivingEntity entity, GeneticProfile profile) {
        if (entity == null || profile == null || profile.isEmpty()) {
            return null;
        }
        ResolvedAppearance appearance = PhenotypeRuntime.of(entity, profile).appearance();
        String textureKey = appearance.skinTexture();
        if (textureKey == null || textureKey.isBlank()) {
            return null;
        }
        return ResourceLocation.tryParse(textureKey);
    }
}
