package com.genecore.foundation.dna;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.genecore.foundation.core.FoundationVersion;
import com.genecore.foundation.core.VersionedCodec;
import com.genecore.foundation.gene.GeneRegistry;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Stage 21 unified DNA payload stored on every {@code genecore:dna_sample_tube} item.
 *
 * <p>It is deliberately a pure gene collection: gene ids, per-gene copy counts and provenance.
 * Per the Stage 21 scope there is no DNA quality score, no DNA quality tier, no expression
 * switch and no gene ordering - every gene present participates in transcription/expression.
 * Collection order is canonicalized by registry order only for deterministic equality; it is not
 * genetic information.</p>
 */
public final class DnaData {
    private static final Codec<DnaData> RAW_CODEC = RecordCodecBuilder.create(inst -> inst.group(
            VersionedCodec.schemaField(FoundationVersion.DNA_DATA_SCHEMA)
                    .forGetter(DnaData::schemaVersion),
            Codec.STRING.optionalFieldOf("type", "").forGetter(data -> data.type() == null ? "" : data.type().id()),
            DnaGeneEntry.CODEC.listOf().optionalFieldOf("genes", List.of()).forGetter(DnaData::genes),
            Codec.STRING.optionalFieldOf("source_kind", "").forGetter(DnaData::sourceKind),
            Codec.STRING.optionalFieldOf("source_species", "").forGetter(DnaData::sourceSpecies),
            Codec.STRING.optionalFieldOf("source_detail", "").forGetter(DnaData::sourceDetail)
    ).apply(inst, DnaData::fromCodec));

    /** Lenient decode (old payloads default the version) and explicit-version encode. */
    public static final Codec<DnaData> CODEC = RAW_CODEC;

    private final int schemaVersion;
    private final DnaDataType type;
    private final List<DnaGeneEntry> genes;
    private final String sourceKind;
    private final String sourceSpecies;
    private final String sourceDetail;

    public DnaData(int schemaVersion, DnaDataType type, List<DnaGeneEntry> genes,
            String sourceKind, String sourceSpecies, String sourceDetail) {
        this.schemaVersion = schemaVersion <= 0 ? FoundationVersion.DNA_DATA_SCHEMA : schemaVersion;
        this.genes = canonicalize(genes);
        DnaDataType requested = type;
        if (this.genes.isEmpty()) {
            this.type = requested == null ? DnaDataType.MULTI_GENE : requested;
        } else if (requested == DnaDataType.COMPLETE_GENOME) {
            this.type = DnaDataType.COMPLETE_GENOME;
        } else if (requested == DnaDataType.SINGLE_GENE && isSingle(this.genes)) {
            this.type = DnaDataType.SINGLE_GENE;
        } else {
            this.type = inferType(this.genes);
        }
        this.sourceKind = clean(sourceKind, "unknown");
        this.sourceSpecies = clean(sourceSpecies, "");
        this.sourceDetail = clean(sourceDetail, "");
    }

    private static DnaData fromCodec(int schemaVersion, String typeId, List<DnaGeneEntry> genes,
            String sourceKind, String sourceSpecies, String sourceDetail) {
        DnaDataType parsed = DnaDataType.fromId(typeId);
        return new DnaData(schemaVersion, parsed, genes, sourceKind, sourceSpecies, sourceDetail);
    }

    public static DnaData of(DnaDataType type, List<DnaGeneEntry> genes,
            String sourceKind, String sourceSpecies, String sourceDetail) {
        return new DnaData(FoundationVersion.DNA_DATA_SCHEMA, type, genes, sourceKind, sourceSpecies, sourceDetail);
    }

    public static DnaData single(String geneId, String sourceKind, String sourceSpecies, String sourceDetail) {
        return new DnaData(FoundationVersion.DNA_DATA_SCHEMA, DnaDataType.SINGLE_GENE,
                List.of(new DnaGeneEntry(geneId, 1)), sourceKind, sourceSpecies, sourceDetail);
    }

    public static DnaData genome(List<DnaGeneEntry> genes, String sourceSpecies, String sourceDetail) {
        return new DnaData(FoundationVersion.DNA_DATA_SCHEMA, DnaDataType.COMPLETE_GENOME,
                genes, "animal_genome", sourceSpecies, sourceDetail);
    }

    /** Rebuilds a DNA payload from flat gene ids (legacy adapters), one copy per distinct id. */
    public static DnaData fromGeneIds(List<String> geneIds, String sourceKind, String sourceSpecies, String detail) {
        List<DnaGeneEntry> entries = new ArrayList<>();
        if (geneIds != null) {
            for (String geneId : geneIds) {
                entries.add(new DnaGeneEntry(geneId, 1));
            }
        }
        DnaData provisional = new DnaData(FoundationVersion.DNA_DATA_SCHEMA, null, entries,
                sourceKind, sourceSpecies, detail);
        return new DnaData(FoundationVersion.DNA_DATA_SCHEMA, provisional.type(), provisional.genes(),
                sourceKind, sourceSpecies, detail);
    }

