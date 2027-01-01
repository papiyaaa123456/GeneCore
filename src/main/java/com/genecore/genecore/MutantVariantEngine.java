package com.genecore.genecore;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import javax.annotation.Nullable;

import com.genecore.entities.FrostCrystalSheepEntity;
import com.genecore.entities.LuminousChickenEntity;
import com.genecore.entities.ThornCowEntity;
import com.genecore.registry.ModAttachments;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.LivingEntity;

/**
 * Server-authoritative, data-driven variant classification. Native variants are identified by
 * their dedicated entity type; legacy vanilla animals still classify through a synced
 * {@link GeneticProfile} expressing a trigger gene. Pure-Java classification is shared by
 * gameplay, codex, archive and tests; no random rolls live here and no client code decides a variant.
 */
public final class MutantVariantEngine {
    public static final String SOURCE_SCANNER = "scanner";
    public static final String SOURCE_ARCHIVE = "archive";
    public static final String SOURCE_MUTANT_EGG = "mutant_creature_egg";
    public static final String SOURCE_MUTATION_CATALYST = MutationRiskEngine.SOURCE_MUTATION_CATALYST;

    private MutantVariantEngine() {
    }

    /**
     * Classifies a variant from a species id and a collection of expressed/active gene ids.
     * Native species match by id; legacy vanilla hosts match by active trigger genes. Order is
     * fixed: each species maps to one variant.
     */
    @Nullable
    public static MutantVariant variantFor(String speciesId, Collection<String> activeGenes) {
        if (speciesId == null) {
            return null;
        }
        // Native mutant species: the entity type itself defines the variant regardless of edits.
        if (GeneCatalog.SPECIES_LUMINOUS_CHICKEN.equals(speciesId)) {
            return MutantVariant.LUMINOUS_CHICKEN;
        }
        if (GeneCatalog.SPECIES_THORN_COW.equals(speciesId)) {
            return MutantVariant.THORN_COW;
        }
        if (GeneCatalog.SPECIES_FROST_CRYSTAL_SHEEP.equals(speciesId)) {
            return MutantVariant.FROST_CRYSTAL_SHEEP;
        }
        if (activeGenes == null || activeGenes.isEmpty()) {
            return null;
        }
        Set<String> normalized = normalize(activeGenes);
        if (GeneCatalog.SPECIES_CHICKEN.equals(speciesId) && normalized.contains(GeneCatalog.LUMINOUS)) {
            return MutantVariant.LUMINOUS_CHICKEN;
        }
        if (GeneCatalog.SPECIES_COW.equals(speciesId) && normalized.contains(GeneCatalog.THORN_ARMOR)) {
            return MutantVariant.THORN_COW;
        }
        if (GeneCatalog.SPECIES_SHEEP.equals(speciesId) && normalized.contains(GeneCatalog.FROST_ADAPTATION)) {
            return MutantVariant.FROST_CRYSTAL_SHEEP;
        }
        return null;
    }

    /**
     * Genotype-level helper for embryos, samples and archive entries. All trigger genes are
     * non-conflicting with each other, so carrying a compatible trigger gene predicts
     * the same variant as {@link #variantFor(String, Collection)} once the creature is alive.
     */
    @Nullable
    public static MutantVariant variantForGenotype(String speciesId, Collection<String> genes) {
        return variantFor(speciesId, genes);
    }

    /** Live entity classification: native species match by type; legacy vanilla hosts by active genes. */
    @Nullable
    public static MutantVariant variantOf(@Nullable LivingEntity entity) {
        if (entity == null) {
            return null;
        }
        if (entity instanceof LuminousChickenEntity) {
            return MutantVariant.LUMINOUS_CHICKEN;
        }
        if (entity instanceof ThornCowEntity) {
            return MutantVariant.THORN_COW;
        }
        if (entity instanceof FrostCrystalSheepEntity) {
            return MutantVariant.FROST_CRYSTAL_SHEEP;
        }
        if (!entity.hasData(ModAttachments.GENETIC_PROFILE.get())) {
            return null;
        }
        GeneticProfile profile = entity.getData(ModAttachments.GENETIC_PROFILE.get());
        if (profile.isEmpty()) {
            return null;
        }
        String species = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
        return variantFor(species, profile.activeGeneIds());
    }

    public static boolean isVariant(@Nullable LivingEntity entity) {
        return variantOf(entity) != null;
    }

    /** Normalizes aliases and drops unknown/duplicate gene ids while keeping deterministic order. */
    public static Set<String> normalize(Collection<String> genes) {
        Set<String> out = new LinkedHashSet<>();
        if (genes != null) {
            for (String raw : genes) {
                Gene gene = GeneCatalog.get(raw);
                if (gene != null) {
                    out.add(gene.id());
                }
            }
        }
        return out;
    }

    /** All variants in deterministic declaration order. */
    public static List<MutantVariant> all() {
        return List.of(MutantVariant.values());
    }
}
