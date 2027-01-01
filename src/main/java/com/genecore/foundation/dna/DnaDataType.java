package com.genecore.foundation.dna;

import java.util.Locale;

/**
 * Stage 21: the three shapes one fixed {@code genecore:dna_sample_tube} item can carry. The item id never
 * changes; only the {@link DnaData} component distinguishes a single-gene sample from a designed
 * multi-gene combination or a complete genome copy.
 */
public enum DnaDataType {
    SINGLE_GENE("single_gene"),
    MULTI_GENE("multi_gene"),
    COMPLETE_GENOME("complete_genome");

    private final String id;

    DnaDataType(String id) {
        this.id = id;
    }

    public String id() {
        return this.id;
    }

    public static DnaDataType fromId(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String key = raw.trim().toLowerCase(Locale.ROOT);
        for (DnaDataType type : values()) {
            if (type.id.equals(key) || type.name().toLowerCase(Locale.ROOT).equals(key)) {
                return type;
            }
        }
        return null;
    }
}
