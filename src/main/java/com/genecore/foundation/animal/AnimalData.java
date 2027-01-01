package com.genecore.foundation.animal;

import java.util.LinkedHashMap;
import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import com.genecore.foundation.core.FoundationVersion;
import com.genecore.foundation.core.ProductionState;
import com.genecore.foundation.expression.AppearanceProfile;
import com.genecore.foundation.expression.ExpressionInput;
import com.genecore.foundation.expression.ExpressionResult;
import com.genecore.foundation.expression.ExpressionService;
import com.genecore.foundation.gene.Genome;

/**
 * Unified genetic animal record - the foundation's single view of one genetically tracked animal.
 *
 * <p>Persisted columns: biological unique id, species, genome (alleles), growth stage/factor,
 * expression version, combination id/source, mutation trace, individual production state and
 * personality. Appearance is a derived snapshot recomputed deterministically from the genome by
 * the unified expression service and is never serialised as a whole. The v1.0 P2 organ system
 * was removed; unknown legacy {@code organ_states} keys are simply ignored on decode.</p>
 */
public record AnimalData(
        int schemaVersion,
        String individualId,
        String speciesId,
        Genome genome,
        String growthStage,
        float growthFactor,
        int expressionVersion,
        String combinationId,
        String combinationSource,
        int mutationCount,
        Map<String, String> mutationSources,
        String lastMutationGene,
        ProductionState productionState,
        AppearanceProfile appearance,
        Personality personality) {

    /** Stage 20+ persisted individual traits (only personality remains after organ removal). */
    public record Traits(Personality personality) {
        public static final Traits DEFAULT = new Traits(Personality.DEFAULT);

        public static final Codec<Traits> CODEC = RecordCodecBuilder.create(inst -> inst.group(
                Personality.CODEC.optionalFieldOf("personality", Personality.DEFAULT)
                        .forGetter(Traits::personality)
        ).apply(inst, Traits::new));

        public Traits {
            personality = personality == null ? Personality.DEFAULT : personality;
        }
    }

    /** Persisted columns only; appearance is rebuilt by {@link #ofWithTraits} on decode. */
    public static final Codec<AnimalData> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.INT.optionalFieldOf("schema", FoundationVersion.ANIMAL_DATA_SCHEMA)
                    .forGetter(AnimalData::schemaVersion),
            Codec.STRING.optionalFieldOf("individual_id", "").forGetter(AnimalData::individualId),
            Codec.STRING.optionalFieldOf("species", "").forGetter(AnimalData::speciesId),
            Genome.CODEC.optionalFieldOf("genome", Genome.empty()).forGetter(AnimalData::genome),
            Codec.STRING.optionalFieldOf("growth_stage", GrowthStageId.ADULT).forGetter(AnimalData::growthStage),
            Codec.FLOAT.optionalFieldOf("growth_factor", 1.0f).forGetter(AnimalData::growthFactor),
            Codec.INT.optionalFieldOf("expression_version", 1).forGetter(AnimalData::expressionVersion),
            Codec.STRING.optionalFieldOf("combination_id", "").forGetter(AnimalData::combinationId),
            Codec.STRING.optionalFieldOf("combination_source", "").forGetter(AnimalData::combinationSource),
            Codec.INT.optionalFieldOf("mutations", 0).forGetter(AnimalData::mutationCount),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("mutation_sources", Map.of())
                    .forGetter(AnimalData::mutationSources),
            Codec.STRING.optionalFieldOf("last_mutation_gene", "").forGetter(AnimalData::lastMutationGene),
            ProductionState.CODEC.optionalFieldOf("production_state", ProductionState.INITIAL)
                    .forGetter(AnimalData::productionState),
            Traits.CODEC.optionalFieldOf("individual_traits", Traits.DEFAULT)
                    .forGetter(AnimalData::traits)
    ).apply(inst, AnimalData::ofWithTraits));

    public AnimalData {
        schemaVersion = schemaVersion <= 0 ? FoundationVersion.ANIMAL_DATA_SCHEMA : schemaVersion;
        individualId = individualId == null ? "" : individualId.trim();
        speciesId = speciesId == null ? "" : speciesId.trim();
        genome = genome == null ? Genome.empty() : genome;
        growthStage = GrowthStageId.normalize(growthStage);
        growthFactor = growthFactor > 0.0f ? growthFactor : GrowthStageId.expressionFactor(growthStage);
        expressionVersion = Math.max(0, expressionVersion);
        combinationId = combinationId == null ? "" : combinationId.trim();
        combinationSource = combinationSource == null ? "" : combinationSource.trim();
        mutationCount = Math.max(0, mutationCount);
        mutationSources = mutationSources == null || mutationSources.isEmpty()
                ? Map.of() : java.util.Collections.unmodifiableMap(new LinkedHashMap<>(mutationSources));
        lastMutationGene = lastMutationGene == null ? "" : lastMutationGene.trim();
        productionState = productionState == null ? ProductionState.INITIAL : productionState;
        appearance = appearance == null ? AppearanceProfile.EMPTY : appearance;
        personality = personality == null ? Personality.DEFAULT : personality;
    }

    /** Current persisted individual traits of this animal. */
    public Traits traits() {
        return new Traits(this.personality);
    }

    /**
     * Full factory: derives the appearance snapshot from the genome through the unified expression
     * service and applies the persisted personality. This is also the codec decoder entry point
     * (missing fields already hold safe defaults; legacy organ_state fields are ignored).
     */
    public static AnimalData ofWithTraits(int schemaVersion, String individualId, String speciesId, Genome genome,
            String growthStage, float growthFactor, int expressionVersion, String combinationId,
            String combinationSource, int mutationCount, Map<String, String> mutationSources,
            String lastMutationGene,
            ProductionState productionState, Traits traits) {
        String stage = GrowthStageId.normalize(growthStage);
        float factor = growthFactor > 0.0f ? growthFactor : GrowthStageId.expressionFactor(stage);
        Genome safeGenome = genome == null ? Genome.empty() : genome;
        String safeSpecies = speciesId == null ? "" : speciesId;
        String safeCombo = combinationId == null ? "" : combinationId;
        ExpressionResult expr = deriveExpression(safeSpecies, safeGenome, stage, factor, safeCombo,
                Math.max(0, expressionVersion));
        Traits safeTraits = traits == null ? Traits.DEFAULT : traits;
        return new AnimalData(schemaVersion, individualId, safeSpecies, safeGenome, stage, factor, expressionVersion,
                safeCombo, combinationSource, mutationCount, mutationSources, lastMutationGene,
                productionState, expr.appearance(), safeTraits.personality());
    }

    /** Factory without persisted traits: personality defaults to the species default. */
    public static AnimalData of(int schemaVersion, String individualId, String speciesId, Genome genome,
            String growthStage, float growthFactor, int expressionVersion, String combinationId,
            String combinationSource, int mutationCount, Map<String, String> mutationSources,
            String lastMutationGene,
            ProductionState productionState) {
        return ofWithTraits(schemaVersion, individualId, speciesId, genome, growthStage, growthFactor,
                expressionVersion, combinationId, combinationSource, mutationCount, mutationSources,
                lastMutationGene, productionState, Traits.DEFAULT);
    }

    /** Empty record used as codec default for missing hosted-animal payloads. */
    public static AnimalData empty() {
        return new AnimalData(FoundationVersion.ANIMAL_DATA_SCHEMA, "", "", Genome.empty(), GrowthStageId.ADULT,
                1.0f, 1, "", "", 0, Map.of(), "", ProductionState.INITIAL,
                AppearanceProfile.EMPTY, Personality.DEFAULT);
    }

    /** Convenience factory for tests and fresh animals: adult, expression version 1, no production. */
    public static AnimalData of(String individualId, String speciesId, Genome genome) {
        return of(FoundationVersion.ANIMAL_DATA_SCHEMA, individualId, speciesId, genome, GrowthStageId.ADULT, 1.0f, 1,
                "", "", 0, Map.of(), "", ProductionState.INITIAL);
    }

    public static AnimalData of(String individualId, String speciesId, Genome genome, String growthStage,
            float growthFactor, int expressionVersion) {
        return of(FoundationVersion.ANIMAL_DATA_SCHEMA, individualId, speciesId, genome, growthStage, growthFactor,
                expressionVersion, "", "", 0, Map.of(), "", ProductionState.INITIAL);
    }

    /** Deterministic derivation used for the derived snapshot (all non-conflicting alleles express). */
    public static ExpressionResult deriveExpression(String speciesId, Genome genome, String growthStage,
            float growthFactor, String combinationId, int expressionVersion) {
        ExpressionInput input = ExpressionInput.of(speciesId, genome, GrowthStageId.normalize(growthStage),
                growthFactor, combinationId == null ? "" : combinationId, expressionVersion);
        return ExpressionService.evaluate(input);
    }

    /** Re-evaluates the derived appearance snapshot from the current genome. */
    public AnimalData withDerivedExpression() {
        return ofWithTraits(this.schemaVersion, this.individualId, this.speciesId, this.genome, this.growthStage,
                this.growthFactor, this.expressionVersion, this.combinationId, this.combinationSource,
                this.mutationCount, this.mutationSources, this.lastMutationGene, this.productionState, this.traits());
    }

    public boolean hasIndividualId() {
        return !this.individualId.isEmpty();
    }

    public AnimalData withIndividualId(String id) {
        return new AnimalData(this.schemaVersion, id, this.speciesId, this.genome, this.growthStage,
                this.growthFactor, this.expressionVersion, this.combinationId, this.combinationSource,
                this.mutationCount, this.mutationSources, this.lastMutationGene, this.productionState,
                this.appearance, this.personality);
    }

    /** Replaces the genome and bumps the expression version (genetic change -> re-evaluation). */
    public AnimalData withGenome(Genome newGenome) {
        return ofWithTraits(this.schemaVersion, this.individualId, this.speciesId, newGenome, this.growthStage,
                this.growthFactor, this.expressionVersion + 1, this.combinationId, this.combinationSource,
                this.mutationCount, this.mutationSources, this.lastMutationGene, this.productionState, this.traits());
    }

    /** Changes the growth stage and bumps the expression version (stage change -> re-evaluation). */
    public AnimalData withGrowth(String stage, float factor) {
        String normalized = GrowthStageId.normalize(stage);
        float safeFactor = factor > 0.0f ? factor : GrowthStageId.expressionFactor(normalized);
        return ofWithTraits(this.schemaVersion, this.individualId, this.speciesId, this.genome, normalized,
                safeFactor, this.expressionVersion + 1, this.combinationId, this.combinationSource,
                this.mutationCount, this.mutationSources, this.lastMutationGene, this.productionState, this.traits());
    }

    public AnimalData withExpressionVersion(int version) {
        return ofWithTraits(this.schemaVersion, this.individualId, this.speciesId, this.genome, this.growthStage,
                this.growthFactor, version, this.combinationId, this.combinationSource, this.mutationCount,
                this.mutationSources, this.lastMutationGene, this.productionState, this.traits());
    }

    public AnimalData withCombination(String id, String source) {
        return ofWithTraits(this.schemaVersion, this.individualId, this.speciesId, this.genome, this.growthStage,
                this.growthFactor, this.expressionVersion + 1, id, source, this.mutationCount, this.mutationSources,
                this.lastMutationGene,
                this.productionState, this.traits());
    }

    /** Production state changes never re-run expression; derived snapshots are kept as they are. */
    public AnimalData withProductionState(ProductionState state) {
        return new AnimalData(this.schemaVersion, this.individualId, this.speciesId, this.genome, this.growthStage,
                this.growthFactor, this.expressionVersion, this.combinationId, this.combinationSource,
                this.mutationCount, this.mutationSources, this.lastMutationGene,
                state == null ? ProductionState.INITIAL : state, this.appearance, this.personality);
    }

    /** Individual personality; never affects gene expression. */
    public AnimalData withPersonality(Personality newPersonality) {
        Personality safe = newPersonality == null ? Personality.DEFAULT : newPersonality;
        if (safe == this.personality) {
            return this;
        }
        return new AnimalData(this.schemaVersion, this.individualId, this.speciesId, this.genome, this.growthStage,
                this.growthFactor, this.expressionVersion, this.combinationId, this.combinationSource,
                this.mutationCount, this.mutationSources, this.lastMutationGene, this.productionState,
                this.appearance, safe);
    }
}
