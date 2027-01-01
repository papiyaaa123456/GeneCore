package com.genecore.foundation.breeding;

/** Conditions checked before natural breeding or a mating-chamber cycle can run. */
public enum BreedingStatus {
    READY,
    MISSING_PARENT,
    NOT_ADULT,
    COOLDOWN,
    INCOMPATIBLE_SPECIES,
    NO_FOOD,
    OUTPUT_FULL;

    public boolean ready() {
        return this == READY;
    }
}
