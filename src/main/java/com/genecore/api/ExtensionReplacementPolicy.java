package com.genecore.api;

/** Stage 03: protection policy for replacing or taking over core behaviour. */
public enum ExtensionReplacementPolicy {
    /** All mechanics modes are permitted (subject to priority and conflict validation). */
    ALLOW,
    /** Only additive modes (APPEND, MODIFY, WRAP, FALLBACK) are permitted. */
    ADDITIVE_ONLY
}
