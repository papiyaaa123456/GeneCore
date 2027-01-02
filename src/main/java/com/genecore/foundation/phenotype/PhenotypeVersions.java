package com.genecore.foundation.phenotype;

/**
 * Version stamps that participate in phenotype cache keys. They separate layer-specific
 * invalidation: effect rules, appearance configuration and species adapters can advance without
 * forcing unrelated caches to be rebuilt.
 */
public final class PhenotypeVersions {
    public static final int PHENOTYPE_SCHEMA = 1;

    private PhenotypeVersions() {
    }

    public record Snapshot(long effectRules, long appearance, long adapters, long contributors,
            long mechanics) {
    }

    public static Snapshot snapshot(long mechanicVersion) {
        return new Snapshot(EffectTypeRegistry.version(), AppearanceTraitRegistry.version(),
                AppearanceAdapterRegistry.version(), PhenotypeContributors.version(), mechanicVersion);
    }

    public static Snapshot current(long mechanicVersion) {
        return snapshot(mechanicVersion);
    }
}
