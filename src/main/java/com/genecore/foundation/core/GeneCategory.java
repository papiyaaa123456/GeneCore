package com.genecore.foundation.core;

import java.util.Locale;

/**
 * Functional category of a gene. Mirrors the legacy {@code GeneType} enum one-to-one so existing
 * tooltips/codex pages render the same Chinese/English labels, but lives in the pure foundation
 * core so no foundation module needs to reference the legacy enum.
 */
public enum GeneCategory {
    PHYSICAL,
    PRODUCTION,
    BEHAVIOR,
    METABOLIC,
    MUTATION;

    public static GeneCategory fromLegacyName(String legacyName) {
        if (legacyName == null || legacyName.isBlank()) {
            return PHYSICAL;
        }
        for (GeneCategory category : values()) {
            if (category.name().equalsIgnoreCase(legacyName.trim())) {
                return category;
            }
        }
        return PHYSICAL;
    }

    public String id() {
        return this.name().toLowerCase(Locale.ROOT);
    }
}
