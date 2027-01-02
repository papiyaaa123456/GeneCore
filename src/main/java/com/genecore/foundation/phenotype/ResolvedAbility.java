package com.genecore.foundation.phenotype;

import java.util.List;

/**
 * Final ability entry. {@code expressed} records that the genotype grants the ability;
 * {@code executable} records that a concrete runtime executor is registered and wired. A string
 * id alone never claims to be executable.
 */
public record ResolvedAbility(String id, boolean expressed, boolean executable, String executorId,
        String displayKey, List<String> sources, String diagnostic) {
    public ResolvedAbility {
        id = id == null ? "" : id;
        executable = expressed && executable;
        executorId = executorId == null ? "" : executorId;
        displayKey = displayKey == null ? "" : displayKey;
        sources = sources == null ? List.of() : List.copyOf(sources);
        diagnostic = diagnostic == null ? "" : diagnostic;
    }

    /** True only when the ability is expressed and a concrete runtime executor is wired. */
    public boolean executedByExecutor() {
        return this.expressed && this.executable && !this.executorId.isEmpty();
    }
}
