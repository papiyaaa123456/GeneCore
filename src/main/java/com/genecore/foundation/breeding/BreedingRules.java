package com.genecore.foundation.breeding;

import com.genecore.foundation.animal.AnimalData;
import com.genecore.foundation.animal.GrowthStageId;

/** First-version breeding rules shared by natural breeding and the mating chamber. */
public final class BreedingRules {
    /** Ticks before the same animal can breed again. */
    public static final int COOLDOWN_TICKS = 6000;
    /** Mating chamber cycle length (about one minute). */
    public static final int CHAMBER_CYCLE_TICKS = 1200;
    /** One food unit is consumed per completed chamber cycle. */
    public static final int FOOD_PER_CYCLE = 1;
    /** Bounded offspring output queue (prevents infinite item/animal accumulation). */
    public static final int MAX_OFFSPRING = 4;

    private BreedingRules() {
    }

    public static boolean isAdult(AnimalData animal) {
        return animal != null && GrowthStageId.ADULT.equals(animal.growthStage());
    }

    public static boolean sameSpecies(AnimalData a, AnimalData b) {
        return a != null && b != null && !a.speciesId().isEmpty() && a.speciesId().equals(b.speciesId());
    }

    /** Parent-pair compatibility (age, species). Cross-species hybrid breeding is out of scope. */
    public static BreedingStatus canBreed(AnimalData a, AnimalData b) {
        if (a == null || b == null || !a.hasIndividualId() || !b.hasIndividualId()) {
            return BreedingStatus.MISSING_PARENT;
        }
        if (a.individualId().equals(b.individualId())) {
            return BreedingStatus.INCOMPATIBLE_SPECIES;
        }
        if (!sameSpecies(a, b)) {
            return BreedingStatus.INCOMPATIBLE_SPECIES;
        }
        if (!isAdult(a) || !isAdult(b)) {
            return BreedingStatus.NOT_ADULT;
        }
        return BreedingStatus.READY;
    }
}
