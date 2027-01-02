package com.genecore.foundation.gene;

import java.util.List;
import java.util.Set;

import com.genecore.foundation.core.EnvironmentRequirement;
import com.genecore.foundation.core.GeneCategory;
import com.genecore.foundation.core.GeneEffect;
import com.genecore.foundation.core.ProductionCapability;

/**
 * Canonical immutable definition of a gene in the unified registry.
 *
 * <p>Required columns (fixed gene library, plan A): unique id, source species, functional category,
 * applicable species, conflicts (compatibility), gel band size/color, mutation candidacy, base
 * expression effects, appearance projection, production capability and environment needs. All
 * carried genes are expressed deterministically unless suppressed by a conflicting gene.</p>
 *
 * <p>The legacy {@code com.genecore.genecore.Gene} record is a thin adapter around this definition.</p>
 */
public record GeneDefinition(
        String id,
        String sourceSpecies,
        GeneCategory category,
        Set<String> compatibleSpecies,
        Set<String> conflicts,
        int bandSize,
        int bandColor,
        boolean mutationOnly,
        GeneMetadata metadata) {

    public GeneDefinition {
        id = normalize(id);
        sourceSpecies = sourceSpecies == null ? "" : sourceSpecies.trim();
        category = category == null ? GeneCategory.PHYSICAL : category;
        compatibleSpecies = compatibleSpecies == null ? Set.of() : Set.copyOf(compatibleSpecies);
        if (conflicts == null || conflicts.isEmpty()) {
            conflicts = Set.of();
        } else {
            java.util.LinkedHashSet<String> normalizedConflicts = new java.util.LinkedHashSet<>();
            for (String conflict : conflicts) {
                if (conflict != null && !conflict.isBlank()) {
                    normalizedConflicts.add(normalize(conflict));
                }
            }
            conflicts = Set.copyOf(normalizedConflicts);
        }
        metadata = metadata == null ? GeneMetadata.DEFAULT : metadata;
        // Production capabilities declared in metadata may omit sourceGene; fill it from the owner.
        boolean needsOwner = false;
        for (ProductionCapability capability : metadata.production()) {
            if (capability.sourceGene().isEmpty()) {
                needsOwner = true;
                break;
            }
        }
        if (needsOwner) {
            List<ProductionCapability> owned = new java.util.ArrayList<>(metadata.production().size());
            for (ProductionCapability capability : metadata.production()) {
                owned.add(capability.sourceGene().isEmpty()
                        ? new ProductionCapability(capability.id(), id, capability.proteinId(),
                                capability.outputItemId(), capability.outputCount(), capability.cycleTicks(),
                                capability.nutrientCost(), capability.environmentRequirementId())
                        : capability);
            }
            metadata = new GeneMetadata(metadata.mutationCandidate(),
                    metadata.effects(), metadata.appearanceTraits(), owned,
                    metadata.environment());
        }
    }

    public static GeneDefinition of(String id, String sourceSpecies, GeneCategory category,
            Set<String> compatibleSpecies, Set<String> conflicts,
            int bandSize, int bandColor, boolean mutationOnly, GeneMetadata metadata) {
        return new GeneDefinition(id, sourceSpecies, category, compatibleSpecies, conflicts,
                bandSize, bandColor, mutationOnly, metadata);
    }

    /** Core genes drop the {@code genecore:} prefix; external addon ids keep their own namespace. */
    public static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        if (trimmed.startsWith("genecore:")) {
            return trimmed.substring("genecore:".length());
        }
        return trimmed;
    }

    public String fullId() {
        return this.id.indexOf(':') >= 0 ? this.id : "genecore:" + this.id;
    }

    public String nameKey() {
        String full = fullId();
        int idx = full.indexOf(':');
        return "gene." + full.substring(0, idx) + "." + full.substring(idx + 1);
    }

    public String descriptionKey() {
        return nameKey() + ".desc";
    }

    public boolean isCompatibleWith(String speciesId) {
        return this.compatibleSpecies.isEmpty() || this.compatibleSpecies.contains(speciesId);
    }

    public boolean conflictsWith(String geneId) {
        return this.conflicts.contains(normalize(geneId));
    }

    /** Part of the mutation pool: mutation-only genes and explicitly flagged core/variant genes. */
    public boolean mutationCandidate() {
        return this.mutationOnly || this.metadata.mutationCandidate();
    }

    public List<GeneEffect> effects() {
        return this.metadata.effects();
    }

    public List<String> appearanceTraits() {
        return this.metadata.appearanceTraits();
    }

    public List<ProductionCapability> productionCapabilities() {
        return this.metadata.production();
    }

    public List<EnvironmentRequirement> environmentNeeds() {
        return this.metadata.environment();
    }

    public GenePhenotypeClass phenotypeClass() {
        return this.metadata.phenotypeClass();
    }

    /** True when this gene contributes visual appearance traits. */
    public boolean changesAppearance() {
        return this.metadata.phenotypeClass().changesAppearance();
    }

    /** True when this gene contributes functional effects, production or environment needs. */
    public boolean changesFunction() {
        return this.metadata.phenotypeClass().changesFunction();
    }

    /** Resolves the environment requirement referenced by a production capability (or {@code any}). */
    public EnvironmentRequirement environmentRequirement(String requirementId) {
        if (requirementId != null) {
            for (EnvironmentRequirement requirement : this.metadata.environment()) {
                if (requirement.id().equals(requirementId)) {
                    return requirement;
                }
            }
        }
        return EnvironmentRequirement.any();
    }

    /** Band vertical position in the electrophoresis gel, 0 = top (largest) .. 1 = bottom (smallest). */
    public float bandPosition() {
        float clamped = Math.max(100.0f, Math.min(1500.0f, this.bandSize));
        return 0.05f + (clamped - 100.0f) / 1400.0f * 0.90f;
    }
}
