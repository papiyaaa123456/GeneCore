package com.genecore.foundation.biology;

import java.util.Locale;

/**
 * Stage 21 natural RNA type definition. Every registered protein has exactly one natural RNA type
 * whose source gene is the protein's source gene. RNA data is temporary internal device/expression
 * data; it is never required to exist as a bulk item.
 */
public record RnaType(String id, String categoryTag, String sourceGeneId, String proteinId, int ttlTicks,
        String transcriptionInfo) {
    public static final String NAMESPACE_PREFIX = "genecore:rna_type/";

    public RnaType {
        id = normalizeId(id);
        categoryTag = categoryTag == null ? "" : categoryTag.trim().toLowerCase(Locale.ROOT);
        sourceGeneId = com.genecore.foundation.gene.GeneRegistry.normalize(sourceGeneId);
        proteinId = proteinId == null ? "" : proteinId.trim();
        ttlTicks = Math.max(1, ttlTicks);
        transcriptionInfo = transcriptionInfo == null ? "" : transcriptionInfo.trim();
    }

    public static String normalizeId(String raw) {
        if (raw == null) {
            return "";
        }
        String key = raw.trim().toLowerCase(Locale.ROOT);
        if (key.startsWith(NAMESPACE_PREFIX)) {
            key = key.substring(NAMESPACE_PREFIX.length());
        } else if (key.startsWith("genecore:")) {
            key = key.substring("genecore:".length());
        }
        if (key.startsWith("rna_type/")) {
            key = key.substring("rna_type/".length());
        } else if (key.startsWith("rna/")) {
            key = key.substring("rna/".length());
        }
        return key;
    }

    public String fullId() {
        return NAMESPACE_PREFIX + this.id;
    }

    public String nameKey() {
        return "rna.genecore.type." + this.id;
    }
}
