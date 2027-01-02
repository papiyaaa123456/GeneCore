package com.genecore.foundation.adaptation;

import com.genecore.api.CreatureCapabilities;
import com.genecore.api.CreatureCapability;
import com.genecore.api.CreatureCapabilitySpec;
import com.genecore.api.ExtensionDescriptor;
import com.genecore.foundation.extension.ContributionRegistry;
import com.genecore.foundation.extension.ExtensionRegistry;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Stage 06 open capability registry. Built-in capabilities are immutable open data records; addons
 * can register/replace custom capabilities with parent-inheritance and conflict metadata through the
 * Stage 04 contribution lifecycle. Disabling/uninstalling a contribution falls back to the next
 * active layer or the built-in definition.
 */
public final class CreatureCapabilityRegistry {
    public record Source(String id, CreatureCapabilitySpec spec, String ownerModId, String extensionId,
            String contributionId, boolean builtin) {
    }

    private record Entry(CreatureCapabilitySpec spec, int priority, String ownerModId, String extensionId,
            String contributionId) {
        private boolean active() {
            if (!contributionId.isEmpty()) {
                return ContributionRegistry.isActive(contributionId);
            }
            return extensionId.isEmpty() || ExtensionRegistry.isActive(extensionId);
        }
    }

    private static final Map<String, CreatureCapabilitySpec> BUILTIN = new LinkedHashMap<>();
    private static final Map<String, List<Entry>> EXTENSION = new LinkedHashMap<>();
    private static final java.util.concurrent.atomic.AtomicLong VERSION =
            new java.util.concurrent.atomic.AtomicLong(1L);

    static {
        for (CreatureCapability capability : CreatureCapabilities.builtin()) {
            BUILTIN.put(capability.id(), CreatureCapabilitySpec.of(capability.id()));
        }
        ContributionRegistry.registerCleanupHook(CreatureCapabilityRegistry::removeExtension);
        ContributionRegistry.registerContributionCleanupHook(CreatureCapabilityRegistry::removeContribution);
        ContributionRegistry.registerChangeListener(CreatureCapabilityRegistry::bumpVersion);
    }

    private CreatureCapabilityRegistry() {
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

    private static Comparator<Entry> order() {
        return Comparator.comparingInt(CreatureCapabilityRegistry::priorityOf).reversed()
                .thenComparing(Entry::extensionId)
                .thenComparing(Entry::contributionId);
    }

    private static CreatureCapabilitySpec effective(String id) {
        List<Entry> list = EXTENSION.get(id);
        if (list != null) {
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
                if (priority > bestPriority
                        || (priority == bestPriority && entry.extensionId().compareTo(best.extensionId()) < 0)) {
                    best = entry;
                }
            }
            if (best != null) {
                return best.spec();
            }
        }
        return BUILTIN.get(id);
    }

