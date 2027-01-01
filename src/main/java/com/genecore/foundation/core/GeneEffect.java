package com.genecore.foundation.core;

import java.util.Locale;

/**
 * One declarative base-expression effect of a gene. The foundation itself never executes gameplay
 * effects (Minecraft attributes live in the adapter layer); the descriptor is the single data
 * source the codex, expression result and future addons read instead of hard-coding per-gene
 * branches everywhere.
 *
 * <p>Appearance traits, organs, production capabilities and environment needs have their own
 * dedicated lists on {@link com.genecore.foundation.gene.GeneMetadata}; this record covers the
 * functional effects: {@link Kind#ATTRIBUTE}, {@link Kind#MOB_EFFECT}, {@link Kind#ABILITY} and
 * {@link Kind#METABOLISM}.</p>
 */
public record GeneEffect(Kind kind, String target, float amount, String note) {

    public enum Kind {
        /** Attribute modifier, e.g. target {@code movement_speed}. Applied by the runtime adapter. */
        ATTRIBUTE,
        /** Vanilla mob effect pulse, e.g. target {@code slow_falling}. */
        MOB_EFFECT,
        /** Special biological ability flag, e.g. target {@code lay_egg}. */
        ABILITY,
        /** Metabolism modifier, e.g. target {@code rate} / {@code nutrient_demand} / {@code energy_demand}. */
        METABOLISM;

        public static Kind parse(String raw) {
            if (raw == null) {
                return ABILITY;
            }
            String key = raw.trim().toLowerCase(Locale.ROOT).replace('-', '_');
            for (Kind kind : values()) {
                if (kind.name().toLowerCase(Locale.ROOT).equals(key)) {
                    return kind;
                }
            }
            return ABILITY;
        }
    }

    public GeneEffect {
        kind = kind == null ? Kind.ABILITY : kind;
        target = target == null ? "" : target.trim();
        note = note == null ? "" : note;
    }

    public static GeneEffect of(String kind, String target, float amount, String note) {
        return new GeneEffect(Kind.parse(kind), target, amount, note);
    }

    public static GeneEffect ability(String abilityId) {
        return new GeneEffect(Kind.ABILITY, abilityId, 1.0f, "");
    }

    public boolean matches(Kind expected, String expectedTarget) {
        return this.kind == expected && this.target.equals(expectedTarget);
    }
}
