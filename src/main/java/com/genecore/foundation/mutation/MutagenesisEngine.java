package com.genecore.foundation.mutation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.genecore.foundation.animal.AnimalData;
import com.genecore.foundation.gene.GeneAllele;
import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.gene.GeneRegistry;
import com.genecore.foundation.gene.Genome;

/**
 * Unified mutation roll (Stage 20). Mutation direction is never controlled by environment, biome,
 * temperature, light level or a rarity tier: a roll only decides WHETHER a mutation happens, and
 * then picks uniformly from the registered mutation pool entries that are compatible with the
 * species, not already present and not conflicting with any existing gene. Chamber sources raise
 * the frequency only ({@link MutationSource#chanceMultiplier()}). A failed roll never changes the
 * genome; there is no "reordered / no-op" dummy mutation.
 */
public final class MutagenesisEngine {
    /** Hard cap of alleles in one genome (mirrors the legacy 8-gene cap). */
    public static final int MAX_GENES = 8;
    /** Fixed base chance of one explicit mutation event. */
    public static final double BASE_CHANCE = 0.04D;
    /** Chance is capped so even extreme multipliers never become a guaranteed mutation. */
    public static final double MAX_CHANCE = 0.95D;

    private MutagenesisEngine() {
    }

    public record Outcome(boolean attempted, boolean mutated, String geneId,
            double chance, Genome genome, String reason) {
        public Outcome {
            geneId = geneId == null ? "" : geneId;
            genome = genome == null ? Genome.empty() : genome;
            reason = reason == null ? "" : reason;
        }

        public static Outcome skipped(String reason, Genome genome) {
            Genome safe = genome == null ? Genome.empty() : genome;
            return new Outcome(false, false, "", 0.0D, safe, reason);
        }
    }

    /** Mutation chance for one explicit event: fixed base chance times the source multiplier. */
    public static double chance(MutationSource source) {
        double multiplier = source == null ? 1.0D : source.chanceMultiplier();
        return Math.max(0.0D, Math.min(MAX_CHANCE, BASE_CHANCE * multiplier));
    }

    /** Registered mutation-pool genes this species may still gain without a conflict or duplicate. */
    public static List<GeneDefinition> eligiblePool(String speciesId, Genome genome) {
        Genome safe = genome == null ? Genome.empty() : genome;
        List<GeneDefinition> result = new ArrayList<>();
        if (safe.size() >= MAX_GENES) {
            return List.copyOf(result);
        }
        for (GeneDefinition candidate : GeneRegistry.mutationPool()) {
            if (!candidate.isCompatibleWith(speciesId)) {
                continue;
            }
            if (alreadyPresent(safe, candidate.id()) || conflictsWithExisting(candidate, safe)) {
                continue;
            }
            result.add(candidate);
        }
        return List.copyOf(result);
    }

    private static boolean alreadyPresent(Genome genome, String geneId) {
        for (GeneAllele allele : genome.alleles()) {
            if (allele.geneId().equals(geneId)) {
                return true;
            }
        }
        return false;
    }

    private static boolean conflictsWithExisting(GeneDefinition candidate, Genome genome) {
        for (GeneAllele allele : genome.alleles()) {
            if (candidate.conflictsWith(allele.geneId())) {
                return true;
            }
            GeneDefinition existing = GeneRegistry.get(allele.geneId());
            if (existing != null && existing.conflictsWith(candidate.id())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Evaluates one mutation roll. The random sequence is consumed in a fixed order: chance roll
     * first, then (only on success) the pool index.
     */
    public static Outcome roll(String speciesId, Genome genome, MutationSource source, MutationTargetType targetType,
            MutationRandom random) {
        Genome safe = genome == null ? Genome.empty() : genome;
        List<GeneDefinition> pool = eligiblePool(speciesId, safe);
        if (pool.isEmpty()) {
            return Outcome.skipped("no_eligible_gene", safe);
        }
        double chance = chance(source);
        MutationRandom rng = random == null ? MutationRandom.ALWAYS_FAIL : random;
        double roll = rng.nextDouble();
        if (!(roll < chance)) {
            return new Outcome(true, false, "", chance, safe, "not_triggered");
        }
        int index = rng.nextInt(pool.size());
        GeneDefinition picked = pool.get(index);
        Genome mutated = safe.withAllele(new GeneAllele(picked.id(), false));
        return new Outcome(true, true, picked.id(), chance, mutated, "mutated");
    }

    public static Outcome roll(String speciesId, Genome genome, MutationSource source, MutationRandom random) {
        return roll(speciesId, genome, source, MutationTargetType.LIVE_ANIMAL, random);
    }

    /** Applies a successful mutation outcome to a unified animal record, preserving all other data. */
    public static AnimalData applyToAnimal(AnimalData animal, Outcome outcome, MutationSource source) {
        if (animal == null || outcome == null || !outcome.mutated()) {
            return animal;
        }
        Map<String, String> sources = new LinkedHashMap<>(animal.mutationSources());
        sources.put(outcome.geneId(), source == null ? MutationSource.NATURAL.id() : source.id());
        return AnimalData.ofWithTraits(animal.schemaVersion(), animal.individualId(), animal.speciesId(),
                outcome.genome(), animal.growthStage(), animal.growthFactor(), animal.expressionVersion() + 1,
                animal.combinationId(), animal.combinationSource(), animal.mutationCount() + 1, sources,
                outcome.geneId(), animal.productionState(), animal.traits());
    }
}
