package com.genecore.foundation.mutation;

/**
 * Why a mutation roll happened. The source only scales the chance - it never selects, weights or
 * restricts which gene mutates, and there are no rarity tiers (Stage 20 rule).
 */
public enum MutationSource {
    /** Wild / natural mutation roll. */
    NATURAL("natural", 1.0D),
    /** Breeding mutation roll. */
    BREEDING("breeding", 1.0D),
    /** Mutation caused by gene editing. */
    GENE_EDITING("gene_editing", 1.0D),
    /** Mutagen chamber periodic cycle (higher frequency, no direction). */
    MUTAGEN_CYCLE("mutagen_cycle", 3.0D),
    /** Mutagen chamber active mutagenisation cycle (highest frequency, no direction). */
    MUTAGEN_ACTIVE("mutagen_active", 5.0D);

    private final String id;
    private final double chanceMultiplier;

    MutationSource(String id, double chanceMultiplier) {
        this.id = id;
        this.chanceMultiplier = chanceMultiplier;
    }

    public String id() {
        return this.id;
    }

    public double chanceMultiplier() {
        return this.chanceMultiplier;
    }

    public static MutationSource byId(String raw) {
        if (raw != null) {
            for (MutationSource source : values()) {
                if (source.id.equalsIgnoreCase(raw.trim()) || source.name().equalsIgnoreCase(raw.trim())) {
                    return source;
                }
            }
        }
        return NATURAL;
    }
}
