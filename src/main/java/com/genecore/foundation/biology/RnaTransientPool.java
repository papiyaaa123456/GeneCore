package com.genecore.foundation.biology;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import com.genecore.foundation.gene.GeneAllele;
import com.genecore.foundation.gene.GeneRegistry;

/**
 * Bounded, short-lived RNA pool used during one gene expression pass.
 *
 * <p>Lifecycle: {@link #transcribe} (DNA -> temporary transcripts) -> {@link #translateAll}
 * (transcripts -> functional proteins) -> {@link #releaseAll} (all temporary data dropped).
 * Nothing here is persisted or turned into items, so RNA never accumulates in saves. A pool is
 * bounded by {@code maxTranscripts} and every transcript carries a TTL that {@link #sweep(long)}
 * enforces for pools kept across ticks.</p>
 */
public final class RnaTransientPool {
    public static final int DEFAULT_TTL_TICKS = 20;
    public static final int DEFAULT_MAX_TRANSCRIPTS = 64;

    private final ArrayDeque<RnaTranscript> active = new ArrayDeque<>();
    private final int maxTranscripts;
    private final int ttlTicks;
    private long sequence;
    private long createdTotal;
    private long releasedTotal;
    private long expiredTotal;
    private int peakSize;

    public RnaTransientPool() {
        this(DEFAULT_MAX_TRANSCRIPTS, DEFAULT_TTL_TICKS);
    }

    public RnaTransientPool(int maxTranscripts, int ttlTicks) {
        this.maxTranscripts = Math.max(1, maxTranscripts);
        this.ttlTicks = Math.max(1, ttlTicks);
    }

    /** Transcribes the active alleles of a genome. */
    public List<RnaTranscript> transcribeGenome(Collection<GeneAllele> activeAlleles, long nowTick) {
        List<RnaTranscript> made = new ArrayList<>();
        if (activeAlleles == null) {
            return made;
        }
        for (GeneAllele allele : activeAlleles) {
            if (allele == null || !allele.active() || this.active.size() >= this.maxTranscripts) {
                continue;
            }
            String geneId = GeneRegistry.normalize(allele.geneId());
            if (geneId.isEmpty()) {
                continue;
            }
            RnaTranscript transcript = new RnaTranscript("rna-" + (++this.sequence), geneId, nowTick,
                    this.ttlTicks);
            this.active.addLast(transcript);
            made.add(transcript);
            this.createdTotal++;
        }
        this.peakSize = Math.max(this.peakSize, this.active.size());
        return made;
    }

    /** Convenience overload for callers that only have gene ids. */
    public List<RnaTranscript> transcribeIds(Collection<String> activeGeneIds, long nowTick) {
        List<RnaTranscript> made = new ArrayList<>();
        if (activeGeneIds == null) {
            return made;
        }
        for (String raw : activeGeneIds) {
            if (this.active.size() >= this.maxTranscripts) {
                break;
            }
            String geneId = GeneRegistry.normalize(raw);
            if (geneId.isEmpty()) {
                continue;
            }
            RnaTranscript transcript = new RnaTranscript("rna-" + (++this.sequence), geneId, nowTick,
                    this.ttlTicks);
            this.active.addLast(transcript);
            made.add(transcript);
            this.createdTotal++;
        }
        this.peakSize = Math.max(this.peakSize, this.active.size());
        return made;
    }

    /** Feeds every active transcript to the translator (used to build functional proteins). */
    public void translateAll(java.util.function.Consumer<RnaTranscript> translator) {
        if (translator == null) {
            return;
        }
        for (RnaTranscript transcript : this.active) {
            translator.accept(transcript);
        }
    }

    /** Drops every transcript of the finished expression pass; returns how many were released. */
    public int releaseAll() {
        int released = this.active.size();
        this.active.clear();
        this.releasedTotal += released;
        return released;
    }

    /** Removes transcripts older than their TTL; returns how many expired. */
    public int sweep(long nowTick) {
        int removed = 0;
        while (!this.active.isEmpty() && this.active.peekFirst().expired(nowTick)) {
            this.active.removeFirst();
            removed++;
        }
        // TTLs are per-transcript but identical within one pool; still scan defensively.
        if (removed == 0) {
            var iterator = this.active.iterator();
            while (iterator.hasNext()) {
                if (iterator.next().expired(nowTick)) {
                    iterator.remove();
                    removed++;
                }
            }
        }
        this.expiredTotal += removed;
        return removed;
    }

    public int size() {
        return this.active.size();
    }

    public boolean isEmpty() {
        return this.active.isEmpty();
    }

    public List<RnaTranscript> activeTranscripts() {
        return Collections.unmodifiableList(new ArrayList<>(this.active));
    }

    public int maxTranscripts() {
        return this.maxTranscripts;
    }

    public int ttlTicks() {
        return this.ttlTicks;
    }

    public long createdTotal() {
        return this.createdTotal;
    }

    public long releasedTotal() {
        return this.releasedTotal;
    }

    public long expiredTotal() {
        return this.expiredTotal;
    }

    public int peakSize() {
        return this.peakSize;
    }
}
