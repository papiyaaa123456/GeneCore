package com.genecore.foundation.gene;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * One allele of an animal genome (foundation value object).
 *
 * @param geneId    gene id (path form, e.g. {@code crystal})
 * @param active    whether the allele is currently expressed (last expression result written back)
 */
public record GeneAllele(String geneId, boolean active) {
    public static final Codec<GeneAllele> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.STRING.fieldOf("gene").forGetter(GeneAllele::geneId),
            Codec.BOOL.optionalFieldOf("active", false).forGetter(GeneAllele::active)
    ).apply(inst, GeneAllele::new));

    public GeneAllele {
        geneId = GeneRegistry.normalize(geneId);
    }

    public GeneAllele withActive(boolean value) {
        return new GeneAllele(this.geneId, value);
    }
}
