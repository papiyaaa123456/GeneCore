package com.genecore.foundation.dna;

import java.util.ArrayList;
import java.util.List;

import com.genecore.foundation.gene.GeneAllele;
import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.gene.GeneRegistry;

/**
 * Pure DNA sample operations: save (immutable value + codec), copy, extract and edit. All rules
 * are resolved through the unified {@link GeneRegistry}, so the DNA layer never hard-codes genes.
 */
public final class DnaSampleService {
    /** Mirrors {@code MutationRiskEngine.MAX_GENES}: a genome can never exceed 8 genes. */
    public static final int MAX_GENES = 8;

    public enum EditStatus {
        OK,
        UNKNOWN_GENE,
        DUPLICATE_GENE,
        INCOMPATIBLE_SPECIES,
        CONFLICT,
        GENE_LIMIT_REACHED,
        GENE_ABSENT
    }

    /** Result of an edit operation: the original sample is never mutated. */
    public record EditResult(EditStatus status, DnaSample sample) {
        public boolean success() {
            return this.status == EditStatus.OK;
        }
    }

    private DnaSampleService() {
    }

    /** DNA samples are immutable, so copying is an identity operation that callers can rely on. */
    public static DnaSample copy(DnaSample sample) {
        return sample == null ? null : sample;
    }

    public static boolean canAdd(DnaSample sample, String geneId) {
        return checkAdd(sample, geneId) == EditStatus.OK;
    }

    public static EditStatus checkAdd(DnaSample sample, String geneId) {
        if (sample == null) {
            return EditStatus.UNKNOWN_GENE;
        }
        GeneDefinition definition = GeneRegistry.get(geneId);
        if (definition == null) {
            return EditStatus.UNKNOWN_GENE;
        }
        if (sample.hasGene(definition.id())) {
            return EditStatus.DUPLICATE_GENE;
        }
        if (!definition.isCompatibleWith(sample.speciesId())) {
            return EditStatus.INCOMPATIBLE_SPECIES;
        }
        for (GeneAllele existing : sample.alleles()) {
            GeneDefinition existingDefinition = GeneRegistry.get(existing.geneId());
            if (definition.conflictsWith(existing.geneId())
                    || (existingDefinition != null && existingDefinition.conflictsWith(definition.id()))) {
                return EditStatus.CONFLICT;
            }
        }
        if (sample.alleles().size() >= MAX_GENES) {
            return EditStatus.GENE_LIMIT_REACHED;
        }
        return EditStatus.OK;
    }

    /** Adds a gene to a DNA sample (checks species compatibility, conflicts, duplicates and cap). */
    public static EditResult addGene(DnaSample sample, String geneId) {
        EditStatus status = checkAdd(sample, geneId);
        if (status != EditStatus.OK) {
            return new EditResult(status, sample);
        }
        GeneDefinition definition = GeneRegistry.require(geneId);
        List<GeneAllele> alleles = new ArrayList<>(sample.alleles());
        alleles.add(new GeneAllele(definition.id(), false));
        return new EditResult(EditStatus.OK, sample.withAlleles(alleles));
    }

    /** Removes a gene from a DNA sample. */
    public static EditResult removeGene(DnaSample sample, String geneId) {
        if (sample == null || geneId == null) {
            return new EditResult(EditStatus.GENE_ABSENT, sample);
        }
        String path = GeneRegistry.normalize(geneId);
        List<GeneAllele> alleles = new ArrayList<>(sample.alleles());
        boolean removed = alleles.removeIf(allele -> allele.geneId().equals(path));
        if (!removed) {
            return new EditResult(EditStatus.GENE_ABSENT, sample);
        }
        return new EditResult(EditStatus.OK, sample.withAlleles(alleles));
    }

    /** Replaces the allele list as a whole while keeping species / mutation trace. */
    public static DnaSample withGeneIds(DnaSample sample, List<String> geneIds) {
        List<GeneAllele> alleles = new ArrayList<>();
        if (geneIds != null) {
            for (String raw : geneIds) {
                String path = GeneRegistry.normalize(raw);
                if (!path.isEmpty() && GeneRegistry.exists(path) && !containsGene(alleles, path)) {
                    alleles.add(new GeneAllele(path, false));
                }
            }
        }
        return sample.withAlleles(alleles);
    }

    private static boolean containsGene(List<GeneAllele> alleles, String geneId) {
        for (GeneAllele allele : alleles) {
            if (allele.geneId().equals(geneId)) {
                return true;
            }
        }
        return false;
    }
}
