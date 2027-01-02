package com.genecore.foundation.adaptation;

import com.genecore.api.CreatureSpeciesSpec;
import com.genecore.api.ExtensionDescriptor;
import com.genecore.foundation.extension.ContributionRegistry;
import com.genecore.foundation.extension.ExtensionRegistry;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Stage 06 unified species identity registry. Built-in vanilla/native species and addon species
 * share one index: species id -> entity types, parent categories, default genes and attributes.
 * An entity type may be claimed by multiple classifications; resolution is deterministic (priority
 * desc, species id asc) and exposes every classification so runtime identity never conflicts.
 */
public final class CreatureSpeciesRegistry {
    public record Entry(CreatureSpeciesSpec spec, int priority, String ownerModId, String extensionId,
            String contributionId) {
        private boolean active() {
            if (!contributionId.isEmpty()) {
                return ContributionRegistry.isActive(contributionId);
            }
            return extensionId.isEmpty() || ExtensionRegistry.isActive(extensionId);
        }
    }

    private record EntityClaim(String speciesId, int priority, String extensionId) {
    }

    private static final Map<String, Entry> BUILTIN = new LinkedHashMap<>();
    private static final Map<String, List<Entry>> EXTENSION = new LinkedHashMap<>();
    private static final java.util.concurrent.atomic.AtomicLong VERSION =
            new java.util.concurrent.atomic.AtomicLong(1L);
    private static volatile long indexedVersion = -1L;
    private static volatile Map<String, List<EntityClaim>> entityIndex = Map.of();

    static {
        for (CreatureSpeciesSpec spec : BuiltinCreatureAdapters.builtinSpecies()) {
            BUILTIN.put(spec.id(), new Entry(spec, Integer.MIN_VALUE, "genecore", "", ""));
        }
        ContributionRegistry.registerCleanupHook(CreatureSpeciesRegistry::removeExtension);
        ContributionRegistry.registerContributionCleanupHook(CreatureSpeciesRegistry::removeContribution);
        ContributionRegistry.registerChangeListener(CreatureSpeciesRegistry::bumpVersion);
    }

    private CreatureSpeciesRegistry() {
    }

    private static void bumpVersion() {
        VERSION.incrementAndGet();
    }

    private static int priorityOf(Entry entry) {
        if (!entry.contributionId().isEmpty()) {
            ContributionRegistry.Contribution row = ContributionRegistry.get(entry.contributionId());
            if (row != null) {
                return row.priority();
            }
        }
        return entry.priority();
    }

    private static Entry bestExtension(String speciesId) {
        List<Entry> list = EXTENSION.get(speciesId);
        if (list == null) {
            return null;
        }
        Entry best = null;
        for (Entry entry : list) {
            if (!entry.active()) {
                continue;
            }
            if (best == null) {
                best = entry;
                continue;
            }
            int priority = priorityOf(entry);
            int bestPriority = priorityOf(best);
            if (priority > bestPriority || (priority == bestPriority
                    && entry.extensionId().compareTo(best.extensionId()) < 0)) {
                best = entry;
            }
        }
        return best;
    }

    private static Entry effectiveEntry(String speciesId) {
        Entry extension = bestExtension(speciesId);
        if (extension != null) {
            return extension;
        }
        return BUILTIN.get(speciesId);
    }

    public static synchronized boolean registerExtension(ExtensionDescriptor descriptor,
            CreatureSpeciesSpec spec) {
        if (descriptor == null || spec == null) {
            return false;
        }
        if (!ExtensionRegistry.isRegistered(descriptor.extensionId())
                && !ExtensionRegistry.register(descriptor)) {
            return false;
        }
        if (!ExtensionRegistry.isActive(descriptor.extensionId())) {
            return false;
        }
        String cid = ContributionRegistry.register(descriptor, "creature_species",
                "creature_species", spec.id(), descriptor.priority());
        if (cid.isEmpty()) {
            return false;
        }
        List<Entry> list = EXTENSION.computeIfAbsent(spec.id(), ignored -> new ArrayList<>());
        ArrayList<String> stale = new ArrayList<>();
        list.removeIf(existing -> {
            if (existing.extensionId().equals(descriptor.extensionId())) {
                if (!existing.contributionId().isEmpty() && !existing.contributionId().equals(cid)) {
                    stale.add(existing.contributionId());
                }
                return true;
            }
            return false;
        });
        list.add(new Entry(spec, descriptor.priority(), descriptor.ownerModId(), descriptor.extensionId(), cid));
        for (String staleId : stale) {
            ContributionRegistry.uninstallContribution(staleId);
        }
        bumpVersion();
        return true;
    }

