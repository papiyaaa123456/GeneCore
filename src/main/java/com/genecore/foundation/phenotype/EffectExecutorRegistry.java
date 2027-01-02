package com.genecore.foundation.phenotype;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Registry of custom effect executors registered by addons through the official API. */
public final class EffectExecutorRegistry {
    private static final Map<String, EffectExecutor> EXECUTORS = new LinkedHashMap<>();
    private static final Set<String> EXTENSION_IDS = new LinkedHashSet<>();
    private static volatile boolean frozen = false;
    private static volatile long version = 1L;

    private EffectExecutorRegistry() {
    }

    public static synchronized String registerExtension(String ownerNamespace, String executorId,
            EffectExecutor executor) {
        if (frozen) {
            throw new IllegalStateException("effect executor registry is frozen");
        }
        if (executor == null) {
            throw new IllegalArgumentException("effect executor must not be null");
        }
        String id = normalizeId(ownerNamespace, executorId);
        if (EXECUTORS.containsKey(id)) {
            throw new IllegalArgumentException("effect executor already registered: " + id);
        }
        EXECUTORS.put(id, executor);
        EXTENSION_IDS.add(id);
        version++;
        return id;
    }

    public static String normalizeId(String ownerNamespace, String executorId) {
        String id = executorId == null ? "" : executorId.trim().toLowerCase(Locale.ROOT);
        if (id.isEmpty()) {
            throw new IllegalArgumentException("effect executor id must not be blank");
        }
        if (id.indexOf(':') < 0) {
            String ns = ownerNamespace == null || ownerNamespace.isBlank()
                    ? "addon" : ownerNamespace.trim().toLowerCase(Locale.ROOT);
            id = ns + ":" + id;
        }
        return id;
    }

    public static synchronized boolean contains(String executorId) {
        return executorId != null && EXECUTORS.containsKey(executorId.trim().toLowerCase(Locale.ROOT));
    }

    public static synchronized EffectExecutor get(String executorId) {
        return executorId == null ? null : EXECUTORS.get(executorId.trim().toLowerCase(Locale.ROOT));
    }

    public static synchronized Collection<String> ids() {
        return Collections.unmodifiableList(new ArrayList<>(EXECUTORS.keySet()));
    }

    /** Executes a resolved custom effect; returns false when no executor is registered. */
    public static boolean execute(String executorId, EffectExecutionContext context, ResolvedEffect effect) {
        EffectExecutor executor = get(executorId);
        if (executor == null) {
            return false;
        }
        executor.execute(context, effect);
        return true;
    }

    public static synchronized long version() {
        return version;
    }

    public static synchronized void freeze() {
        frozen = true;
    }

    public static synchronized void resetExtensions() {
        for (String id : EXTENSION_IDS) {
            EXECUTORS.remove(id);
        }
        EXTENSION_IDS.clear();
        frozen = false;
        version++;
    }

    static final class Snapshot {
        private final Map<String, EffectExecutor> executors;
        private final Set<String> extensionIds;
        private final boolean frozen;
        private final long version;

        private Snapshot(Map<String, EffectExecutor> executors, Set<String> extensionIds, boolean frozen, long version) {
            this.executors = new LinkedHashMap<>(executors);
            this.extensionIds = new LinkedHashSet<>(extensionIds);
            this.frozen = frozen;
            this.version = version;
        }
    }

    static synchronized Snapshot snapshotState() {
        return new Snapshot(EXECUTORS, EXTENSION_IDS, frozen, version);
    }

    static synchronized void restoreState(Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        EXECUTORS.clear();
        EXECUTORS.putAll(snapshot.executors);
        EXTENSION_IDS.clear();
        EXTENSION_IDS.addAll(snapshot.extensionIds);
        frozen = snapshot.frozen;
        version = snapshot.version;
    }
}
