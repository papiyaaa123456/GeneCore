package com.genecore.foundation.adaptation;

import com.genecore.api.ExtensionDescriptor;
import com.genecore.api.SpeciesAdapterSpec;
import com.genecore.foundation.ability.SpeciesAbilityAdapterSpec;
import com.genecore.foundation.extension.ContributionRegistry;
import com.genecore.foundation.extension.ExtensionRegistry;
import com.genecore.foundation.phenotype.SpeciesAppearanceAdapterSpec;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Stage 03 unified third-party species adaptation registry. Every entry is owned by an
 * {@link ExtensionDescriptor}; multiple addons can contribute to one entity and their capability
 * declarations merge deterministically (priority desc, extensionId asc).
 */
public final class SpeciesAdapterRegistry {
    public record Entry(ExtensionDescriptor descriptor, SpeciesAdapterSpec spec, String contributionId) {
        public Entry(ExtensionDescriptor descriptor, SpeciesAdapterSpec spec) {
            this(descriptor, spec, "");
        }
    }

    private static final Map<String, List<Entry>> ENTRIES = new LinkedHashMap<>();
    private static volatile long version = 1L;

    static {
        ContributionRegistry.registerCleanupHook(SpeciesAdapterRegistry::removeExtension);
        ContributionRegistry.registerContributionCleanupHook(SpeciesAdapterRegistry::removeContribution);
        ContributionRegistry.registerChangeListener(SpeciesAdapterRegistry::bumpVersion);
    }

    private SpeciesAdapterRegistry() {
    }

    private static synchronized void bumpVersion() {
        version++;
    }

    private static boolean entryActive(Entry entry) {
        if (!entry.contributionId().isEmpty()) {
            return ContributionRegistry.isActive(entry.contributionId());
        }
        return ExtensionRegistry.isActive(entry.descriptor().extensionId());
    }

    public static synchronized void removeExtension(String extensionId) {
        boolean changed = false;
        for (java.util.Iterator<Map.Entry<String, List<Entry>>> iterator = ENTRIES.entrySet().iterator();
                iterator.hasNext();) {
            Map.Entry<String, List<Entry>> mapEntry = iterator.next();
            if (mapEntry.getValue().removeIf(entry -> extensionId.equals(entry.descriptor().extensionId()))) {
                changed = true;
            }
            if (mapEntry.getValue().isEmpty()) {
                iterator.remove();
            }
        }
        if (changed) {
            version++;
        }
    }

    /** Physical cleanup when one contribution is uninstalled. */
    public static synchronized void removeContribution(String contributionId) {
        if (contributionId == null || contributionId.isEmpty()) {
            return;
        }
        boolean changed = false;
        for (java.util.Iterator<Map.Entry<String, List<Entry>>> iterator = ENTRIES.entrySet().iterator();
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
            version++;
        }
    }

    private static final Comparator<Entry> ORDER = Comparator
            .comparingInt((Entry e) -> e.descriptor().priority()).reversed()
            .thenComparing(e -> e.descriptor().extensionId());

    public static synchronized long version() {
        return version;
    }

    public static synchronized boolean register(ExtensionDescriptor descriptor, SpeciesAdapterSpec spec) {
        if (descriptor == null || spec == null || spec.entityTypeId().isBlank()) {
            return false;
        }
        if (!ExtensionRegistry.isRegistered(descriptor.extensionId())
                && !ExtensionRegistry.register(descriptor)) {
            return false;
        }
        if (!ExtensionRegistry.isActive(descriptor.extensionId())) {
            return false;
        }
        String contributionId = ContributionRegistry.register(descriptor, "species_adapter",
                "species_adapter", spec.entityTypeId(), descriptor.priority());
        if (contributionId.isEmpty()) {
            return false;
        }
        List<Entry> list = ENTRIES.computeIfAbsent(spec.entityTypeId(), ignored -> new ArrayList<>());
        ArrayList<String> stale = new ArrayList<>();
        list.removeIf(existing -> {
            if (existing.descriptor().extensionId().equals(descriptor.extensionId())) {
                if (!existing.contributionId().isEmpty() && !existing.contributionId().equals(contributionId)) {
                    stale.add(existing.contributionId());
                }
                return true;
            }
            return false;
        });
        list.add(new Entry(descriptor, spec, contributionId));
        list.sort(ORDER);
        for (String staleId : stale) {
            ContributionRegistry.uninstallContribution(staleId);
        }
        version++;
        return true;
    }

