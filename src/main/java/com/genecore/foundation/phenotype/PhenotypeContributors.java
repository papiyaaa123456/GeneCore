package com.genecore.foundation.phenotype;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.genecore.foundation.extension.ContributionRegistry;
import com.genecore.foundation.extension.ExtensionRegistry;

/**
 * Ordered registry of synthetic phenotype contributors. Built-ins (curated gene combinations) are
 * always present; extensions are lifecycle-managed by contribution id and cleared on reset.
 */
public final class PhenotypeContributors {
    private record Entry(String id, int priority, int sequence, PhenotypeContributor contributor,
            String extensionId, String contributionId) {
        private boolean active() {
            if (!contributionId.isEmpty()) {
                return ContributionRegistry.isActive(contributionId);
            }
            return extensionId.isEmpty() || ExtensionRegistry.isActive(extensionId);
        }
    }

    private static final Map<String, Entry> ENTRIES = new LinkedHashMap<>();
    private static final List<String> BUILTIN_IDS = new ArrayList<>();
    private static final List<String> EXTENSION_IDS = new ArrayList<>();
    private static volatile int sequence = 0;
    private static volatile long version = 1;
    private static volatile boolean frozen = false;

    static {
        ContributionRegistry.registerCleanupHook(PhenotypeContributors::removeExtension);
        ContributionRegistry.registerContributionCleanupHook(PhenotypeContributors::removeContribution);
        ContributionRegistry.registerChangeListener(PhenotypeContributors::bumpVersion);
    }

    private PhenotypeContributors() {
    }

    private static synchronized void bumpVersion() {
        version++;
    }

    public static synchronized void removeExtension(String extensionId) {
        boolean changed = false;
        Iterator<Map.Entry<String, Entry>> iterator = ENTRIES.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, Entry> mapEntry = iterator.next();
            if (extensionId.equals(mapEntry.getValue().extensionId())) {
                iterator.remove();
                EXTENSION_IDS.remove(mapEntry.getKey());
                changed = true;
            }
        }
        if (changed) {
            version++;
        }
    }

    public static synchronized void removeContribution(String contributionId) {
        boolean changed = false;
        Iterator<Map.Entry<String, Entry>> iterator = ENTRIES.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, Entry> mapEntry = iterator.next();
            if (contributionId.equals(mapEntry.getValue().contributionId())) {
                iterator.remove();
                EXTENSION_IDS.remove(mapEntry.getKey());
                changed = true;
            }
        }
        if (changed) {
            version++;
        }
    }

    public static synchronized void registerBuiltin(String id, int priority, PhenotypeContributor contributor) {
        Entry entry = new Entry(id, priority, ++sequence, contributor, "", "");
        ENTRIES.put(id, entry);
        BUILTIN_IDS.add(id);
        version++;
    }

    public static synchronized void registerExtension(String id, int priority, PhenotypeContributor contributor) {
        registerExtension(id, priority, contributor, "", "");
    }

    public static synchronized void registerExtension(String id, int priority, PhenotypeContributor contributor,
            String extensionId, String contributionId) {
        if (frozen) {
            throw new IllegalStateException("phenotype contributor registry is frozen");
        }
        if (id == null || id.isBlank() || contributor == null) {
            throw new IllegalArgumentException("contributor requires id and implementation");
        }
        if (ENTRIES.containsKey(id)) {
            throw new IllegalArgumentException("phenotype contributor already registered: " + id);
        }
        ENTRIES.put(id, new Entry(id, priority, ++sequence, contributor,
                extensionId == null ? "" : extensionId,
                contributionId == null ? "" : contributionId));
        EXTENSION_IDS.add(id);
        version++;
    }

    public static synchronized List<EffectContribution> collect(PhenotypeContext context) {
        List<Entry> ordered = new ArrayList<>();
        for (Entry entry : ENTRIES.values()) {
            if (entry.active()) {
                ordered.add(entry);
            }
        }
        ordered.sort((a, b) -> {
            int cmp = Integer.compare(b.priority(), a.priority());
            return cmp != 0 ? cmp : Integer.compare(b.sequence(), a.sequence());
        });
        List<EffectContribution> out = new ArrayList<>();
        for (Entry entry : ordered) {
            List<EffectContribution> contributed = entry.contributor().contribute(context);
            if (contributed == null) {
                continue;
            }
            for (EffectContribution c : contributed) {
                if (c != null) {
                    out.add(c.withSequence(++sequence));
                }
            }
        }
        return Collections.unmodifiableList(out);
    }

    public static synchronized boolean contains(String id) {
        if (id == null) {
            return false;
        }
        Entry entry = ENTRIES.get(id);
        return entry != null && entry.active();
    }

    public static synchronized long version() {
        return version;
    }

    public static synchronized void freeze() {
        frozen = true;
    }

    public static synchronized void resetExtensions() {
        for (String id : EXTENSION_IDS) {
            ENTRIES.remove(id);
        }
        EXTENSION_IDS.clear();
        frozen = false;
        version++;
    }

    static final class Snapshot {
        private final Map<String, Entry> entries;
        private final List<String> extensionIds;
        private final int sequence;
        private final long version;
        private final boolean frozen;

        private Snapshot(Map<String, Entry> entries, List<String> extensionIds, int sequence, long version, boolean frozen) {
            this.entries = new LinkedHashMap<>(entries);
            this.extensionIds = new ArrayList<>(extensionIds);
            this.sequence = sequence;
            this.version = version;
            this.frozen = frozen;
        }
    }

    static synchronized Snapshot snapshotState() {
        return new Snapshot(ENTRIES, EXTENSION_IDS, sequence, version, frozen);
    }

    static synchronized void restoreState(Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        ENTRIES.clear();
        ENTRIES.putAll(snapshot.entries);
        EXTENSION_IDS.clear();
        EXTENSION_IDS.addAll(snapshot.extensionIds);
        sequence = snapshot.sequence;
        version = snapshot.version;
        frozen = snapshot.frozen;
    }
}
