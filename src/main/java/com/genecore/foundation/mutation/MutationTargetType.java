package com.genecore.foundation.mutation;

/** Targets accepted by the mutagen chamber. */
public enum MutationTargetType {
    LIVE_ANIMAL,
    DNA_SAMPLE,
    TOTIPOTENT_CELL;

    public static MutationTargetType byName(String raw) {
        if (raw != null) {
            for (MutationTargetType type : values()) {
                if (type.name().equalsIgnoreCase(raw.trim())) {
                    return type;
                }
            }
        }
        return LIVE_ANIMAL;
    }
}
