package com.genecore.foundation.phenotype;

/** Layered LRU caches for effect resolution, appearance resolution and final phenotypes. */
public final class PhenotypeCache {
    public static final int DEFAULT_CAPACITY = 2048;
    private static final PhenotypeCache SHARED = new PhenotypeCache(DEFAULT_CAPACITY);

    public record Stats(long phenotypeHits, long phenotypeMisses, long effectHits, long effectMisses,
            long appearanceHits, long appearanceMisses, long evictions) {
    }

    public record EffectKey(String activeGeneFingerprint, String speciesId, String growthStage,
            float growthFactor, String combinationId, int expressionVersion, long geneRegistryVersion,
            long effectRulesVersion, long combinerVersion, long contributorVersion, long abilityVersion,
            long mechanicVersion) {
    }

    public record AppearanceKey(String speciesId, String growthStage, float growthFactor,
            java.util.List<String> traits, long traitConfigVersion, long adapterVersion, long mechanicVersion) {
    }

    public record PhenotypeKey(String genomeFingerprint, String activeGeneFingerprint, int expressionVersion,
            String speciesId, String growthStage, float growthFactor, String combinationId,
            long geneRegistryVersion, long effectRulesVersion, long combinerVersion, long contributorVersion,
            long abilityVersion, long traitConfigVersion, long adapterVersion, long mechanicVersion, int schema) {
    }

    private final int capacity;
    private final java.util.LinkedHashMap<EffectKey, EffectResolution> effects;
    private final java.util.LinkedHashMap<AppearanceKey, ResolvedAppearance> appearances;
    private final java.util.LinkedHashMap<PhenotypeKey, ResolvedPhenotype> phenotypes;
    private long phenotypeHits;
    private long phenotypeMisses;
    private long effectHits;
    private long effectMisses;
    private long appearanceHits;
    private long appearanceMisses;
    private long evictions;

    public PhenotypeCache(int capacity) {
        this.capacity = Math.max(16, capacity);
        this.effects = lru(this.capacity);
        this.appearances = lru(Math.max(16, this.capacity / 2));
        this.phenotypes = lru(this.capacity);
    }

    private static <K, V> java.util.LinkedHashMap<K, V> lru(int max) {
        return new java.util.LinkedHashMap<>(max, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(java.util.Map.Entry<K, V> eldest) {
                return this.size() > max;
            }
        };
    }

    public static PhenotypeCache shared() {
        return SHARED;
    }

    public synchronized EffectResolution getEffect(EffectKey key) {
        EffectResolution value = this.effects.get(key);
        if (value == null) {
            this.effectMisses++;
        } else {
            this.effectHits++;
        }
        return value;
    }

    public synchronized void putEffect(EffectKey key, EffectResolution value) {
        if (this.effects.containsKey(key)) {
            this.effects.put(key, value);
            return;
        }
        if (this.effects.size() >= this.capacity) {
            this.evictions++;
        }
        this.effects.put(key, value);
    }

    public synchronized ResolvedAppearance getAppearance(AppearanceKey key) {
        ResolvedAppearance value = this.appearances.get(key);
        if (value == null) {
            this.appearanceMisses++;
        } else {
            this.appearanceHits++;
        }
        return value;
    }

    public synchronized void putAppearance(AppearanceKey key, ResolvedAppearance value) {
        if (!this.appearances.containsKey(key) && this.appearances.size() >= Math.max(16, this.capacity / 2)) {
            this.evictions++;
        }
        this.appearances.put(key, value);
    }

    public synchronized ResolvedPhenotype getPhenotype(PhenotypeKey key) {
        ResolvedPhenotype value = this.phenotypes.get(key);
        if (value == null) {
            this.phenotypeMisses++;
        } else {
            this.phenotypeHits++;
        }
        return value;
    }

    public synchronized void putPhenotype(PhenotypeKey key, ResolvedPhenotype value) {
        if (!this.phenotypes.containsKey(key) && this.phenotypes.size() >= this.capacity) {
            this.evictions++;
        }
        this.phenotypes.put(key, value);
    }

    public synchronized Stats stats() {
        return new Stats(this.phenotypeHits, this.phenotypeMisses, this.effectHits, this.effectMisses,
                this.appearanceHits, this.appearanceMisses, this.evictions);
    }

    public synchronized void resetStats() {
        this.phenotypeHits = 0;
        this.phenotypeMisses = 0;
        this.effectHits = 0;
        this.effectMisses = 0;
        this.appearanceHits = 0;
        this.appearanceMisses = 0;
        this.evictions = 0;
    }

    public synchronized void clear() {
        this.effects.clear();
        this.appearances.clear();
        this.phenotypes.clear();
    }

    public synchronized int size() {
        return this.phenotypes.size();
    }

    /** Coarse memory estimate used by performance diagnostics (bytes). */
    public synchronized long estimatedBytes() {
        return (long) this.phenotypes.size() * 2048L + (long) this.effects.size() * 512L
                + (long) this.appearances.size() * 768L;
    }
}
