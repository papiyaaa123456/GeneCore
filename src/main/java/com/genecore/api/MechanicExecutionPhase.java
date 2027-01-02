package com.genecore.api;

/** Stage 05: observable execution phase of a mechanic pipeline. */
public enum MechanicExecutionPhase {
    CREATED,
    PRECHECK,
    WRAPPER_BEFORE,
    CONTRIBUTION,
    ORIGINAL,
    FALLBACK,
    WRAPPER_AFTER,
    COMPLETED
}
