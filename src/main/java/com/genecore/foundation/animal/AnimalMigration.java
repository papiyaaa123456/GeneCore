package com.genecore.foundation.animal;

import com.genecore.foundation.core.FoundationVersion;
import com.genecore.foundation.core.ProductionState;

/**
 * Pure migration rules for animal genetic data.
 *
 * <p>Legacy saves (schema 1) only have genes / mutations / mutation trace / combination.
 * Every missing field is resolved to a safe default here instead of throwing, so an old profile or
 * an animal record from a previous mod version always loads.</p>
 */
public final class AnimalMigration {
    private AnimalMigration() {
    }

    /** Legacy schema = stored schema missing or older than the current one. */
    public static boolean isLegacy(int storedSchema) {
        return storedSchema < FoundationVersion.GENETIC_PROFILE_SCHEMA;
    }

    /** Resolves the stored schema to the current profile schema (never downgrades). */
    public static int migrateProfileSchema(int storedSchema) {
        return Math.max(storedSchema, FoundationVersion.GENETIC_PROFILE_SCHEMA);
    }

    /**
     * Resolves the biological unique id: keeps a stored id; otherwise adopts the entity UUID as the
     * individual id when the profile is bound to a live entity; otherwise stays "" (unbound).
     */
    public static String resolveIndividualId(String storedId, String entityUuidFallback) {
        if (storedId != null && !storedId.isBlank()) {
            return storedId.trim();
        }
        if (entityUuidFallback != null && !entityUuidFallback.isBlank()) {
            return entityUuidFallback.trim();
        }
        return "";
    }

    /** Legacy profiles have no expression version: start at 1. Never returns below 1. */
    public static int resolveExpressionVersion(int storedVersion) {
        return Math.max(1, storedVersion);
    }

    /** Unknown or missing growth stage names safely fall back to adult. */
    public static String resolveGrowthStage(String storedStage) {
        return GrowthStageId.normalize(storedStage);
    }

    /** Missing growth factor falls back to the stage's canonical factor. */
    public static float resolveGrowthFactor(String storedStage, float storedFactor) {
        if (storedFactor > 0.0f) {
            return storedFactor;
        }
        return GrowthStageId.expressionFactor(resolveGrowthStage(storedStage));
    }

    public static ProductionState resolveProductionState(ProductionState stored) {
        return stored == null ? ProductionState.INITIAL : stored;
    }

    /** Missing species id resolves to "" (unknown) without failing the load. */
    public static String resolveSpecies(String storedSpecies) {
        return storedSpecies == null ? "" : storedSpecies.trim();
    }

    /** True when the stored animal schema predates Stage 20 (no persisted organ states/personality). */
    public static boolean isPreStage20Animal(int storedAnimalSchema) {
        return storedAnimalSchema < FoundationVersion.ANIMAL_DATA_SCHEMA;
    }

    /** Resolves the stored animal schema to the current one (never downgrades). */
    public static int migrateAnimalSchema(int storedAnimalSchema) {
        return Math.max(storedAnimalSchema, FoundationVersion.ANIMAL_DATA_SCHEMA);
    }

    /** Missing/unknown personality safely resolves to the default personality. */
    public static Personality resolvePersonality(String storedPersonality) {
        return Personality.byName(storedPersonality);
    }
}
