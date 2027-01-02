package com.genecore.foundation.ability;

import java.util.Locale;

/**
 * Unified lifecycle/availability state of an ability for one entity.
 *
 * <p>Only {@link #IMPLEMENTED} means the ability is currently expressed, supported by the
 * species adapter, enabled and backed by a wired executor. Every other value is a precise reason
 * why the ability is not effective.</p>
 */
public enum AbilityState {
    /** Definition exists, but the entity does not have/express it (see reason code). */
    REGISTERED,
    /** Definition, executor, species support and expression are all present and ready. */
    IMPLEMENTED,
    /** Definition exists but has no real runtime executor (honest declared-only marker). */
    DECLARED_ONLY,
    /** Globally disabled, blocked by configuration or cancelled by an override. */
    DISABLED,
    /** Species adapter or gene species compatibility does not allow this ability on this host. */
    UNSUPPORTED,
    /** An executor was selected but failed at runtime (exception, missing executor, bad result). */
    FAILED;

    public static AbilityState parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return REGISTERED;
        }
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return REGISTERED;
        }
    }
}
