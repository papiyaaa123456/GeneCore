package com.genecore.foundation.ability;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Bounded diagnostic buffer and log throttle for ability execution. The same failure key is only
 * logged once per throttle interval so a broken executor cannot flood the log every tick.
 */
public final class AbilityDiagnosticLog {
    public static final int MAX_ENTRIES = 256;
    private static final Deque<AbilityDiagnosticEntry> ENTRIES = new ArrayDeque<>();
    private static final Map<String, Long> LAST_LOG = new HashMap<>();

    private AbilityDiagnosticLog() {
    }

    public static synchronized boolean shouldLog(String key, long gameTime, long intervalTicks) {
        String safeKey = key == null ? "" : key;
        long safeInterval = Math.max(1L, intervalTicks);
        Long last = LAST_LOG.get(safeKey);
        if (last != null && gameTime >= last && gameTime - last < safeInterval) {
            return false;
        }
        LAST_LOG.put(safeKey, gameTime);
        if (LAST_LOG.size() > 1024) {
            LAST_LOG.clear();
            LAST_LOG.put(safeKey, gameTime);
        }
        return true;
    }

    public static synchronized void record(AbilityDiagnosticEntry entry) {
        if (entry == null) {
            return;
        }
        if (ENTRIES.size() >= MAX_ENTRIES) {
            ENTRIES.removeFirst();
        }
        ENTRIES.addLast(entry);
    }

    public static synchronized void recordThrottled(String code, String abilityId, String entityRef,
            String message, long gameTime, long intervalTicks) {
        if (!shouldLog(code + "|" + abilityId + "|" + entityRef, gameTime, intervalTicks)) {
            return;
        }
        record(new AbilityDiagnosticEntry(code, abilityId, entityRef, message, gameTime));
    }

    public static synchronized List<AbilityDiagnosticEntry> entries() {
        return List.copyOf(new ArrayList<>(ENTRIES));
    }

    public static synchronized void clear() {
        ENTRIES.clear();
        LAST_LOG.clear();
    }
}
