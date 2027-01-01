package com.genecore.compat;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import com.genecore.genecore.Gene;
import com.genecore.genecore.GeneCatalog;
import com.genecore.genecore.MutationRiskEngine;

/**
 * Stage 12 pure-Java advanced inheritance and the Stage 30 simplification. It combines neutral
 * Mendelian transmission (each parental allele passes with 50% probability), explicit species
 * compatibility, centralized gene conflict handling (at most one unresolved conflicting pair and
 * a hard cap on coexisting genes), a hard gene-count limit per offspring and exactly one
 * fixed-chance mutation roll per explicit inheritance event. There is no dominance weighting:
 * conflict order is deterministic by gene registration order.
 */
public final class HybridInheritanceLogic {
    /** Offspring produced by advanced breeding/analyzer can carry at most this many genes. */
    public static final int MAX_OFFSPRING_GENES = 6;
    /** Normal offspring never accumulate more than one unresolved conflicting gene pair. */
    public static final int MAX_CONFLICT_PAIRS = 1;

    /** Small functional adapter so this logic stays free of Minecraft RandomSource imports. */
    public interface Rolls {
        double nextDouble();

        int nextInt(int bound);
    }

    public record ParentGene(String geneId) {
        public ParentGene {
            Gene gene = GeneCatalog.get(geneId);
            geneId = gene == null ? "" : gene.id();
        }

        public boolean valid() {
            return !this.geneId.isEmpty();
        }
    }

    public record Parent(List<ParentGene> genes) {
        public Parent {
            List<ParentGene> safe = new ArrayList<>();
            if (genes != null) {
                for (ParentGene gene : genes) {
                    if (gene != null && gene.valid()) {
                        safe.add(gene);
                    }
                }
            }
            genes = List.copyOf(safe);
        }

        public static Parent ofGenes(Collection<String> geneIds) {
            List<ParentGene> list = new ArrayList<>();
            if (geneIds != null) {
                for (String raw : geneIds) {
                    Gene gene = GeneCatalog.get(raw);
                    if (gene != null) {
                        list.add(new ParentGene(gene.id()));
                    }
                }
            }
            return new Parent(list);
        }
    }

    public record Preview(List<String> genes, int conflictPairs,
            List<String> suppressedGenes, String combinationId) {
        public Preview {
            genes = List.copyOf(genes);
            suppressedGenes = List.copyOf(suppressedGenes);
            combinationId = combinationId == null ? "" : combinationId;
        }
    }

    public record Outcome(List<String> genes, double mutationChance, boolean mutated,
            String mutationGene, String mutationSource, int conflictPairs,
            List<String> suppressedGenes, String combinationId) {
        public Outcome {
            genes = List.copyOf(genes);
            mutationChance = Math.max(0.0D, Math.min(1.0D, mutationChance));
            mutationGene = mutationGene == null ? "" : mutationGene;
            mutationSource = mutationSource == null ? "" : mutationSource;
            suppressedGenes = List.copyOf(suppressedGenes);
            combinationId = combinationId == null ? "" : combinationId;
        }

        public boolean hasMutation() {
            return this.mutated && !this.mutationGene.isEmpty();
        }
    }

    private record Resolution(List<String> genes, int conflictPairs, List<String> suppressed) {
    }

    private static final Rolls ALL_PASS = new Rolls() {
        @Override
        public double nextDouble() {
            return 0.0D;
        }

        @Override
        public int nextInt(int bound) {
            return 0;
        }
    };

    private HybridInheritanceLogic() {
    }

    private static Map<String, String> collectCandidates(String species, Parent parentA, Parent parentB,
            Rolls rolls) {
        Map<String, String> out = new LinkedHashMap<>();
        collectFromParent(species, parentA, rolls, out);
        collectFromParent(species, parentB, rolls, out);
        return out;
    }

    private static void collectFromParent(String species, Parent parent, Rolls rolls, Map<String, String> out) {
        if (parent == null) {
            return;
        }
        for (ParentGene pg : parent.genes()) {
            Gene gene = GeneCatalog.get(pg.geneId());
            if (gene == null || !gene.isCompatibleWith(species)) {
                continue;
            }
            if (rolls.nextDouble() >= 0.5D) {
                continue;
            }
            out.putIfAbsent(gene.id(), gene.id());
        }
    }

