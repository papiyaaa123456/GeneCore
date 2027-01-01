package com.genecore.api;

/** Decision returned by a single {@link MechanicHook}. */
public enum MechanicDecision {
    /** Continue to lower-priority hooks and, finally, the core default. */
    PASS,
    /** Stop the pipeline immediately and use the supplied replacement value. */
    REPLACE,
    /** Stop the pipeline and disable the core action (core uses its safe fallback). */
    CANCEL
}
