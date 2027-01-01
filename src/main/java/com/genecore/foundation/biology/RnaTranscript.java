package com.genecore.foundation.biology;

import com.genecore.foundation.gene.GeneRegistry;

/**
 * A temporary transcription product of one expressed gene. RNA is never an item and never
 * persisted: transcripts live only inside an {@link RnaTransientPool} until they are translated
 * into proteins or expire.
 */
public record RnaTranscript(String transcriptId, String geneId, long createdAtTick, int ttlTicks) {
    public RnaTranscript {
        transcriptId = transcriptId == null ? "" : transcriptId;
        geneId = GeneRegistry.normalize(geneId);
        ttlTicks = Math.max(1, ttlTicks);
    }

    /** True once the transcript has outlived its TTL and must be released. */
    public boolean expired(long nowTick) {
        return nowTick - this.createdAtTick >= this.ttlTicks;
    }
}
