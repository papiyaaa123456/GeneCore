package com.genecore.foundation.phenotype;

import java.util.List;

/** Final vanilla-style status effect produced by the phenotype, including refresh duration. */
public record ResolvedMobEffect(String target, int amplifier, int durationTicks, int priority,
        List<String> sources) {
    public ResolvedMobEffect {
        target = target == null ? "" : target;
        amplifier = Math.max(0, Math.min(255, amplifier));
        durationTicks = Math.max(1, durationTicks);
        sources = sources == null ? List.of() : List.copyOf(sources);
    }
}
