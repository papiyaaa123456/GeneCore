package com.genecore.foundation.ability;

/**
 * Platform-neutral executor contract for one ability. Implementations read the resolved phenotype
 * and parameters from the immutable {@link AbilityExecutionContext} and perform their gameplay
 * effect exclusively through the injected {@link AbilityHost}. They must never inspect raw genes.
 */
@FunctionalInterface
public interface AbilityExecutor {
    AbilityExecutionResult execute(AbilityExecutionContext context);
}
