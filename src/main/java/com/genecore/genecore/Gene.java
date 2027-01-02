package com.genecore.genecore;

import java.util.Set;

import com.genecore.api.MechanicPoint;
import com.genecore.extension.ExtensionHooks;
import com.genecore.foundation.core.EnvironmentRequirement;
import com.genecore.foundation.core.GeneCategory;
import com.genecore.foundation.core.GeneEffect;
import com.genecore.foundation.core.ProductionCapability;
import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.gene.GeneMetadata;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * Static definition of a gene. Genes are species-agnostic: a gene extracted from one species can be
 * introduced into any compatible living entity and is expressed through {@link ExpressionEngine}.
 *
 * <p>Stage 19: the record is a thin adapter around the foundation {@link GeneDefinition}. All
 * extended metadata (base expression effects, appearance, production capabilities, environment
 * needs) lives in {@code metadata} and is registered into the unified {@code GeneRegistry}.</p>
 *
 * @param id                 path id inside the {@code genecore} namespace, e.g. {@code chicken_feather}
 * @param sourceSpecies      full entity type id of the species the gene was originally discovered in,
 *                           or {@code genecore:mutation} for mutation-only genes
 * @param type               functional category
 * @param compatibleSpecies  entity type ids that can host the gene; empty means all species
 * @param conflicts          ids of genes that cannot be expressed at the same time
 * @param bandSize           fragment length in base pairs (used for electrophoresis band position)
 * @param bandColor          RGB colour of the electrophoresis band
 * @param mutation           true if the gene can only appear through random mutation
 * @param metadata           foundation metadata (effects, appearance, production...)
 */
public record Gene(
        String id,
        String sourceSpecies,
        GeneType type,
        Set<String> compatibleSpecies,
        Set<String> conflicts,
        int bandSize,
        int bandColor,
        boolean mutation,
        GeneMetadata metadata) {

    public Gene {
        compatibleSpecies = Set.copyOf(compatibleSpecies);
        conflicts = Set.copyOf(conflicts);
        metadata = metadata == null ? GeneMetadata.DEFAULT : withOwner(id, metadata);
    }

    /** Convenience constructor for genes without extended metadata. */
    public Gene(String id, String sourceSpecies, GeneType type, Set<String> compatibleSpecies,
            Set<String> conflicts, int bandSize, int bandColor, boolean mutation) {
        this(id, sourceSpecies, type, compatibleSpecies, conflicts, bandSize, bandColor, mutation,
                GeneMetadata.DEFAULT);
    }

    /** Production capabilities declared in metadata omit their owner; fill it in once here. */
    private static GeneMetadata withOwner(String geneId, GeneMetadata source) {
        boolean needsOwner = false;
        for (ProductionCapability capability : source.production()) {
            if (capability.sourceGene().isEmpty()) {
                needsOwner = true;
                break;
            }
        }
        if (!needsOwner) {
            return source;
        }
        java.util.List<ProductionCapability> owned = new java.util.ArrayList<>(source.production().size());
        for (ProductionCapability capability : source.production()) {
            owned.add(capability.sourceGene().isEmpty()
                    ? new ProductionCapability(capability.id(), geneId, capability.proteinId(),
                            capability.outputItemId(), capability.outputCount(), capability.cycleTicks(),
                            capability.nutrientCost(), capability.environmentRequirementId())
                    : capability);
        }
        return new GeneMetadata(source.mutationCandidate(), source.effects(),
                source.appearanceTraits(), owned, source.environment());
    }

    /** Returns a copy carrying the given extended metadata. */
    public Gene withMetadata(GeneMetadata newMetadata) {
        return new Gene(this.id, this.sourceSpecies, this.type,
                this.compatibleSpecies, this.conflicts, this.bandSize, this.bandColor,
                this.mutation, newMetadata);
    }

    /** Foundation category of this gene (one-to-one with {@link GeneType}). */
    public GeneCategory category() {
        return GeneCategory.fromLegacyName(this.type == null ? null : this.type.name());
    }

    /** Builds the canonical foundation definition of this gene (with metadata and owner-filled capabilities). */
    public GeneDefinition definition() {
        return GeneDefinition.of(this.id, this.sourceSpecies, this.category(),
                this.compatibleSpecies, this.conflicts, this.bandSize, this.bandColor,
                this.mutation, this.metadata);
    }

    public java.util.List<GeneEffect> effects() {
        return this.metadata.effects();
    }

    public java.util.List<String> appearanceTraits() {
        return this.metadata.appearanceTraits();
    }

    public java.util.List<ProductionCapability> productionCapabilities() {
        return this.definition().productionCapabilities();
    }

    public java.util.List<EnvironmentRequirement> environmentNeeds() {
        return this.metadata.environment();
    }

    public com.genecore.foundation.gene.GenePhenotypeClass phenotypeClass() {
        return this.metadata.phenotypeClass();
    }

    public boolean changesAppearance() {
        return this.phenotypeClass().changesAppearance();
    }

    public boolean changesFunction() {
        return this.phenotypeClass().changesFunction();
    }

    public ResourceLocation rl() {
        String full = this.fullId();
        int separator = full.indexOf(':');
        return ResourceLocation.fromNamespaceAndPath(full.substring(0, separator), full.substring(separator + 1));
    }

    /** Full id, e.g. {@code genecore:chicken_feather} or {@code addon:custom_gene}. */
    public String fullId() {
        return this.id.indexOf(':') >= 0 ? this.id : "genecore:" + this.id;
    }

    public boolean isCompatibleWith(String speciesId) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("gene", this.fullId());
        data.put("species", speciesId == null ? "" : speciesId);
        return ExtensionHooks.booleanMechanicLazy(MechanicPoint.GENE_COMPATIBILITY, this.fullId(), data,
                () -> com.genecore.foundation.adaptation.CreatureAdaptationService
                        .geneCompatibility(this.fullId(), speciesId, this.compatibleSpecies).compatible(),
                false, false);
    }

    public boolean conflictsWith(String geneId) {
        if (geneId == null) {
            return false;
        }
        String target = GeneDefinition.normalize(geneId);
        for (String conflict : this.conflicts) {
            if (GeneDefinition.normalize(conflict).equals(target)) {
                return true;
            }
        }
        return false;
    }

    /** Translation key for the gene name. */
    public String nameKey() {
        String full = this.fullId();
        int separator = full.indexOf(':');
        return "gene." + full.substring(0, separator) + "." + full.substring(separator + 1);
    }

    /** Translation key for the gene description. */
    public String descriptionKey() {
        return nameKey() + ".desc";
    }

    /** Translation key for the source species (or "mutation"). */
    public String sourceKey() {
        return "species." + this.sourceSpecies.replace(':', '.').replace('/', '.');
    }

    /** Band vertical position in the gel, 0 = top (largest fragments) .. 1 = bottom (smallest). */
    public float bandPosition() {
        // 100 bp -> 0.05, 1500 bp -> 0.95
        float clamped = Math.max(100.0f, Math.min(1500.0f, this.bandSize));
        return 0.05f + (clamped - 100.0f) / 1400.0f * 0.90f;
    }
}
