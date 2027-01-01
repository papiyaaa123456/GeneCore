package com.genecore.foundation.dna;

/**
 * Stage 21 replicator tiers. The basic device can only copy a single-gene DNA sample; the advanced
 * device can also copy multi-gene combinations and complete genomes.
 */
public enum DnaCopyTier {
    BASIC_SINGLE_ONLY("basic"),
    ADVANCED_MULTI_AND_GENOME("advanced");

    private final String id;

    DnaCopyTier(String id) {
        this.id = id;
    }

    public String id() {
        return this.id;
    }

    public boolean canCopy(DnaData data) {
        if (data == null || data.isEmpty()) {
            return false;
        }
        if (this == ADVANCED_MULTI_AND_GENOME) {
            return data.type() == DnaDataType.SINGLE_GENE || data.type() == DnaDataType.MULTI_GENE
                    || data.type() == DnaDataType.COMPLETE_GENOME;
        }
        return data.isSingleGene();
    }

    public boolean acceptsSingleGeneOnly() {
        return this == BASIC_SINGLE_ONLY;
    }
}
