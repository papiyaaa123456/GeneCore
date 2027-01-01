package com.genecore.foundation.gene;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Immutable long-term genetic information of one organism: the allele list.
 *
 * <p>This is the unified genome model used by DNA samples, expression input, animal snapshots and
 * hosted (production chamber) records. It never stores expression results - those are derived by
 * the expression service and cached separately.</p>
 */
public final class Genome {
    public static final Codec<Genome> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            GeneAllele.CODEC.listOf().optionalFieldOf("alleles", List.of()).forGetter(Genome::alleles)
    ).apply(inst, Genome::new));

    private final List<GeneAllele> alleles;

    public Genome(List<GeneAllele> alleles) {
        List<GeneAllele> copy = new ArrayList<>();
        if (alleles != null) {
            for (GeneAllele allele : alleles) {
                if (allele != null && !allele.geneId().isEmpty()) {
                    copy.add(allele);
                }
            }
        }
        this.alleles = Collections.unmodifiableList(copy);
    }

    public static Genome empty() {
        return new Genome(List.of());
    }

    public List<GeneAllele> alleles() {
        return this.alleles;
    }

    public int size() {
        return this.alleles.size();
    }

    public boolean isEmpty() {
        return this.alleles.isEmpty();
    }

    public GeneAllele allele(String geneId) {
        String path = GeneRegistry.normalize(geneId);
        for (GeneAllele allele : this.alleles) {
            if (allele.geneId().equals(path)) {
                return allele;
            }
        }
        return null;
    }

    public boolean hasGene(String geneId) {
        return this.allele(geneId) != null;
    }

    public List<String> allGeneIds() {
        List<String> ids = new ArrayList<>(this.alleles.size());
        for (GeneAllele allele : this.alleles) {
            ids.add(allele.geneId());
        }
        return Collections.unmodifiableList(ids);
    }

    public List<String> activeGeneIds() {
        List<String> ids = new ArrayList<>();
        for (GeneAllele allele : this.alleles) {
            if (allele.active()) {
                ids.add(allele.geneId());
            }
        }
        return Collections.unmodifiableList(ids);
    }

    public int activeCount() {
        int count = 0;
        for (GeneAllele allele : this.alleles) {
            if (allele.active()) {
                count++;
            }
        }
        return count;
    }

    public Genome withAllele(GeneAllele allele) {
        List<GeneAllele> next = new ArrayList<>(this.alleles);
        for (int i = 0; i < next.size(); i++) {
            if (next.get(i).geneId().equals(allele.geneId())) {
                next.set(i, allele);
                return new Genome(next);
            }
        }
        next.add(allele);
        return new Genome(next);
    }

    public Genome withoutGene(String geneId) {
        String path = GeneRegistry.normalize(geneId);
        List<GeneAllele> next = new ArrayList<>(this.alleles);
        boolean removed = next.removeIf(allele -> allele.geneId().equals(path));
        return removed ? new Genome(next) : this;
    }

    public Genome withAlleles(List<GeneAllele> newAlleles) {
        return new Genome(newAlleles);
    }

    /**
     * Deterministic content fingerprint (every allele's id and active flag). Used as part of the
     * expression cache key so any genetic change invalidates the entry, while identical genomes
     * share the same fingerprint.
     */
    public String fingerprint() {
        List<GeneAllele> sorted = new ArrayList<>(this.alleles);
        sorted.sort(Comparator.comparing(GeneAllele::geneId));
        StringBuilder sb = new StringBuilder(16 + sorted.size() * 20);
        sb.append("g3|");
        for (GeneAllele allele : sorted) {
            sb.append(allele.geneId())
                    .append(':').append(allele.active() ? '1' : '0')
                    .append(';');
        }
        return sb.toString();
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Genome genome)) {
            return false;
        }
        return this.alleles.equals(genome.alleles);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.alleles);
    }

    @Override
    public String toString() {
        return "Genome[alleles=" + this.alleles + "]";
    }
}
