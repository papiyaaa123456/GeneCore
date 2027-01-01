package com.genecore.api;

/**
 * A single mechanic hook. Returning {@code null} is treated as {@link MechanicResult#pass()}.
 * The hook may mutate {@link MechanicContext#data()} and/or call
 * {@link MechanicContext#setValue(Object)} before returning {@link MechanicResult#pass()}.
 */
@FunctionalInterface
public interface MechanicHook {
    MechanicResult apply(MechanicContext context);
}