    public static synchronized boolean registerExtension(ExtensionDescriptor descriptor,
            CreatureCapabilitySpec spec) {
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
        String cid = ContributionRegistry.register(descriptor, "creature_capability",
                "creature_capability", spec.id(), descriptor.priority());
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
        list.sort(order());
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

    public static synchronized CreatureCapabilitySpec get(String id) {
        String normalized = "";
        try {
            normalized = CreatureCapability.normalize(id);
        } catch (IllegalArgumentException ex) {
            return null;
        }
        return effective(normalized);
    }

    public static synchronized boolean isRegistered(String id) {
        return get(id) != null;
    }

    public static synchronized Source sourceOf(String id) {
        String normalized;
        try {
            normalized = CreatureCapability.normalize(id);
        } catch (IllegalArgumentException ex) {
            return null;
        }
        List<Entry> list = EXTENSION.get(normalized);
        if (list != null) {
            Entry best = null;
            for (Entry entry : list) {
                if (!entry.active()) {
                    continue;
                }
                if (best == null || priorityOf(entry) > priorityOf(best)
                        || (priorityOf(entry) == priorityOf(best)
                                && entry.extensionId().compareTo(best.extensionId()) < 0)) {
                    best = entry;
                }
            }
            if (best != null) {
                return new Source(normalized, best.spec(), best.ownerModId(), best.extensionId(),
                        best.contributionId(), false);
            }
        }
        CreatureCapabilitySpec builtin = BUILTIN.get(normalized);
        return builtin == null ? null : new Source(normalized, builtin, "genecore", "", "", true);
    }

    public static synchronized List<CreatureCapabilitySpec> all() {
        LinkedHashSet<String> ids = new LinkedHashSet<>(BUILTIN.keySet());
        ids.addAll(EXTENSION.keySet());
        ArrayList<CreatureCapabilitySpec> out = new ArrayList<>();
        for (String id : ids) {
            CreatureCapabilitySpec spec = effective(id);
            if (spec != null) {
                out.add(spec);
            }
        }
        return List.copyOf(out);
    }

    /** Transitive parent closure including the capability itself; safe for missing/cyclic parents. */
    public static synchronized Set<String> closure(String capabilityId) {
        LinkedHashSet<String> result = new LinkedHashSet<>();
        String start = capabilityId == null ? "" : capabilityId.trim().toLowerCase(java.util.Locale.ROOT);
        if (start.isEmpty()) {
            return Set.of();
        }
        ArrayList<String> queue = new ArrayList<>();
        queue.add(start);
        for (int i = 0; i < queue.size(); i++) {
            String current = queue.get(i);
            if (!result.add(current)) {
                continue;
            }
            CreatureCapabilitySpec spec = effective(current);
            if (spec != null) {
                queue.addAll(spec.parents());
            }
        }
        return Collections.unmodifiableSet(result);
    }

    public static boolean isAssignable(String capabilityId, String requiredCapabilityId) {
        String child = capabilityId == null ? "" : capabilityId.trim().toLowerCase(java.util.Locale.ROOT);
        String parent = requiredCapabilityId == null ? "" : requiredCapabilityId.trim().toLowerCase(java.util.Locale.ROOT);
        if (child.isEmpty() || parent.isEmpty()) {
            return false;
        }
        return closure(child).contains(parent);
    }

    public static synchronized Set<String> expand(Set<String> declaredCapabilities) {
        LinkedHashSet<String> expanded = new LinkedHashSet<>();
        if (declaredCapabilities != null) {
            for (String raw : declaredCapabilities) {
                if (raw == null || raw.isBlank()) {
                    continue;
                }
                String normalized = CreatureCapabilities.normalizeId(raw);
                expanded.addAll(closure(normalized));
            }
        }
        return Collections.unmodifiableSet(expanded);
    }

    public static boolean conflicts(String firstCapabilityId, String secondCapabilityId) {
        String a = firstCapabilityId == null ? "" : firstCapabilityId.trim().toLowerCase(java.util.Locale.ROOT);
        String b = secondCapabilityId == null ? "" : secondCapabilityId.trim().toLowerCase(java.util.Locale.ROOT);
        if (a.isEmpty() || b.isEmpty() || a.equals(b)) {
            return false;
        }
        CreatureCapabilitySpec specA = get(a);
        CreatureCapabilitySpec specB = get(b);
        return (specA != null && specA.conflictsWith().contains(b))
                || (specB != null && specB.conflictsWith().contains(a));
    }

    public static synchronized List<String> conflictPairs(Set<String> capabilities) {
        if (capabilities == null || capabilities.size() < 2) {
            return List.of();
        }
        List<String> sorted = new ArrayList<>();
        for (String raw : capabilities) {
            if (raw != null && !raw.isBlank()) {
                sorted.add(CreatureCapabilities.normalizeId(raw));
            }
        }
        Collections.sort(sorted);
        ArrayList<String> pairs = new ArrayList<>();
        for (int i = 0; i < sorted.size(); i++) {
            for (int j = i + 1; j < sorted.size(); j++) {
                if (conflicts(sorted.get(i), sorted.get(j))) {
                    pairs.add(sorted.get(i) + "|" + sorted.get(j));
                }
            }
        }
        return List.copyOf(pairs);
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
