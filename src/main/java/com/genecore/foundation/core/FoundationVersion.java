package com.genecore.foundation.core;

/**
 * Stage 19 Foundation Refactor: explicit schema / format versions for every persisted or wire
 * structure owned by the foundation layer.
 *
 * <p>Every reader treats older (or missing) versions as "legacy" and fills safe defaults instead of
 * failing the load, so old saves keep working after the refactor.</p>
 */
public final class FoundationVersion {
    /** Version of the foundation layer itself (documentation / diagnostics only). */
    public static final int FOUNDATION = 1;

    /** Legacy {@code GeneticProfile} NBT before the foundation refactor (no schema_version field). */
    public static final int LEGACY_PROFILE_SCHEMA = 1;
    /** Current {@code GeneticProfile} schema: adds individual id, expression version, schema version. */
    public static final int GENETIC_PROFILE_SCHEMA = 2;

    /** Unified animal snapshot ({@code AnimalData}) schema (Stage 20 adds persisted personality traits). */
    public static final int ANIMAL_DATA_SCHEMA = 3;

    /** Pre-Stage-20 animal snapshot schema (kept so old rows migrate explicitly). */
    public static final int ANIMAL_DATA_SCHEMA_LEGACY = 2;

    /** Hosted (production chamber) animal record schema. */
    public static final int HOSTED_ANIMAL_SCHEMA = 1;

    /** Hosting index / SavedData schema. */
    public static final int HOSTING_INDEX_SCHEMA = 1;

    /** DNA sample value object schema. */
    public static final int DNA_SAMPLE_SCHEMA = 1;

    /** Stage 21 unified {@code genecore:dna_sample_tube} payload schema (gene collection + provenance). */
    public static final int DNA_DATA_SCHEMA = 1;

    /** Crude extract payload schema stored on {@code genecore:biological_extract}. */
    public static final int BIOLOGICAL_EXTRACT_SCHEMA = 1;

    /** Stage 21 temporary RNA data schema (internal device / expression data, never a bulk item). */
    public static final int RNA_DATA_SCHEMA = 1;

    /** Stage 21 unified protein payload schema stored on the single {@code genecore:protein_sample_tube} item. */
    public static final int PROTEIN_DATA_SCHEMA = 1;

    /** Gene expression result schema (bump when ExpressionResult content changes meaningfully). */
    public static final int EXPRESSION_SCHEMA = 1;

    /** Stage 20 mutagenesis chamber state / mutation event schema. */
    public static final int MUTAGENESIS_SCHEMA = 1;

    /** Stage 20 totipotent cell value object schema. */
    public static final int TOTIPOTENT_CELL_SCHEMA = 1;

    /** Stage 20 mating chamber state / breeding output schema. */
    public static final int MATING_CHAMBER_SCHEMA = 1;

    private FoundationVersion() {
    }
}
