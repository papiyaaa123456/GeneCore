package com.genecore.api;

import java.util.Locale;

/**
 * Stage 03: how an extension wants to participate in a mechanism.
 *
 * <p>Modes are intentionally explicit so that addons cannot accidentally take over core behaviour
 * and operators can inspect the exact intent of every extension. Existing
 * {@link ExtensionOverrides#mechanic(MechanicPoint, String, int, MechanicHook, boolean)} maps to
 * {@link #APPEND} (or {@link #REPLACE} when {@code replacesDefault} is true) for full backward
 * compatibility.</p>
 */
public enum ExtensionMode {
    /** Additive observer/contributor. It may mutate context data, and may replace/cancel when needed. */
    APPEND,
    /** Modify the working value and/or context, then let lower extensions and the default continue. */
    MODIFY,
    /** Replace the core default. Returning PASS (or REPLACE) makes the current value final. */
    REPLACE,
    /** Completely take over the mechanism; lower extensions and the core default never execute. */
    TAKEOVER,
    /** Cancel the current mechanism execution (conditionally when a hook is supplied). */
    CANCEL,
    /** Disable a mechanism/implementation entirely (conditionally when a hook is supplied). */
    DISABLE,
    /** Wrap the mechanism with deterministic before/after processing. */
    WRAP,
    /** Run only when a higher-priority extension or the default implementation fails. */
    FALLBACK;

    public boolean terminalOnPass() {
        return this == REPLACE || this == TAKEOVER;
    }

    public boolean isAdditiveOnly() {
        return this == APPEND || this == MODIFY || this == WRAP;
    }

    public String id() {
        return this.name().toLowerCase(Locale.ROOT);
    }
}
