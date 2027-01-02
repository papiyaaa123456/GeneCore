package com.genecore.foundation.phenotype;

import java.util.List;

/** Generic resolved numeric effect for addon-defined effect types (and internal reuse). */
public record ResolvedEffect(String typeId, String target, float value, EffectCombineRule rule,
        int priority, List<String> sources, String note) {
    public ResolvedEffect {
        typeId = typeId == null ? "" : typeId;
        target = target == null ? "" : target;
        rule = rule == null ? EffectCombineRule.ADD : rule;
        sources = sources == null ? List.of() : List.copyOf(sources);
        note = note == null ? "" : note;
    }
}
