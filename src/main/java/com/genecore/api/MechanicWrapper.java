package com.genecore.api;

/**
 * Stage 03: deterministic wrapper around a mechanism. {@link #before} may mutate context data
 * and/or the working value; {@link #after} receives the final value and returns the final value.
 * Before hooks run in extension order, after hooks run in reverse order (onion model).
 */
public interface MechanicWrapper {
    default MechanicResult before(MechanicContext context) {
        return MechanicResult.pass();
    }

    default Object after(MechanicContext context, Object result) {
        return result;
    }
}
