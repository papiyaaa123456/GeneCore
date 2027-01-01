package com.genecore.foundation.animal;

import com.mojang.serialization.Codec;

/**
 * Individual personality of a genetic animal (Stage 20). Genes do not set or change personality in
 * the first version; personality is an individual trait stored on the unified {@link AnimalData}
 * record and surfaced by analysis. Learning, memory and complex training AI are out of scope.
 */
public enum Personality {
    GENTLE,
    TIMID,
    AGGRESSIVE,
    CURIOUS;

    public static final Personality DEFAULT = GENTLE;

    public static final Codec<Personality> CODEC = Codec.STRING.xmap(
            Personality::byName,
            Personality::name);

    public static Personality byName(String raw) {
        if (raw != null) {
            for (Personality personality : values()) {
                if (personality.name().equalsIgnoreCase(raw.trim())) {
                    return personality;
                }
            }
        }
        return DEFAULT;
    }
}
