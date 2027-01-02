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

import com.genecore.foundation.extension.ContributionRegistry;
import com.genecore.foundation.extension.ExtensionRegistry;

/** Registry of custom effect executors registered by addons through the official API. */
public final class EffectExecutorRegistry {
    private static final Map<String, EffectExecutor> EXECUTORS = new LinkedHashMap<>();
    private static final Set<String> EXTENSION_IDS = new LinkedHashSet<>();
    private static final Map<String, String> CONTRIBUTIONS = new LinkedHashMap<>();
    private static final Map<String, String> OWNERS = new LinkedHashMap<>();
    private static volatile boolean frozen = false;
    private static volatile long version = 1L;

    static {
        ContributionRegistry.registerCleanupHook(EffectExecutorRegistry::removeExtension);
        ContributionRegistry.registerContributionCleanupHook(EffectExecutorRegistry::removeContribution);
        ContributionRegistry.registerChangeListener(EffectExecutorRegistry::bumpVersion);
    }

    private EffectExecutorRegistry() {
    }

    private static synchronized void bumpVersion() {
        version++;
    }

    private static boolean active(String id) {
        String contribution = CONTRIBUTIONS.get(id);
        if (contribution != null && !contribution.isEmpty()) {
            return ContributionRegistry.isActive(contribution);
        }
        String extension = OWNERS.get(id);
        return extension == null || extension.isEmpty() || ExtensionRegistry.isActive(extension);
    }

    public static synchronized void removeExtension(String extensionId) {
        boolean changed = false;
        for (String id : new ArrayList<>(EXTENSION_IDS)) {
            if (extensionId.equals(OWNERS.get(id))) {
                EXECUTORS.remove(id);
                EXTENSION_IDS.remove(id);
                CONTRIBUTIONS.remove(id);
                OWNERS.remove(id);
                changed = true;
            }
        }
        if (changed) {
            version++;
        }
    }

    public static synchronized void removeContribution(String contributionId) {
        boolean changed = false;
        for (String id : new ArrayList<>(EXTENSION_IDS)) {
            if (contributionId.equals(CONTRIBUTIONS.get(id))) {
                EXECUTORS.remove(id);
                EXTENSION_IDS.remove(id);
                CONTRIBUTIONS.remove(id);
                OWNERS.remove(id);
                changed = true;
            }
        }
        if (changed) {
            version++;
        }
    }

    public static synchronized String registerExtension(String ownerNamespace, String executorId,
            EffectExecutor executor) {
        return registerExtension(ownerNamespace, "", "", executorId, executor);
    }

    public static synchronized String registerExtension(String ownerNamespace, String extensionId,
            String contributionId, String executorId, EffectExecutor executor) {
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
        if (extensionId != null && !extensionId.isBlank()) {
            OWNERS.put(id, extensionId);
        }
        if (contributionId != null && !contributionId.isBlank()) {
            CONTRIBUTIONS.put(id, contributionId);
        }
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
        if (executorId == null) {
            return false;
        }
        String normalized = executorId.trim().toLowerCase(Locale.ROOT);
        return EXECUTORS.containsKey(normalized) && active(normalized);
    }

    public static synchronized EffectExecutor get(String executorId) {
        if (executorId == null) {
            return null;
        }
        String normalized = executorId.trim().toLowerCase(Locale.ROOT);
        return active(normalized) ? EXECUTORS.get(normalized) : null;
    }

    public static synchronized Collection<String> ids() {
        ArrayList<String> result = new ArrayList<>();
        for (String id : EXECUTORS.keySet()) {
            if (active(id)) {
                result.add(id);
            }
        }
        return Collections.unmodifiableList(result);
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
        CONTRIBUTIONS.clear();
        OWNERS.clear();
        frozen = false;
        version++;
    }

    static final class Snapshot {
        private final Map<String, EffectExecutor> executors;
        private final Set<String> extensionIds;
        private final Map<String, String> contributions;
        private final Map<String, String> owners;
        private final boolean frozen;
        private final long version;

        private Snapshot(Map<String, EffectExecutor> executors, Set<String> extensionIds,
                Map<String, String> contributions, Map<String, String> owners, boolean frozen, long version) {
            this.executors = new LinkedHashMap<>(executors);
            this.extensionIds = new LinkedHashSet<>(extensionIds);
            this.contributions = new LinkedHashMap<>(contributions);
            this.owners = new LinkedHashMap<>(owners);
            this.frozen = frozen;
            this.version = version;
        }
    }

    static synchronized Snapshot snapshotState() {
        return new Snapshot(EXECUTORS, EXTENSION_IDS, CONTRIBUTIONS, OWNERS, frozen, version);
    }

    static synchronized void restoreState(Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        EXECUTORS.clear();
        EXECUTORS.putAll(snapshot.executors);
        EXTENSION_IDS.clear();
        EXTENSION_IDS.addAll(snapshot.extensionIds);
        CONTRIBUTIONS.clear();
        CONTRIBUTIONS.putAll(snapshot.contributions);
        OWNERS.clear();
        OWNERS.putAll(snapshot.owners);
        frozen = snapshot.frozen;
        version = snapshot.version;
    }
}
