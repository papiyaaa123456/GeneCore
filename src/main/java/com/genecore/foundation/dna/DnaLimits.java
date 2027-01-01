package com.genecore.foundation.dna;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.gene.GeneRegistry;

/**
 * Stage 21 per-gene DNA copy limits. Ordinary genes may appear several times in one DNA sample
 * (default 4 copies); mutation-only / special genes default to a single copy. Every gene can be
 * configured individually; there is no silent truncation anywhere - an edit that would exceed a
 * limit is rejected as a whole.
 */
public final class DnaLimits {
    public static final int DEFAULT_LIMIT = 4;
    public static final int SPECIAL_LIMIT = 1;
    public static final int MAX_LIMIT = 64;

    private static final Map<String, Integer> OVERRIDES = new LinkedHashMap<>();

    private DnaLimits() {
    }

    /** Configures a per-gene copy limit (1..{@link #MAX_LIMIT}); returns the effective limit. */
    public static synchronized int configure(String geneId, int limit) {
        String path = GeneRegistry.normalize(geneId);
        if (path.isEmpty() || !GeneRegistry.exists(path)) {
            throw new IllegalArgumentException("unknown gene for DNA copy limit: " + geneId);
        }
        int clamped = Math.max(1, Math.min(MAX_LIMIT, limit));
        OVERRIDES.put(path, clamped);
        return clamped;
    }

    public static synchronized void resetOverrides() {
        OVERRIDES.clear();
    }

    public static synchronized int limitOf(String geneId) {
        String path = GeneRegistry.normalize(geneId);
        Integer configured = OVERRIDES.get(path);
        if (configured != null) {
            return configured;
        }
        GeneDefinition definition = GeneRegistry.get(path);
        if (definition == null) {
            return SPECIAL_LIMIT;
        }
        return definition.mutationOnly() ? SPECIAL_LIMIT : DEFAULT_LIMIT;
    }

    public static synchronized Map<String, Integer> overrides() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(OVERRIDES));
    }

    public static boolean isSpecial(String geneId) {
        GeneDefinition definition = GeneRegistry.get(geneId);
        return definition != null && definition.mutationOnly();
    }
}
