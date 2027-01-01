package com.genecore.foundation.expression;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Bounded LRU cache of expression results.
 *
 * <p>Eviction guarantee: the backing map is access-ordered and removes the least recently used
 * entry whenever {@link #capacity()} is exceeded, so the cache can never grow without bound. The
 * cache is an optimisation only - every entry is reproducible from raw genetic data via
 * {@link ExpressionService#evaluate(ExpressionInput)}.</p>
 */
public final class ExpressionCache {
    public static final int DEFAULT_CAPACITY = 2048;

    private static final ExpressionCache SHARED = new ExpressionCache(DEFAULT_CAPACITY);

    private final int capacity;
    private final LinkedHashMap<ExpressionCacheKey, ExpressionResult> entries;
    private long hits;
    private long misses;
    private long evictions;
    private long puts;

    public ExpressionCache(int capacity) {
        this.capacity = Math.max(1, capacity);
        this.entries = new LinkedHashMap<>(64, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<ExpressionCacheKey, ExpressionResult> eldest) {
                boolean evict = this.size() > ExpressionCache.this.capacity;
                if (evict) {
                    ExpressionCache.this.evictions++;
                }
                return evict;
            }
        };
    }

    /** Shared server-side cache used by the expression runtime. */
    public static ExpressionCache shared() {
        return SHARED;
    }

    public synchronized ExpressionResult get(ExpressionCacheKey key) {
        if (key == null) {
            return null;
        }
        ExpressionResult result = this.entries.get(key);
        if (result == null) {
            this.misses++;
        } else {
            this.hits++;
        }
        return result;
    }

    public synchronized void put(ExpressionCacheKey key, ExpressionResult result) {
        if (key == null || result == null) {
            return;
        }
        this.entries.put(key, result);
        this.puts++;
    }

    /** Drops every entry owned by one animal (e.g. on death/despawn) to free memory eagerly. */
    public synchronized int invalidateOwner(String ownerId) {
        if (ownerId == null || ownerId.isEmpty()) {
            return 0;
        }
        int removed = 0;
        Iterator<Map.Entry<ExpressionCacheKey, ExpressionResult>> iterator = this.entries.entrySet().iterator();
        while (iterator.hasNext()) {
            if (iterator.next().getKey().ownerId().equals(ownerId)) {
                iterator.remove();
                removed++;
            }
        }
        return removed;
    }

    public synchronized void clear() {
        this.entries.clear();
    }

    public synchronized int size() {
        return this.entries.size();
    }

    public int capacity() {
        return this.capacity;
    }

    public synchronized long hits() {
        return this.hits;
    }

    public synchronized long misses() {
        return this.misses;
    }

    public synchronized long evictions() {
        return this.evictions;
    }

    public synchronized long puts() {
        return this.puts;
    }

    public synchronized double hitRate() {
        long total = this.hits + this.misses;
        return total == 0 ? 0.0D : (double) this.hits / total;
    }

    public synchronized void resetStats() {
        this.hits = 0;
        this.misses = 0;
        this.evictions = 0;
        this.puts = 0;
    }
}
