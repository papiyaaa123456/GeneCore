package com.genecore.foundation.phenotype;

import java.util.List;
import java.util.Locale;

/** Immutable context passed to phenotype contributors and resolvers. */
public record PhenotypeContext(String speciesId, String growthStage, float growthFactor,
        String combinationId, List<String> activeGenes) {
    public PhenotypeContext {
        speciesId = speciesId == null ? "" : speciesId.trim();
        growthStage = growthStage == null || growthStage.isBlank()
                ? "adult" : growthStage.trim().toLowerCase(Locale.ROOT);
        growthFactor = Float.isNaN(growthFactor) ? 1.0f : Math.max(0.0f, Math.min(2.0f, growthFactor));
        combinationId = combinationId == null ? "" : combinationId.trim();
        activeGenes = activeGenes == null ? List.of() : List.copyOf(activeGenes);
    }

    public boolean isJuvenile() {
        return "juvenile".equals(this.growthStage) || "baby".equals(this.growthStage)
                || this.growthStage.startsWith("juvenile");
    }

    public boolean isAdult() {
        return "adult".equals(this.growthStage);
    }
}
