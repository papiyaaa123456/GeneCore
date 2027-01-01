package com.genecore.foundation.expression;

/**
 * Cache key of an expression result. Any genetic change (genome fingerprint), combination,
 * species, growth stage or explicit expression version bump produces a different key, so stale
 * entries can never be served.
 */
public record ExpressionCacheKey(String ownerId, int expressionVersion, String speciesId, String growthStage,
        String genomeFingerprint, String combinationId) {

    public ExpressionCacheKey {
        ownerId = ownerId == null ? "" : ownerId.trim();
        expressionVersion = Math.max(0, expressionVersion);
        speciesId = speciesId == null ? "" : speciesId.trim();
        growthStage = growthStage == null ? "" : growthStage.trim();
        genomeFingerprint = genomeFingerprint == null ? "" : genomeFingerprint;
        combinationId = combinationId == null ? "" : combinationId.trim();
    }

    public static ExpressionCacheKey of(String ownerId, ExpressionInput input) {
        ExpressionInput safe = input == null ? ExpressionInput.of("", null, ExpressionInput.DEFAULT_STAGE, 1.0f) : input;
        return new ExpressionCacheKey(ownerId, safe.expressionVersion(), safe.speciesId(), safe.growthStage(),
                safe.genome().fingerprint(), safe.combinationId());
    }
}