    public static synchronized void removeExtension(String extensionId) {
        boolean changed = false;
        for (java.util.Iterator<Map.Entry<String, List<Entry>>> iterator = EXTENSION.entrySet().iterator();
                iterator.hasNext();) {
            Map.Entry<String, List<Entry>> mapEntry = iterator.next();
            if (mapEntry.getValue().removeIf(entry -> extensionId.equals(entry.extensionId()))) {
                changed = true;
            }
            if (mapEntry.getValue().isEmpty()) {
                iterator.remove();
            }
        }
        if (changed) {
            bumpVersion();
        }
    }

    public static synchronized void removeContribution(String contributionId) {
        if (contributionId == null || contributionId.isEmpty()) {
            return;
        }
        boolean changed = false;
        for (java.util.Iterator<Map.Entry<String, List<Entry>>> iterator = EXTENSION.entrySet().iterator();
                iterator.hasNext();) {
            Map.Entry<String, List<Entry>> mapEntry = iterator.next();
            if (mapEntry.getValue().removeIf(entry -> contributionId.equals(entry.contributionId()))) {
                changed = true;
            }
            if (mapEntry.getValue().isEmpty()) {
                iterator.remove();
            }
        }
        if (changed) {
            bumpVersion();
        }
    }

    public static synchronized CreatureSpeciesSpec get(String speciesId) {
        String id = normalizeQuietly(speciesId);
        if (id.isEmpty()) {
            return null;
        }
        Entry entry = effectiveEntry(id);
        return entry == null ? null : entry.spec();
    }

    public static synchronized Optional<CreatureSpeciesSpec> find(String speciesId) {
        return Optional.ofNullable(get(speciesId));
    }

    public static synchronized boolean isRegistered(String speciesId) {
        return get(speciesId) != null;
    }

    public static synchronized List<CreatureSpeciesSpec> all() {
        LinkedHashSet<String> ids = new LinkedHashSet<>(BUILTIN.keySet());
        ids.addAll(EXTENSION.keySet());
        ArrayList<CreatureSpeciesSpec> out = new ArrayList<>();
        for (String id : ids) {
            Entry entry = effectiveEntry(id);
            if (entry != null) {
                out.add(entry.spec());
            }
        }
        return List.copyOf(out);
    }

    private static long indexVersion() {
        return VERSION.get() * 31L + ExtensionRegistry.version();
    }