    private static Resolution resolve(Map<String, String> candidateMap) {
        List<String> candidates = new ArrayList<>(candidateMap.keySet());
        candidates.sort(Comparator
                .comparingInt((String id) -> GeneCatalog.indexOf(id))
                .thenComparing(id -> id));

        List<String> selected = new ArrayList<>();
        List<String> suppressed = new ArrayList<>();
        int conflictEdges = 0;
        for (String candidate : candidates) {
            Gene gene = GeneCatalog.get(candidate);
            if (gene == null) {
                continue;
            }
            String conflicting = null;
            for (String existing : selected) {
                if (GeneCompatibilityRules.isConflict(gene.id(), existing)) {
                    conflicting = existing;
                    break;
                }
            }
            if (conflicting != null) {
                if (conflictEdges >= MAX_CONFLICT_PAIRS) {
                    suppressed.add(candidate);
                    continue;
                }
                conflictEdges++;
                selected.add(candidate);
            } else {
                selected.add(candidate);
            }
        }

        selected.sort(Comparator.comparingInt(GeneCatalog::indexOf));
        List<String> genes = new ArrayList<>();
        for (String candidate : selected) {
            if (genes.size() >= MAX_OFFSPRING_GENES) {
                suppressed.add(candidate);
                continue;
            }
            genes.add(candidate);
        }
        genes = List.copyOf(genes);
        int actualConflictPairs = GeneCompatibilityRules.conflictsIn(genes).size();
        return new Resolution(genes, actualConflictPairs, List.copyOf(suppressed));
    }

    /**
     * Deterministic potential preview (all species-compatible parental genes are considered
     * transmissible; conflict resolution and gene caps are still applied). Used by the analyzer,
     * never as an actual roll.
     */
    public static Preview preview(String species, Parent parentA, Parent parentB) {
        Parent a = parentA == null ? new Parent(List.of()) : parentA;
        Parent b = parentB == null ? new Parent(List.of()) : parentB;
        Map<String, String> candidates = collectCandidates(species, a, b, ALL_PASS);
        Resolution resolution = resolve(candidates);
        CombinationGene combo = CombinationGeneRegistry.firstMatch(resolution.genes());
        return new Preview(resolution.genes(), resolution.conflictPairs(), resolution.suppressed(),
                combo == null ? "" : combo.id());
    }

    /**
     * Server-authoritative inheritance event. Rolls each parent allele once (50% transmission),
     * resolves conflicts deterministically, enforces {@link #MAX_OFFSPRING_GENES}, then performs
     * exactly one mutation roll (if the gene count still has room).
     */
    public static Outcome inherit(String species, Parent parentA, Parent parentB, String mutationSource,
            Rolls rolls) {
        Parent a = parentA == null ? new Parent(List.of()) : parentA;
        Parent b = parentB == null ? new Parent(List.of()) : parentB;
        Rolls random = rolls == null ? ALL_PASS : rolls;
        Map<String, String> candidates = collectCandidates(species, a, b, random);
        Resolution resolution = resolve(candidates);
        List<String> genes = new ArrayList<>(resolution.genes());
        boolean mutated = false;
        String mutationGene = "";
        String source = mutationSource == null || mutationSource.isBlank()
                ? MutationRiskEngine.SOURCE_BREEDING : mutationSource;
        double chance = MutationRiskEngine.mutationChance();
        if (genes.size() < MAX_OFFSPRING_GENES) {
            double roll = random.nextDouble();
            if (roll < chance) {
                List<Gene> pool = MutationRiskEngine.eligiblePool(species, genes);
                if (!pool.isEmpty()) {
                    int pick = pool.size() == 1 ? 0 : Math.floorMod(random.nextInt(pool.size()), pool.size());
                    MutationRiskEngine.Result result = MutationRiskEngine.resolve(species, genes,
                            source, roll, pick);
                    if (result.mutated()) {
                        genes.add(result.geneId());
                        genes = new ArrayList<>(genes);
                        mutated = true;
                        mutationGene = result.geneId();
                        chance = result.chance();
                    }
                }
            }
        }
        List<String> finalGenes = List.copyOf(genes);
        int finalConflictPairs = GeneCompatibilityRules.conflictsIn(finalGenes).size();
        CombinationGene combo = CombinationGeneRegistry.firstMatch(finalGenes);
        return new Outcome(finalGenes, chance, mutated, mutationGene, source,
                finalConflictPairs, resolution.suppressed(), combo == null ? "" : combo.id());
    }
}
