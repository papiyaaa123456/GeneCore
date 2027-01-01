package com.genecore.foundation.biology;

import com.genecore.foundation.core.FoundationVersion;
import com.genecore.foundation.core.VersionedCodec;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Stage 21 data stored on the single unified {@code genecore:protein_sample_tube} item. It only identifies a
 * registered natural protein; artificial protein design/editing/fusion is intentionally absent
 * from the main mod.
 */
public final class ProteinData {
    private static final Codec<ProteinData> RAW_CODEC = RecordCodecBuilder.create(inst -> inst.group(
            VersionedCodec.schemaField(FoundationVersion.PROTEIN_DATA_SCHEMA)
                    .forGetter(ProteinData::schemaVersion),
            Codec.STRING.fieldOf("protein").forGetter(ProteinData::proteinId),
            Codec.STRING.optionalFieldOf("source", "protein_synthesizer").forGetter(ProteinData::sourceKind)
    ).apply(inst, ProteinData::new));

    public static final Codec<ProteinData> CODEC = RAW_CODEC;

    private final int schemaVersion;
    private final String proteinId;
    private final String sourceKind;

    public ProteinData(int schemaVersion, String proteinId, String sourceKind) {
        this.schemaVersion = schemaVersion <= 0 ? FoundationVersion.PROTEIN_DATA_SCHEMA : schemaVersion;
        this.proteinId = proteinId == null ? "" : proteinId.trim();
        this.sourceKind = sourceKind == null || sourceKind.isBlank() ? "protein_synthesizer" : sourceKind.trim();
    }

    public static ProteinData of(String proteinId, String sourceKind) {
        return new ProteinData(FoundationVersion.PROTEIN_DATA_SCHEMA, proteinId, sourceKind);
    }

    public int schemaVersion() {
        return this.schemaVersion;
    }

    public String proteinId() {
        return this.proteinId;
    }

    public String sourceKind() {
        return this.sourceKind;
    }

    public boolean refersToRegisteredProtein() {
        return ProteinRegistry.get(this.proteinId) != null;
    }

    public boolean isMaterializable() {
        ProteinDefinition protein = ProteinRegistry.get(this.proteinId);
        return protein != null && ProteinRegistry.materializable(protein);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ProteinData data)) {
            return false;
        }
        return this.schemaVersion == data.schemaVersion
                && this.proteinId.equals(data.proteinId)
                && this.sourceKind.equals(data.sourceKind);
    }

    @Override
    public int hashCode() {
        int result = this.schemaVersion;
        result = 31 * result + this.proteinId.hashCode();
        result = 31 * result + this.sourceKind.hashCode();
        return result;
    }

    @Override
    public String toString() {
        return "ProteinData{" + this.proteinId + ", source=" + this.sourceKind + "}";
    }
}
