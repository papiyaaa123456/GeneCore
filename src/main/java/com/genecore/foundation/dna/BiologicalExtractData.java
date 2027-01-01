package com.genecore.foundation.dna;

import java.util.Objects;

import com.genecore.foundation.core.FoundationVersion;
import com.genecore.foundation.core.VersionedCodec;
import com.genecore.foundation.gene.GeneRegistry;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Crude biological extract produced by the Gene Extractor. An extract references one candidate
 * gene plus its source species/provenance; it is not a finished DNA/RNA/protein sample tube and
 * must be purified in the PCR cycler before a canonical {@code genecore:dna_sample_tube} exists.
 */
public final class BiologicalExtractData {
    private static final Codec<BiologicalExtractData> RAW_CODEC = RecordCodecBuilder.create(inst -> inst.group(
            VersionedCodec.schemaField(FoundationVersion.BIOLOGICAL_EXTRACT_SCHEMA)
                    .forGetter(BiologicalExtractData::schemaVersion),
            Codec.STRING.optionalFieldOf("gene", "").forGetter(BiologicalExtractData::geneId),
            Codec.INT.optionalFieldOf("count", 1).forGetter(BiologicalExtractData::count),
            Codec.STRING.optionalFieldOf("source_species", "").forGetter(BiologicalExtractData::sourceSpecies),
            Codec.STRING.optionalFieldOf("source_kind", "gene_extraction").forGetter(BiologicalExtractData::sourceKind),
            Codec.STRING.optionalFieldOf("source_detail", "").forGetter(BiologicalExtractData::sourceDetail)
    ).apply(inst, BiologicalExtractData::new));

    public static final Codec<BiologicalExtractData> CODEC = RAW_CODEC;

    private final int schemaVersion;
    private final String geneId;
    private final int count;
    private final String sourceSpecies;
    private final String sourceKind;
    private final String sourceDetail;

    public BiologicalExtractData(int schemaVersion, String geneId, int count,
            String sourceSpecies, String sourceKind, String sourceDetail) {
        this.schemaVersion = schemaVersion <= 0 ? FoundationVersion.BIOLOGICAL_EXTRACT_SCHEMA : schemaVersion;
        this.geneId = geneId == null || geneId.isBlank() ? "" : GeneRegistry.normalize(geneId.trim());
        this.count = Math.max(1, Math.min(64, count));
        this.sourceSpecies = clean(sourceSpecies, "");
        this.sourceKind = clean(sourceKind, "gene_extraction");
        this.sourceDetail = clean(sourceDetail, "");
    }

    public static BiologicalExtractData single(String geneId, String sourceSpecies, String sourceKind, String sourceDetail) {
        return new BiologicalExtractData(FoundationVersion.BIOLOGICAL_EXTRACT_SCHEMA, geneId, 1,
                sourceSpecies, sourceKind, sourceDetail);
    }

    private static String clean(String raw, String fallback) {
        return raw == null || raw.isBlank() ? fallback : raw.trim();
    }

    public int schemaVersion() {
        return this.schemaVersion;
    }

    public String geneId() {
        return this.geneId;
    }

    public int count() {
        return this.count;
    }

    public String sourceSpecies() {
        return this.sourceSpecies;
    }

    public String sourceKind() {
        return this.sourceKind;
    }

    public String sourceDetail() {
        return this.sourceDetail;
    }

    public boolean isEmpty() {
        return this.geneId.isEmpty();
    }

    public String fingerprint() {
        return this.geneId + "x" + this.count + "|" + this.sourceSpecies + "|" + this.sourceKind + "|" + this.sourceDetail;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof BiologicalExtractData data)) {
            return false;
        }
        return this.schemaVersion == data.schemaVersion
                && this.count == data.count
                && this.geneId.equals(data.geneId)
                && this.sourceSpecies.equals(data.sourceSpecies)
                && this.sourceKind.equals(data.sourceKind)
                && this.sourceDetail.equals(data.sourceDetail);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.schemaVersion, this.geneId, this.count, this.sourceSpecies, this.sourceKind, this.sourceDetail);
    }
}
