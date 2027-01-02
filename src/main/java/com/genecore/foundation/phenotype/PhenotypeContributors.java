package com.genecore.foundation.phenotype;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Ordered registry of synthetic phenotype contributors. Built-ins (curated gene combinations) are
 * always present; extensions are cleared on reset.
 */
public final class PhenotypeContributors {
    private record Entry(String id, int priority, int sequence, PhenotypeContributor contributor) {
    }

    private static final Map<String, Entry> ENTRIES = new LinkedHashMap<>();
    private static final List<String> BUILTIN_IDS = new ArrayList<>();
    private static final List<String> EXTENSION_IDS = new ArrayList<>();
    private static volatile int sequence = 0;
    private static volatile long version = 1;
    private static volatile boolean frozen = false;

    private PhenotypeContributors() {
    }

    public static synchronized void registerBuiltin(String id, int priority, PhenotypeContributor contributor) {
        Entry entry = new Entry(id, priority, ++sequence, contributor);
        ENTRIES.put(id, entry);
        BUILTIN_IDS.add(id);
        version++;
    }

    public static synchronized void registerExtension(String id, int priority, PhenotypeContributor contributor) {
        if (frozen) {
            throw new IllegalStateException("phenotype contributor registry is frozen");
        }
        if (id == null || id.isBlank() || contributor == null) {
            throw new IllegalArgumentException("contributor requires id and implementation");
        }
        if (ENTRIES.containsKey(id)) {
            throw new IllegalArgumentException("phenotype contributor already registered: " + id);
        }
        ENTRIES.put(id, new Entry(id, priority, ++sequence, contributor));
        EXTENSION_IDS.add(id);
        version++;
    }

    public static synchronized List<EffectContribution> collect(PhenotypeContext context) {
        List<Entry> ordered = new ArrayList<>(ENTRIES.values());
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
        return id != null && ENTRIES.containsKey(id);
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
