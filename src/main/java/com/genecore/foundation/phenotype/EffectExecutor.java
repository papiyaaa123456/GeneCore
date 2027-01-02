package com.genecore.foundation.phenotype;

/** Functional executor for one resolved custom effect type. */
@FunctionalInterface
public interface EffectExecutor {
    void execute(EffectExecutionContext context, ResolvedEffect effect);
}
