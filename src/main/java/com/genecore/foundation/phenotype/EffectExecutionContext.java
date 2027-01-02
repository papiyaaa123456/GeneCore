package com.genecore.foundation.phenotype;

import java.util.Map;

/** Platform-neutral context handed to a registered custom effect executor. */
public record EffectExecutionContext(Object platformContext, Map<String, Object> data) {
    public EffectExecutionContext {
        data = data == null ? Map.of() : Map.copyOf(data);
    }
}
