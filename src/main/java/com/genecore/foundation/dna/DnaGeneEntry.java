package com.genecore.foundation.dna;

import com.genecore.foundation.gene.GeneRegistry;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * One gene entry of a {@link DnaData} collection: a normalized gene id and how many copies of that
 * gene the DNA carries. Ordering is never genetic information; the collection is canonicalized by
 * registry order so equal contents always produce equal data.
 */
public record DnaGeneEntry(String geneId, int count) {
    public static final Codec<DnaGeneEntry> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.STRING.fieldOf("gene").forGetter(DnaGeneEntry::geneId),
            Codec.INT.optionalFieldOf("count", 1).forGetter(DnaGeneEntry::count)
    ).apply(inst, DnaGeneEntry::new));

    public DnaGeneEntry {
        geneId = GeneRegistry.normalize(geneId);
        if (geneId.isEmpty()) {
            throw new IllegalArgumentException("DNA gene entry requires a gene id");
        }
        if (count <= 0) {
            throw new IllegalArgumentException("DNA gene copy count must be positive: " + geneId);
        }
    }

    public DnaGeneEntry withCount(int nextCount) {
        return new DnaGeneEntry(this.geneId, nextCount);
    }
}
