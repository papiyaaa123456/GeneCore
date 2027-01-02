package com.genecore.foundation.breeding;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.genecore.api.MechanicOutcome;
import com.genecore.api.MechanicPoint;
import com.genecore.extension.ExtensionHooks;
import com.genecore.extension.ExtensionPlatform;
import com.genecore.foundation.gene.GeneAllele;
import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.gene.Genome;
import com.genecore.foundation.mutation.MutagenesisEngine;
import com.genecore.foundation.mutation.MutationRandom;
import com.genecore.foundation.mutation.MutationSource;

/**
 * Simple first-version Mendelian sampling (no chromosome recombination, no crossover, no
 * cross-species DNA fusion). Each unique gene present in either parent is inherited:
 * - present in both parents: always inherited, one parent's copy is picked at random;
 * - present in one parent only: 50% chance to be inherited.
 * The child genome is capped at {@link MutagenesisEngine#MAX_GENES}. A single breeding mutation
 * roll then runs through the unified {@link MutagenesisEngine} against the registered mutation pool.
 */
public final class GenomeInheritance {
    private GenomeInheritance() {
    }

    public record Offspring(Genome genome, boolean mutated, String mutationGene, int inheritedGenes) {
        public Offspring {
            genome = genome == null ? Genome.empty() : genome;
            mutationGene = mutationGene == null ? "" : mutationGene;
        }
    }

    public static Offspring inherit(String speciesId, Genome parentA, Genome parentB, MutationRandom random,
            MutationSource mutationSource) {
        Genome a = parentA == null ? Genome.empty() : parentA;
        Genome b = parentB == null ? Genome.empty() : parentB;
        MutationRandom rng = random == null ? MutationRandom.ALWAYS_FAIL : random;
        Map<String, GeneAllele> inherited = new LinkedHashMap<>();
        List<String> order = new ArrayList<>();
        for (GeneAllele allele : a.alleles()) {
            if (!order.contains(allele.geneId())) {
                order.add(allele.geneId());
            }
        }
        for (GeneAllele allele : b.alleles()) {
            if (!order.contains(allele.geneId())) {
                order.add(allele.geneId());
            }
        }
        for (String geneId : order) {
            if (inherited.size() >= MutagenesisEngine.MAX_GENES) {
                break;
            }
            GeneAllele fromA = a.allele(geneId);
            GeneAllele fromB = b.allele(geneId);
            GeneAllele chosen;
            if (fromA != null && fromB != null) {
                chosen = rng.nextDouble() < 0.5D ? fromA : fromB;
            } else if (fromA != null || fromB != null) {
                double chance = inheritanceChance(speciesId, geneId, 0.5D);
                if (rng.nextDouble() >= chance) {
                    continue;
                }
                chosen = fromA != null ? fromA : fromB;
            } else {
                continue;
            }
            inherited.put(geneId, new GeneAllele(geneId, false));
        }
        Genome child = new Genome(new ArrayList<>(inherited.values()));
        MutagenesisEngine.Outcome outcome = MutagenesisEngine.roll(speciesId, child, mutationSource, rng);
        Offspring base = outcome.mutated()
                ? new Offspring(outcome.genome(), true, outcome.geneId(), inherited.size())
                : new Offspring(child, false, "", inherited.size());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("species", speciesId == null ? "" : speciesId);
        data.put("source", mutationSource == null ? "" : mutationSource.id());
        data.put("parentA", a);
        data.put("parentB", b);
        MechanicOutcome hooked = ExtensionHooks.mechanic(MechanicPoint.INHERITANCE_RESULT,
                speciesId == null ? "" : speciesId, data, base);
        if (hooked.cancelled()) {
            return new Offspring(child, false, "", inherited.size());
        }
        if (hooked.value() instanceof Offspring replaced) {
            return replaced;
        }
        return base;
    }

    /**
     * Stage 03: combines inherited-rule chance deltas with the INHERITANCE_CHANCE hook for genes
     * carried by only one parent (the historical 50% Mendelian roll).
     */
    private static double inheritanceChance(String speciesId, String geneId, double base) {
        double chance = base;
        try {
            chance = ExtensionPlatform.getInstance().effectiveInheritanceChance((float) base, speciesId, geneId,
                    "default");
        } catch (RuntimeException ignored) {
            chance = base;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("species", speciesId == null ? "" : speciesId);
        data.put("geneId", geneId);
        data.put("mode", "default");
        data.put("bothParents", false);
        MechanicOutcome hooked = ExtensionHooks.mechanic(MechanicPoint.INHERITANCE_CHANCE,
                speciesId == null ? "" : speciesId, data, chance);
        if (hooked.cancelled()) {
            return 0.0D;
        }
        if (hooked.value() instanceof Number number) {
            chance = number.doubleValue();
        }
        return Math.max(0.0D, Math.min(1.0D, chance));
    }

    /** Returns true when the two parents' gene sets conflict with each other (diagnostic helper). */
    public static boolean parentsConflict(Genome parentA, Genome parentB) {
        Genome a = parentA == null ? Genome.empty() : parentA;
        Genome b = parentB == null ? Genome.empty() : parentB;
        for (GeneAllele alleleA : a.alleles()) {
            for (GeneAllele alleleB : b.alleles()) {
                GeneDefinition defA = com.genecore.foundation.gene.GeneRegistry.get(alleleA.geneId());
                GeneDefinition defB = com.genecore.foundation.gene.GeneRegistry.get(alleleB.geneId());
                if (defA != null && defA.conflictsWith(alleleB.geneId())) {
                    return true;
                }
                if (defB != null && defB.conflictsWith(alleleA.geneId())) {
                    return true;
                }
            }
        }
        return false;
    }
}
