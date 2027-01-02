package com.genecore.foundation.phenotype;

import java.util.List;

/**
 * One final attribute modifier after contribution merging and growth scaling.
 *
 * @param target    attribute target key, e.g. {@code movement_speed}, {@code max_health}
 * @param operation {@code add_value} or {@code add_multiplied_base}
 * @param amount    final numeric amount
 * @param priority  highest priority among contributing sources
 * @param sources   contributing gene / contributor ids in deterministic order
 */
public record ResolvedAttributeEffect(String target, String operation, float amount, int priority,
        List<String> sources, String note) {
    public static final String ADD_VALUE = "add_value";
    public static final String ADD_MULTIPLIED_BASE = "add_multiplied_base";

    public ResolvedAttributeEffect {
        target = target == null ? "" : target;
        operation = ADD_MULTIPLIED_BASE.equalsIgnoreCase(operation) ? ADD_MULTIPLIED_BASE : ADD_VALUE;
        priority = priority;
        sources = sources == null ? List.of() : List.copyOf(sources);
        note = note == null ? "" : note;
    }

    public boolean isMultipliedBase() {
        return ADD_MULTIPLIED_BASE.equals(this.operation);
    }
}
