package com.genecore.foundation.runtime;

import com.genecore.foundation.dna.DnaSample;
import com.genecore.foundation.gene.Genome;
import com.genecore.genecore.GeneticProfile;

/**
 * Stage 19 runtime bridge between the legacy {@link GeneticProfile} attachment and the unified
 * foundation models ({@link Genome}, {@link DnaSample}).
 *
 * <p>All conversions are lossless in the genetic sense: alleles (id, active flag),
 * combination and the traced mutation event survive a profile -> genome -> profile or
 * profile -> DNA sample -> profile round trip.</p>
 */
public final class GenomeBridge {
    private GenomeBridge() {
    }

    public static Genome genomeOf(GeneticProfile profile) {
        return profile == null ? Genome.empty() : profile.genome();
    }

    public static GeneticProfile profileOf(Genome genome) {
        return GeneticProfile.fromGenome(genome == null ? Genome.empty() : genome);
    }

    /** Extracts a portable DNA sample from an animal profile (no mutation -> no trace attached). */
    public static DnaSample sampleOf(String speciesId, GeneticProfile profile) {
        GeneticProfile p = profile == null ? new GeneticProfile() : profile;
        String gene = p.lastMutationGene();
        String source = gene.isEmpty() ? "" : p.mutationSource(gene);
        return DnaSample.extract(speciesId == null ? "" : speciesId, p.genome(), source, gene);
    }

    /** Rebuilds a profile from a DNA sample, restoring the mutation trace when present. */
    public static GeneticProfile profileOf(DnaSample sample) {
        if (sample == null) {
            return new GeneticProfile();
        }
        GeneticProfile profile = GeneticProfile.fromGenome(sample.toGenome());
        if (sample.hasMutationTrace() && profile.hasGene(sample.mutationGene())) {
            profile.addMutationCount(1);
            profile.recordMutationResult(sample.mutationGene(), sample.mutationSource());
        }
        return profile;
    }
}
