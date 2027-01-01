package com.genecore.foundation.mutation;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import com.genecore.foundation.core.FoundationVersion;

/** One observed mutation event (history entry / audit record). */
public record MutationEvent(int schemaVersion, long sequence, String sourceId, String targetType, String geneId,
        int cycleIndex) {

    public static final Codec<MutationEvent> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.INT.optionalFieldOf("schema", FoundationVersion.MUTAGENESIS_SCHEMA)
                    .forGetter(MutationEvent::schemaVersion),
            Codec.LONG.optionalFieldOf("sequence", 0L).forGetter(MutationEvent::sequence),
            Codec.STRING.optionalFieldOf("source", MutationSource.NATURAL.id()).forGetter(MutationEvent::sourceId),
            Codec.STRING.optionalFieldOf("target", MutationTargetType.LIVE_ANIMAL.name())
                    .forGetter(MutationEvent::targetType),
            Codec.STRING.optionalFieldOf("gene", "").forGetter(MutationEvent::geneId),
            Codec.INT.optionalFieldOf("cycle", 0).forGetter(MutationEvent::cycleIndex)
    ).apply(inst, MutationEvent::new));

    public MutationEvent {
        schemaVersion = schemaVersion <= 0 ? FoundationVersion.MUTAGENESIS_SCHEMA : schemaVersion;
        sourceId = sourceId == null || sourceId.isBlank() ? MutationSource.NATURAL.id() : sourceId.trim();
        targetType = targetType == null || targetType.isBlank() ? MutationTargetType.LIVE_ANIMAL.name()
                : targetType.trim();
        geneId = geneId == null ? "" : geneId.trim();
        cycleIndex = Math.max(0, cycleIndex);
    }
}
