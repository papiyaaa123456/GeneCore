package com.genecore.genecore;

import java.util.Locale;

/**
 * Functional category of a gene. Purely data; behaviour is implemented by {@link ExpressionEngine}.
 */
public enum GeneType {
    PHYSICAL("physical"),
    PRODUCTION("production"),
    BEHAVIOR("behavior"),
    METABOLIC("metabolic"),
    MUTATION("mutation");

    private final String key;

    GeneType(String key) {
        this.key = key;
    }

    public String key() {
        return this.key;
    }

    public String translationKey() {
        return "gene_type.genecore." + this.key;
    }

    public static GeneType byKey(String key) {
        for (GeneType type : values()) {
            if (type.key.equals(key.toLowerCase(Locale.ROOT))) {
                return type;
            }
        }
        return PHYSICAL;
    }
}