    private static List<Entry> activeEntries(String entityTypeId) {
        List<Entry> list = entityTypeId == null ? null : ENTRIES.get(entityTypeId);
        if (list == null || list.isEmpty()) {
            return List.of();
        }
        List<Entry> active = new ArrayList<>();
        for (Entry entry : list) {
            if (entryActive(entry)) {
                active.add(entry);
            }
        }
        return active;
    }

    public static synchronized boolean isSupported(String entityTypeId) {
        return !activeEntries(entityTypeId).isEmpty();
    }

    public static synchronized Set<String> capabilities(String entityTypeId) {
        List<Entry> list = activeEntries(entityTypeId);
        if (list.isEmpty()) {
            return Set.of();
        }
        Set<String> merged = new LinkedHashSet<>();
        for (Entry entry : list) {
            merged.addAll(entry.spec().capabilities());
            if (entry.spec().species() != null) {
                merged.add(SpeciesAdapterSpec.CAP_GROWTH);
                merged.add(SpeciesAdapterSpec.CAP_SAMPLING);
                merged.add(SpeciesAdapterSpec.CAP_BREEDING);
            }
            if (entry.spec().abilityAdapter() != null) {
                merged.add(SpeciesAdapterSpec.CAP_ABILITY);
            }
            if (entry.spec().appearanceAdapter() != null) {
                merged.add(SpeciesAdapterSpec.CAP_APPEARANCE);
            }
        }
        return Collections.unmodifiableSet(merged);
    }

    /** Result of merging all adapters for one entity type. Null sub-specs mean no contributor. */
    public record Resolved(String entityTypeId, Set<String> capabilities, com.genecore.api.SpeciesSpec species,
            SpeciesAbilityAdapterSpec abilityAdapter, SpeciesAppearanceAdapterSpec appearanceAdapter) {
    }

    public static synchronized Resolved resolve(String entityTypeId) {
        List<Entry> list = activeEntries(entityTypeId);
        if (list.isEmpty()) {
            return null;
        }
        com.genecore.api.SpeciesSpec species = null;
        SpeciesAbilityAdapterSpec ability = null;
        SpeciesAppearanceAdapterSpec appearance = null;
        for (Entry entry : list) {
            if (species == null && entry.spec().species() != null) {
                species = entry.spec().species();
            }
            if (ability == null && entry.spec().abilityAdapter() != null) {
                ability = entry.spec().abilityAdapter();
            }
            if (appearance == null && entry.spec().appearanceAdapter() != null) {
                appearance = entry.spec().appearanceAdapter();
            }
        }
        return new Resolved(entityTypeId, capabilities(entityTypeId), species, ability, appearance);
    }

    public static synchronized List<Entry> entries(String entityTypeId) {
        return List.copyOf(activeEntries(entityTypeId));
    }

    public static synchronized List<Entry> all() {
        List<Entry> out = new ArrayList<>();
        for (List<Entry> list : ENTRIES.values()) {
            for (Entry entry : list) {
                if (entryActive(entry)) {
                    out.add(entry);
                }
            }
        }
        return Collections.unmodifiableList(out);
    }

    public static synchronized Set<String> entityTypes() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(ENTRIES.keySet()));
    }

    public static synchronized void reset() {
        ENTRIES.clear();
        version++;
    }

    public static synchronized Snapshot snapshotState() {
        Map<String, List<Entry>> copy = new LinkedHashMap<>();
        for (Map.Entry<String, List<Entry>> entry : ENTRIES.entrySet()) {
            copy.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        }
        return new Snapshot(copy, version);
    }

    public static synchronized void restoreState(Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        ENTRIES.clear();
        for (Map.Entry<String, List<Entry>> entry : snapshot.entries.entrySet()) {
            ENTRIES.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        }
        version = snapshot.version;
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