    private static synchronized void rebuildIndex() {
        long currentVersion = indexVersion();
        if (indexedVersion == currentVersion) {
            return;
        }
        LinkedHashMap<String, List<EntityClaim>> index = new LinkedHashMap<>();
        LinkedHashSet<String> ids = new LinkedHashSet<>(BUILTIN.keySet());
        ids.addAll(EXTENSION.keySet());
        for (String id : ids) {
            Entry entry = effectiveEntry(id);
            if (entry == null) {
                continue;
            }
            int priority = priorityOf(entry);
            for (String entityType : entry.spec().entityTypeIds()) {
                index.computeIfAbsent(entityType, ignored -> new ArrayList<>())
                        .add(new EntityClaim(id, priority, entry.extensionId()));
            }
        }
        for (List<EntityClaim> claims : index.values()) {
            claims.sort((a, b) -> {
                int cmp = Integer.compare(b.priority(), a.priority());
                if (cmp != 0) {
                    return cmp;
                }
                cmp = a.speciesId().compareTo(b.speciesId());
                return cmp != 0 ? cmp : a.extensionId().compareTo(b.extensionId());
            });
        }
        LinkedHashMap<String, List<EntityClaim>> immutable = new LinkedHashMap<>();
        for (Map.Entry<String, List<EntityClaim>> entry : index.entrySet()) {
            immutable.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        entityIndex = Collections.unmodifiableMap(immutable);
        indexedVersion = currentVersion;
    }

    /** All species classifications explicitly mapped to one entity type, deterministic primary first. */
    public static synchronized List<String> classificationsForEntity(String entityTypeId) {
        rebuildIndex();
        String id = normalizeQuietly(entityTypeId);
        List<EntityClaim> claims = entityIndex.get(id);
        if (claims == null || claims.isEmpty()) {
            return List.of();
        }
        ArrayList<String> out = new ArrayList<>(claims.size());
        for (EntityClaim claim : claims) {
            out.add(claim.speciesId());
        }
        return List.copyOf(out);
    }

    /** Primary species id for an entity type, or empty for unknown entities. */
    public static synchronized Optional<String> resolveEntityType(String entityTypeId) {
        List<String> claims = classificationsForEntity(entityTypeId);
        if (!claims.isEmpty()) {
            return Optional.of(claims.get(0));
        }
        String id = normalizeQuietly(entityTypeId);
        return get(id) == null ? Optional.empty() : Optional.of(id);
    }

    public static synchronized boolean hasEntityConflict(String entityTypeId) {
        return classificationsForEntity(entityTypeId).size() > 1;
    }

    /** Parent/ancestor species ids (not including itself), deterministic breadth-first order. */
    public static synchronized Set<String> ancestors(String speciesId) {
        LinkedHashSet<String> result = new LinkedHashSet<>();
        String start = normalizeQuietly(speciesId);
        if (start.isEmpty()) {
            return Set.of();
        }
        ArrayList<String> queue = new ArrayList<>();
        CreatureSpeciesSpec first = get(start);
        if (first != null) {
            queue.addAll(first.parentSpecies());
        }
        for (int i = 0; i < queue.size(); i++) {
            String current = queue.get(i);
            if (current.equals(start) || !result.add(current)) {
                continue;
            }
            CreatureSpeciesSpec spec = get(current);
            if (spec != null) {
                queue.addAll(spec.parentSpecies());
            }
        }
        return Collections.unmodifiableSet(result);
    }

    public static boolean isAssignable(String speciesId, String ancestorSpeciesId) {
        String child = normalizeQuietly(speciesId);
        String parent = normalizeQuietly(ancestorSpeciesId);
        if (child.isEmpty() || parent.isEmpty()) {
            return false;
        }
        return child.equals(parent) || ancestors(child).contains(parent);
    }

    public static synchronized Set<String> identityIds(String speciesId) {
        LinkedHashSet<String> ids = new LinkedHashSet<>();
        String start = normalizeQuietly(speciesId);
        if (start.isEmpty()) {
            return Set.of();
        }
        ids.add(start);
        ids.addAll(ancestors(start));
        CreatureSpeciesSpec spec = get(start);
        if (spec != null) {
            ids.addAll(spec.entityTypeIds());
        }
        return Collections.unmodifiableSet(ids);
    }

    private static String normalizeQuietly(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        try {
            return CreatureSpeciesSpec.normalizeId(raw, "species");
        } catch (IllegalArgumentException ex) {
            return "";
        }
    }

    public static long version() {
        return VERSION.get();
    }

    public static synchronized void resetExtensionsForTesting() {
        EXTENSION.clear();
        bumpVersion();
    }

    public static synchronized Snapshot snapshotState() {
        Map<String, List<Entry>> copy = new LinkedHashMap<>();
        for (Map.Entry<String, List<Entry>> entry : EXTENSION.entrySet()) {
            copy.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        }
        return new Snapshot(copy, VERSION.get());
    }

    public static synchronized void restoreState(Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        EXTENSION.clear();
        for (Map.Entry<String, List<Entry>> entry : snapshot.entries.entrySet()) {
            EXTENSION.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        }
        VERSION.set(snapshot.version);
    }

    public static final class Snapshot {
        private final Map<String, List<Entry>> entries;
        private final long version;

        private Snapshot(Map<String, List<Entry>> entries, long version) {
            this.entries = entries;
            this.version = version;
        }
    }
}
