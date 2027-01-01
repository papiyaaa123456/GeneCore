package com.genecore.foundation.biology;

import com.genecore.foundation.core.FoundationVersion;
import com.genecore.foundation.core.VersionedCodec;
import com.genecore.foundation.gene.GeneRegistry;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Stage 21 temporary RNA payload. This is deliberately a separate data structure from
 * {@link com.genecore.foundation.dna.DnaData}: it always names one RNA type, its source gene and
 * its target protein plus transcription/lifetime state. It is stored in device memory or passed
 * directly between adjacent devices, never as a bulk collectible item.
 */
public final class RnaData {
    private static final Codec<RnaData> RAW_CODEC = RecordCodecBuilder.create(inst -> inst.group(
            VersionedCodec.schemaField(FoundationVersion.RNA_DATA_SCHEMA)
                    .forGetter(RnaData::schemaVersion),
            Codec.STRING.fieldOf("rna_type").forGetter(RnaData::rnaTypeId),
            Codec.STRING.fieldOf("source_gene").forGetter(RnaData::sourceGeneId),
            Codec.STRING.fieldOf("protein").forGetter(RnaData::proteinId),
            Codec.STRING.optionalFieldOf("transcription_info", "").forGetter(RnaData::transcriptionInfo),
            Codec.BOOL.optionalFieldOf("valid", true).forGetter(RnaData::valid),
            Codec.LONG.optionalFieldOf("created_at", 0L).forGetter(RnaData::createdAtTick),
            Codec.INT.optionalFieldOf("ttl", RnaTypeRegistry.DEFAULT_TTL_TICKS).forGetter(RnaData::ttlTicks)
    ).apply(inst, RnaData::new));

    public static final Codec<RnaData> CODEC = RAW_CODEC;

    private final int schemaVersion;
    private final String rnaTypeId;
    private final String sourceGeneId;
    private final String proteinId;
    private final String transcriptionInfo;
    private final boolean valid;
    private final long createdAtTick;
    private final int ttlTicks;

    public RnaData(int schemaVersion, String rnaTypeId, String sourceGeneId, String proteinId,
            String transcriptionInfo, boolean valid, long createdAtTick, int ttlTicks) {
        this.schemaVersion = schemaVersion <= 0 ? FoundationVersion.RNA_DATA_SCHEMA : schemaVersion;
        this.rnaTypeId = RnaType.normalizeId(rnaTypeId);
        this.sourceGeneId = GeneRegistry.normalize(sourceGeneId);
        this.proteinId = proteinId == null ? "" : proteinId.trim();
        this.transcriptionInfo = transcriptionInfo == null ? "" : transcriptionInfo.trim();
        this.valid = valid;
        this.createdAtTick = Math.max(0L, createdAtTick);
        this.ttlTicks = Math.max(1, ttlTicks);
    }

    public static RnaData of(RnaType type, String transcriptionInfo, long createdAtTick, int ttlTicks) {
        RnaType actual = type == null ? null : type;
        return new RnaData(FoundationVersion.RNA_DATA_SCHEMA,
                actual == null ? "" : actual.id(),
                actual == null ? "" : actual.sourceGeneId(),
                actual == null ? "" : actual.proteinId(),
                transcriptionInfo, true, createdAtTick, ttlTicks);
    }

    public int schemaVersion() {
        return this.schemaVersion;
    }

    public String rnaTypeId() {
        return this.rnaTypeId;
    }

    public String sourceGeneId() {
        return this.sourceGeneId;
    }

    public String proteinId() {
        return this.proteinId;
    }

    public String transcriptionInfo() {
        return this.transcriptionInfo;
    }

    public boolean valid() {
        return this.valid;
    }

    public long createdAtTick() {
        return this.createdAtTick;
    }

    public int ttlTicks() {
        return this.ttlTicks;
    }

    public long expiresAtTick() {
        return this.createdAtTick + this.ttlTicks;
    }

    public boolean expired(long nowTick) {
        return nowTick >= this.expiresAtTick();
    }

    public boolean usable(long nowTick) {
        return this.valid && !this.expired(nowTick);
    }

    public RnaData withValid(boolean nextValid) {
        return new RnaData(this.schemaVersion, this.rnaTypeId, this.sourceGeneId, this.proteinId,
                this.transcriptionInfo, nextValid, this.createdAtTick, this.ttlTicks);
    }

    public RnaData withTranscriptionInfo(String info) {
        return new RnaData(this.schemaVersion, this.rnaTypeId, this.sourceGeneId, this.proteinId,
                info, this.valid, this.createdAtTick, this.ttlTicks);
    }

    public RnaData withCreatedAt(long tick, int ttl) {
        return new RnaData(this.schemaVersion, this.rnaTypeId, this.sourceGeneId, this.proteinId,
                this.transcriptionInfo, this.valid, tick, ttl);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof RnaData rna)) {
            return false;
        }
        return this.schemaVersion == rna.schemaVersion
                && this.rnaTypeId.equals(rna.rnaTypeId)
                && this.sourceGeneId.equals(rna.sourceGeneId)
                && this.proteinId.equals(rna.proteinId)
                && this.transcriptionInfo.equals(rna.transcriptionInfo)
                && this.valid == rna.valid
                && this.createdAtTick == rna.createdAtTick
                && this.ttlTicks == rna.ttlTicks;
    }

    @Override
    public int hashCode() {
        int result = this.schemaVersion;
        result = 31 * result + this.rnaTypeId.hashCode();
        result = 31 * result + this.sourceGeneId.hashCode();
        result = 31 * result + this.proteinId.hashCode();
        result = 31 * result + this.transcriptionInfo.hashCode();
        result = 31 * result + (this.valid ? 1 : 0);
        result = 31 * result + Long.hashCode(this.createdAtTick);
        result = 31 * result + this.ttlTicks;
        return result;
    }

    @Override
    public String toString() {
        return "RnaData{" + this.rnaTypeId + ", gene=" + this.sourceGeneId + ", protein=" + this.proteinId
                + ", valid=" + this.valid + ", expires=" + this.expiresAtTick() + "}";
    }
}
