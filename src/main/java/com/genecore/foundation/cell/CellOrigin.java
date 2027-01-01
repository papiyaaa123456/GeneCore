package com.genecore.foundation.cell;

/** Where a totipotent cell came from. Every origin keeps the original species (no cross-species work here). */
public enum CellOrigin {
    FERTILIZED_EGG,
    EMBRYO,
    REPROGRAMMED_SOMATIC;

    public static CellOrigin byName(String raw) {
        if (raw != null) {
            for (CellOrigin origin : values()) {
                if (origin.name().equalsIgnoreCase(raw.trim())) {
                    return origin;
                }
            }
        }
        return FERTILIZED_EGG;
    }
}