    private static List<DnaGeneEntry> canonicalize(List<DnaGeneEntry> input) {
        if (input == null || input.isEmpty()) {
            return List.of();
        }
        Map<String, Integer> merged = new LinkedHashMap<>();
        for (DnaGeneEntry entry : input) {
            if (entry == null) {
                continue;
            }
            merged.merge(entry.geneId(), entry.count(), Integer::sum);
        }
        List<DnaGeneEntry> result = new ArrayList<>(merged.size());
        for (Map.Entry<String, Integer> e : merged.entrySet()) {
            result.add(new DnaGeneEntry(e.getKey(), e.getValue()));
        }
        result.sort(Comparator.comparingInt((DnaGeneEntry e) -> registryOrder(e.geneId()))
                .thenComparing(DnaGeneEntry::geneId));
        return Collections.unmodifiableList(result);
    }

    private static int registryOrder(String geneId) {
        int index = GeneRegistry.indexOf(geneId);
        return index < 0 ? Integer.MAX_VALUE : index;
    }

    private static boolean isSingle(List<DnaGeneEntry> entries) {
        return entries.size() == 1 && entries.get(0).count() == 1;
    }

    private static DnaDataType inferType(List<DnaGeneEntry> entries) {
        if (entries.isEmpty()) {
            return DnaDataType.MULTI_GENE;
        }
        return isSingle(entries) ? DnaDataType.SINGLE_GENE : DnaDataType.MULTI_GENE;
    }

    private static String clean(String raw, String fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        return raw.trim();
    }

    public int schemaVersion() {
        return this.schemaVersion;
    }

    public DnaDataType type() {
        return this.type;
    }

    /** Canonical, unmodifiable gene collection. */
    public List<DnaGeneEntry> genes() {
        return this.genes;
    }

    public List<String> geneIds() {
        List<String> ids = new ArrayList<>(this.genes.size());
        for (DnaGeneEntry entry : this.genes) {
            ids.add(entry.geneId());
        }
        return Collections.unmodifiableList(ids);
    }

    public Map<String, Integer> geneCounts() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (DnaGeneEntry entry : this.genes) {
            counts.put(entry.geneId(), entry.count());
        }
        return Collections.unmodifiableMap(counts);
    }

    public boolean isEmpty() {
        return this.genes.isEmpty();
    }

    public boolean contains(String geneId) {
        return countOf(geneId) > 0;
    }

    public int countOf(String geneId) {
        String path = GeneRegistry.normalize(geneId);
        for (DnaGeneEntry entry : this.genes) {
            if (entry.geneId().equals(path)) {
                return entry.count();
            }
        }
        return 0;
    }

    public int distinctGenes() {
        return this.genes.size();
    }

    public int totalCopies() {
        int total = 0;
        for (DnaGeneEntry entry : this.genes) {
            total += entry.count();
        }
        return total;
    }

    public boolean isSingleGene() {
        return this.type == DnaDataType.SINGLE_GENE && isSingle(this.genes);
    }

    public boolean isCompleteGenome() {
        return this.type == DnaDataType.COMPLETE_GENOME;
    }

    public String sourceKind() {
        return this.sourceKind;
    }

    public String sourceSpecies() {
        return this.sourceSpecies;
    }

    public String sourceDetail() {
        return this.sourceDetail;
    }

    public boolean hasSourceSpecies() {
        return !this.sourceSpecies.isEmpty();
    }

    /** Stable content fingerprint used for copy verification and logs. */
    public String fingerprint() {
        StringBuilder sb = new StringBuilder();
        sb.append(this.type.id()).append('|');
        for (DnaGeneEntry entry : this.genes) {
            sb.append(entry.geneId()).append('x').append(entry.count()).append(';');
        }
        sb.append('|').append(this.sourceKind).append('|').append(this.sourceSpecies).append('|')
                .append(this.sourceDetail);
        return sb.toString();
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof DnaData data)) {
            return false;
        }
        return this.schemaVersion == data.schemaVersion
                && this.type == data.type
                && this.genes.equals(data.genes)
                && this.sourceKind.equals(data.sourceKind)
                && this.sourceSpecies.equals(data.sourceSpecies)
                && this.sourceDetail.equals(data.sourceDetail);
    }

    @Override
    public int hashCode() {
        int result = this.schemaVersion;
        result = 31 * result + this.type.hashCode();
        result = 31 * result + this.genes.hashCode();
        result = 31 * result + this.sourceKind.hashCode();
        result = 31 * result + this.sourceSpecies.hashCode();
        result = 31 * result + this.sourceDetail.hashCode();
        return result;
    }

    @Override
    public String toString() {
        return "DnaData{" + this.type.id() + ", " + this.genes + ", source=" + this.sourceKind
                + "/" + this.sourceSpecies + "}";
    }
}
