package com.genecore.client;

import javax.annotation.Nullable;

import com.genecore.GeneCore;
import com.genecore.genecore.GeneCatalog;
import com.genecore.genecore.GeneticProfile;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

/**
 * Selects the creature skin (vanilla 64x32 UV layout) for an entity based on its species and the
 * active genes. Returns null when the vanilla skin should be kept.
 */
public final class CreatureTextures {
    public static final ResourceLocation FEATHERED_SHEEP = GeneCore.rl("textures/entity/feathered_sheep.png");
    public static final ResourceLocation PRISM_CHICKEN = GeneCore.rl("textures/entity/prism_chicken.png");
    public static final ResourceLocation PLUMED_COW = GeneCore.rl("textures/entity/plumed_cow.png");
    public static final ResourceLocation MUTANT_SHEEP = GeneCore.rl("textures/entity/mutant_sheep.png");
    public static final ResourceLocation CRYSTAL_CHICKEN = GeneCore.rl("textures/entity/crystal_chicken.png");
    public static final ResourceLocation CRYSTAL_SHEEP = GeneCore.rl("textures/entity/crystal_sheep.png");
    public static final ResourceLocation ARMORED_COW = GeneCore.rl("textures/entity/armored_cow.png");
    // Stage 13 transgenic variants (64x32 art textures; IDs preserved from earlier stages).
    public static final ResourceLocation LUMINOUS_CHICKEN = GeneCore.rl("textures/entity/luminous_chicken.png");
    public static final ResourceLocation THORN_COW = GeneCore.rl("textures/entity/thorn_cow.png");
    public static final ResourceLocation FROST_CRYSTAL_SHEEP = GeneCore.rl("textures/entity/frost_crystal_sheep.png");

    private CreatureTextures() {
    }

    @Nullable
    public static ResourceLocation skinFor(LivingEntity entity, GeneticProfile profile) {
        EntityType<?> type = entity.getType();
        if (type == EntityType.SHEEP) {
            if (profile.isAppearanceActive(GeneCatalog.CHICKEN_FEATHER)) {
                return FEATHERED_SHEEP;
            }
            if (profile.isAppearanceActive(GeneCatalog.BIOLUMINESCENCE)) {
                return MUTANT_SHEEP;
            }
        } else if (type == EntityType.CHICKEN) {
            if (profile.isAppearanceActive(GeneCatalog.BIOLUMINESCENCE)) {
                return PRISM_CHICKEN;
            }
        } else if (type == EntityType.COW) {
            if (profile.isAppearanceActive(GeneCatalog.CHICKEN_FEATHER)) {
                return PLUMED_COW;
            }
        }
        return null;
    }
}
