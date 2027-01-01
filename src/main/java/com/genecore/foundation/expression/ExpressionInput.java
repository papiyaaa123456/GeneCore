package com.genecore.foundation.expression;

import com.genecore.foundation.gene.Genome;

/**
 * Immutable input of one gene expression evaluation: species, genome (alleles),
 * growth stage / factor, active combination id and the expression version counter.
 *
 * <p>The expression version is not part of the genetic data itself: it is a monotonic counter the
 * animal data bumps on every genetic change (edit, mutation, growth stage
 * change) and is used as the cache invalidation key.</p>
 */
public record ExpressionInput(String speciesId, Genome genome, String growthStage, float growthFactor,
        String combinationId, int expressionVersion) {

    public static final String DEFAULT_STAGE = "adult";

    public ExpressionInput {
        speciesId = speciesId == null ? "" : speciesId.trim();
        genome = genome == null ? Genome.empty() : genome;
        growthStage = growthStage == null || growthStage.isBlank() ? DEFAULT_STAGE : growthStage.trim();
        growthFactor = Float.isNaN(growthFactor) ? 1.0f : Math.max(0.0f, Math.min(2.0f, growthFactor));
        combinationId = combinationId == null ? "" : combinationId.trim();
        expressionVersion = Math.max(0, expressionVersion);
    }

    public static ExpressionInput of(String speciesId, Genome genome, String growthStage, float growthFactor) {
        return new ExpressionInput(speciesId, genome, growthStage, growthFactor, "", 0);
    }

    public static ExpressionInput of(String speciesId, Genome genome, String growthStage, float growthFactor,
            String combinationId, int expressionVersion) {
        return new ExpressionInput(speciesId, genome, growthStage, growthFactor, combinationId, expressionVersion);
    }

    public ExpressionInput withGenome(Genome newGenome) {
        return new ExpressionInput(this.speciesId, newGenome, this.growthStage, this.growthFactor,
                this.combinationId, this.expressionVersion);
    }

    public ExpressionInput withVersion(int version) {
        return new ExpressionInput(this.speciesId, this.genome, this.growthStage, this.growthFactor,
                this.combinationId, version);
    }

    public ExpressionInput withStage(String stage, float factor) {
        return new ExpressionInput(this.speciesId, this.genome, stage, factor, this.combinationId,
                this.expressionVersion);
    }
}
