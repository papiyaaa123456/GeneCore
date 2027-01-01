package com.genecore.foundation.animal;

import java.util.Locale;

/**
 * Growth stage names shared by the foundation animal model (mirrors the legacy three-stage growth
 * system: juvenile = 30% expression, adolescent = 65%, adult = 100%).
 */
public final class GrowthStageId {
    public static final String JUVENILE = "JUVENILE";
    public static final String ADOLESCENT = "ADOLESCENT";
    public static final String ADULT = "ADULT";

    private GrowthStageId() {
    }

    /** Normalises any stored stage name; unknown/blank values safely fall back to {@link #ADULT}. */
    public static String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            return ADULT;
        }
        String upper = raw.trim().toUpperCase(Locale.ROOT);
        return switch (upper) {
            case JUVENILE, ADOLESCENT, ADULT -> upper;
            default -> ADULT;
        };
    }

    /** Expression efficacy factor: juvenile 30%, adolescent 65%, adult 100%. */
    public static float expressionFactor(String stage) {
        return switch (normalize(stage)) {
            case JUVENILE -> 0.30f;
            case ADOLESCENT -> 0.65f;
            default -> 1.0f;
        };
    }
}
