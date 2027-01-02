package com.genecore.foundation.phenotype;

import java.util.List;

/** Supplies synthetic contributions (for example curated gene combinations) to the resolver. */
@FunctionalInterface
public interface PhenotypeContributor {
    List<EffectContribution> contribute(PhenotypeContext context);
}
