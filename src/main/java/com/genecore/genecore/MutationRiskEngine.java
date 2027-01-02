package com.genecore.genecore;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.genecore.api.MechanicOutcome;
import com.genecore.api.MechanicPoint;
import com.genecore.extension.ExtensionHooks;

import net.minecraft.util.RandomSource;

/**
 * Server-authoritative mutation risk. A roll happens only on explicit events (breeding, gene
 * editing, embryo culture/incubation), never every tick. Normal events use the fixed base chance
 * (4%); the direct mutation catalyst uses its own fixed 10% chance. Mutations are selected from the
 * existing {@link GeneCatalog#mutationPool()}, respect species compatibility and gene conflict rules,
 * and are capped so genes cannot stack indefinitely.
 */
public final class MutationRiskEngine {
    public static final int MAX_GENES = 8;
    public static final double BASE_MUTATION_CHANCE = 0.04D;
    /** Direct mutation catalyst roll chance (the item has no cooldown). */
    public static final double MUTATION_CATALYST_CHANCE = 0.10D;

    public static final String SOURCE_BREEDING = "breeding";
    public static final String SOURCE_GENE_EDITING = "gene_editing";
    public static final String SOURCE_EMBRYO_CULTURE = "embryo_culture";
    public static final String SOURCE_EMBRYO_INCUBATOR = "embryo_incubator";
    public static final String SOURCE_NATURAL = "natural";
    public static final String SOURCE_GENE_INJECTION = "gene_injection";
    public static final String SOURCE_HYBRID_EMBRYO = "hybrid_embryo";
    public static final String SOURCE_MUTATION_CATALYST = "mutation_catalyst";

    public record Result(List<String> genes, double chance, boolean mutated, String geneId, String source) {
        public Result {
            genes = List.copyOf(genes);
            geneId = geneId == null ? "" : geneId;
            source = source == null ? "" : source;
        }
    }

    private MutationRiskEngine() {
    }

    public static double mutationChance() {
        return BASE_MUTATION_CHANCE;
    }

    /** Fixed chance for a given mutation source: 10% for the direct catalyst, 4% otherwise. */
    public static double chanceForSource(String source) {
        double base = SOURCE_MUTATION_CATALYST.equals(source) ? MUTATION_CATALYST_CHANCE : BASE_MUTATION_CHANCE;
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("source", source == null ? "" : source);
        data.put("baseChance", base);
        MechanicOutcome outcome = ExtensionHooks.mechanicLazy(MechanicPoint.MUTATION_CHANCE,
                source == null ? "" : source, data, () -> base);
        if (outcome.failed() || outcome.cancelled()) {
            return 0.0D;
        }
        if (outcome.value() instanceof Number number) {
            return Math.max(0.0D, Math.min(1.0D, number.doubleValue()));
        }
        return base;
    }

    private static List<String> normalizeGenes(Collection<String> rawGenes) {
        if (rawGenes == null || rawGenes.isEmpty()) {
            return List.of();
        }
        Set<String> unique = new LinkedHashSet<>();
        for (String raw : rawGenes) {
            Gene gene = GeneCatalog.get(raw);
            if (gene != null) {
                unique.add(gene.id());
            }
        }
        return List.copyOf(unique);
    }

    private static boolean conflictsWithAny(String geneId, Collection<String> genes) {
        for (String other : genes) {
            if (GeneticProfile.conflicts(geneId, other)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Eligible existing-pool candidates for this species and genotype: sorted deterministically,
     * no duplicate genes, no species incompatibility, no conflict with any carried gene.
     */
    public static List<Gene> eligiblePool(String speciesId, Collection<String> genes) {
        List<String> normalized = normalizeGenes(genes);
        List<Gene> pool = new ArrayList<>();
        for (Gene gene : GeneCatalog.mutationPool()) {
            if (!GeneCatalog.isMutationCandidate(gene.id())) {
                continue;
            }
            if (!gene.isCompatibleWith(speciesId)) {
                continue;
            }
            if (normalized.contains(gene.id())) {
                continue;
            }
            if (conflictsWithAny(gene.id(), normalized)) {
                continue;
            }
            pool.add(gene);
        }
        pool.sort(Comparator.comparingInt(gene -> GeneCatalog.indexOf(gene.id())));
        return List.copyOf(pool);
    }

    /**
     * Deterministic resolution used by unit tests and by the server roll. {@code roll} must be in
     * [0,1); {@code pick} selects the candidate modulo the eligible pool size.
     */
    public static Result resolve(String speciesId, Collection<String> rawGenes,
            String source, double roll, int pick) {
        List<String> genes = normalizeGenes(rawGenes);
        String safeSource = source == null || source.isBlank() ? "unknown" : source;
        String safeSpecies = speciesId == null ? "" : speciesId;
        double chance = chanceForSource(safeSource);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("species", safeSpecies);
        data.put("genes", genes);
        data.put("source", safeSource);
        data.put("roll", roll);
        data.put("pick", pick);
        data.put("chance", chance);
        MechanicOutcome outcome = ExtensionHooks.mechanicLazy(MechanicPoint.MUTATION_RESULT, safeSpecies, data,
                () -> resolveDefault(safeSpecies, genes, safeSource, chance, roll, pick));
        if (outcome.failed()) {
            return new Result(genes, 0.0D, false, "", safeSource);
        }
        if (outcome.cancelled()) {
            return new Result(genes, chance, false, "", safeSource);
        }
        if (outcome.value() instanceof Result replaced) {
            return replaced;
        }
        return resolveDefault(safeSpecies, genes, safeSource, chance, roll, pick);
    }

    private static Result resolveDefault(String speciesId, List<String> genes, String source, double chance,
            double roll, int pick) {
        if (genes.size() >= MAX_GENES || roll >= chance) {
            return new Result(genes, chance, false, "", source);
        }
        List<Gene> pool = eligiblePool(speciesId, genes);
        if (pool.isEmpty()) {
            return new Result(genes, chance, false, "", source);
        }
        Gene picked = pool.get(Math.floorMod(pick, pool.size()));
        List<String> afterGenes = new ArrayList<>(genes);
        afterGenes.add(picked.id());
        return new Result(afterGenes, chance, true, picked.id(), source);
    }

    /** Server-side random roll: callers invoke this only on explicit events, never per tick. */
    public static Result roll(String speciesId, Collection<String> genes,
            String source, RandomSource random) {
        List<String> normalized = normalizeGenes(genes);
        double roll = random.nextDouble();
        List<Gene> pool = eligiblePool(speciesId, normalized);
        int pick = pool.isEmpty() ? 0 : random.nextInt(pool.size());
        return resolve(speciesId, normalized, source, roll, pick);
    }
}
