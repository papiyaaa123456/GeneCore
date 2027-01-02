package com.genecore.foundation.phenotype;

import java.util.Locale;

/** Deterministic combination rule for contributions of the same effect type + target. */
public enum EffectCombineRule {
    /** Sum all contribution amounts. */
    ADD,
    /** Multiply the base by (1 + amount) for each contribution. */
    MULTIPLY,
    /** Keep only the highest-priority contribution (ties resolved by later sequence). */
    OVERRIDE,
    /** Keep a single contribution (first by priority/sequence) and ignore further duplicates. */
    UNIQUE,
    /** Keep the maximum amount. */
    MAX,
    /** Keep the minimum amount. */
    MIN;

    private final String id = name().toLowerCase(Locale.ROOT);

    public String id() {
        return this.id;
    }

    public static EffectCombineRule parse(String raw, EffectCombineRule fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String key = raw.trim().toLowerCase(Locale.ROOT).replace('-', '_');
        for (EffectCombineRule rule : values()) {
            if (rule.id.equals(key) || rule.name().equalsIgnoreCase(key)) {
                return rule;
            }
        }
        return fallback;
    }
}
