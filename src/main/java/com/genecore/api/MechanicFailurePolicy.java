package com.genecore.api;

/** Stage 05: recovery policy when a terminal contribution or the original implementation fails. */
public enum MechanicFailurePolicy {
    /** Fall back to inline fallback hooks, explicit FALLBACK entries and finally the original implementation. */
    FALLBACK_TO_ORIGINAL,
    /** Fail closed: return FAILED (status FAILED) without invoking the original implementation. */
    FAIL_CLOSED
}
