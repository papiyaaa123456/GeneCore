package com.genecore.foundation.ability;

import java.util.Locale;

/** Supported ability trigger families in the unified execution system. */
public enum AbilityTrigger {
    /** Triggered by a game event (damage, interaction, offspring born, ...). */
    EVENT,
    /** Triggered by the server tick scheduler with a cooldown/interval. */
    PERIODIC,
    /** Triggered explicitly through the active-trigger API. */
    ACTIVE,
    /** Triggered when the resolved phenotype changes (state change / passive refresh). */
    STATE_CHANGE;

    public static AbilityTrigger parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return STATE_CHANGE;
        }
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return STATE_CHANGE;
        }
    }
}
