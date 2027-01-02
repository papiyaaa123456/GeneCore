package com.genecore.api;

/** Stage 05 effective state of one registered mechanic contribution. */
public enum MechanicControlState {
    ACTIVE,
    INACTIVE,
    DISABLED,
    UNSUPPORTED,
    DEPENDENCY_INACTIVE,
    SUPPRESSED,
    CONFLICT
}
