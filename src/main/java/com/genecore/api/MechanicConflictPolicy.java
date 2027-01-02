package com.genecore.api;

/** Stage 05: deterministic conflict policy for explicitly conflicting mechanic contributions. */
public enum MechanicConflictPolicy {
    /**
     * Default. Higher priority (then extensionId ascending, then registration sequence) wins; the
     * conflicting contribution is suppressed and a conflict diagnostic is recorded.
     */
    PREFER_HIGHEST,
    /**
     * Only for non-terminal contributions: conflicting additive contributions are allowed to
     * coexist and both execute, while a diagnostic conflict record is still produced. Terminal
     * (REPLACE/TAKEOVER/legacy REPLACE) conflicts always resolve deterministically.
     */
    ALLOW_BOTH,
    /**
     * Fail closed: when an active explicit conflict is detected the whole pipeline returns FAILED
     * with MECHANIC_CONFLICT without invoking the conflicting hooks or the original implementation.
     */
    FAIL_CLOSED
}
