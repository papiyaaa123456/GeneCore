package com.genecore.foundation.phenotype;

import java.util.List;

/**
 * Strategy that turns all contributions of one {@code (type, target)} group into one resolved
 * numeric effect. Addons may register custom combiners through the addon API.
 */
@FunctionalInterface
public interface EffectCombiner {
    ResolvedEffect combine(String typeId, String target, List<EffectContribution> contributions,
            EffectTypeSpec spec, List<PhenotypeDiagnostic> diagnostics);
}
