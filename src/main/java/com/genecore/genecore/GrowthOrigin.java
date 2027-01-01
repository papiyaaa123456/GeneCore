package com.genecore.genecore;

import java.util.Locale;

/** Origin classification shown in the growth monitor; derived from existing persistent data. */
public enum GrowthOrigin {
    /** No genetic profile or an empty profile. */
    WILD,
    /** Tagged by the Stage 7 natural mutation service. */
    NATURAL,
    /** Any non-empty profile without the natural-mutant tag: injection, editing, incubation or breeding. */
    EXPERIMENTAL;

    public static GrowthOrigin classify(boolean naturalMutant, boolean hasNonEmptyProfile) {
        if (naturalMutant) {
            return NATURAL;
        }
        return hasNonEmptyProfile ? EXPERIMENTAL : WILD;
    }

    public static GrowthOrigin byName(String name) {
        if (name != null) {
            for (GrowthOrigin origin : values()) {
                if (origin.name().equalsIgnoreCase(name)) {
                    return origin;
                }
            }
        }
        return WILD;
    }

    public String translationKey() {
        return "growth.genecore.origin." + this.name().toLowerCase(Locale.ROOT);
    }
}