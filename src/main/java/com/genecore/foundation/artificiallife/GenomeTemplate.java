package com.genecore.foundation.artificiallife;

import java.util.List;

import com.genecore.foundation.gene.Genome;
import com.genecore.foundation.gene.GeneRegistry;

/**
 * A named synthetic genome template for the future artificial-life module: species, allele list
 * that a designer or add-on can use as a starting point for synthetic organisms.
 */
public record GenomeTemplate(String id, String speciesId, Genome genome, String origin) {
    public GenomeTemplate {
        id = id == null ? "" : id.trim();
        speciesId = speciesId == null ? "" : speciesId.trim();
        genome = genome == null ? Genome.empty() : genome;
        origin = origin == null ? "artificial_life" : origin.trim();
    }

    /** Keys of all alleles of this template (convenience for the future incubator UI). */
    public List<String> geneIds() {
        return this.genome.allGeneIds();
    }

    public boolean referencesOnlyKnownGenes() {
        for (String geneId : this.genome.allGeneIds()) {
            if (!GeneRegistry.exists(geneId)) {
                return false;
            }
        }
        return true;
    }
}
