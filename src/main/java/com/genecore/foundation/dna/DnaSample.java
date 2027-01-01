package com.genecore.foundation.dna;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import com.genecore.foundation.core.FoundationVersion;
import com.genecore.foundation.gene.GeneAllele;
import com.genecore.foundation.gene.GeneRegistry;
import com.genecore.foundation.gene.Genome;

/**
 * Unified DNA sample: the portable, copyable carrier of an organism's long-term genetic
 * information (species + allele list + traced mutation event).
 *
 * <p>DNA samples are stored on a small number of generic items through data components - there is
 * never one item per gene combination and never one item per base. This value object is the single
 * model all DNA operations (save, copy, extract, edit) work on; the item layer only converts
 * to/from its data components.</p>
 */
public record DnaSample(int schemaVersion, String speciesId, List<GeneAllele> alleles,
        String mutationSource, String mutationGene) {

    public static final Codec<DnaSample> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.INT.optionalFieldOf("schema", FoundationVersion.DNA_SAMPLE_SCHEMA)
                    .forGetter(DnaSample::schemaVersion),
            Codec.STRING.optionalFieldOf("species", "").forGetter(DnaSample::speciesId),
            GeneAllele.CODEC.listOf().optionalFieldOf("alleles", List.of()).forGetter(DnaSample::alleles),
            Codec.STRING.optionalFieldOf("mutation_source", "").forGetter(DnaSample::mutationSource),
            Codec.STRING.optionalFieldOf("mutation_gene", "").forGetter(DnaSample::mutationGene)
    ).apply(inst, DnaSample::new));

    public DnaSample {
        schemaVersion = schemaVersion <= 0 ? FoundationVersion.DNA_SAMPLE_SCHEMA : schemaVersion;
        speciesId = speciesId == null ? "" : speciesId.trim();
        alleles = alleles == null ? List.of() : List.copyOf(alleles);
        mutationSource = mutationSource == null ? "" : mutationSource.trim();
        mutationGene = GeneRegistry.normalize(mutationGene);
    }

    /** Extracts a DNA sample from a genome (the "extraction" operation of the DNA workflow). */
    public static DnaSample extract(String speciesId, Genome genome, String mutationSource, String mutationGene) {
        Genome safe = genome == null ? Genome.empty() : genome;
        return new DnaSample(FoundationVersion.DNA_SAMPLE_SCHEMA, speciesId, safe.alleles(),
                mutationSource, mutationGene);
    }

    public static DnaSample extract(String speciesId, Genome genome) {
        return extract(speciesId, genome, "", "");
    }

    public Genome toGenome() {
        return new Genome(this.alleles);
    }

    public int geneCount() {
        return this.alleles.size();
    }

    public boolean hasGene(String geneId) {
        String path = GeneRegistry.normalize(geneId);
        for (GeneAllele allele : this.alleles) {
            if (allele.geneId().equals(path)) {
                return true;
            }
        }
        return false;
    }

    public List<String> geneIds() {
        List<String> ids = new ArrayList<>(this.alleles.size());
        for (GeneAllele allele : this.alleles) {
            ids.add(allele.geneId());
        }
        return List.copyOf(ids);
    }

    public boolean hasMutationTrace() {
        return !this.mutationSource.isEmpty() && !this.mutationGene.isEmpty();
    }

    public DnaSample withAlleles(List<GeneAllele> newAlleles) {
        return new DnaSample(this.schemaVersion, this.speciesId, newAlleles, this.mutationSource,
                this.mutationGene);
    }

    public DnaSample withSpecies(String species) {
        return new DnaSample(this.schemaVersion, species, this.alleles, this.mutationSource,
                this.mutationGene);
    }

    public DnaSample withMutationTrace(String source, String geneId) {
        return new DnaSample(this.schemaVersion, this.speciesId, this.alleles, source, geneId);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof DnaSample sample)) {
            return false;
        }
        return this.schemaVersion == sample.schemaVersion
                && this.speciesId.equals(sample.speciesId) && this.alleles.equals(sample.alleles)
                && this.mutationSource.equals(sample.mutationSource)
                && this.mutationGene.equals(sample.mutationGene);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.schemaVersion, this.speciesId, this.alleles, this.mutationSource,
                this.mutationGene);
    }
}
