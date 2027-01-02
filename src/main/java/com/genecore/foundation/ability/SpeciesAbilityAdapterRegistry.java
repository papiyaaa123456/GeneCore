package com.genecore.foundation.ability;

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
import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.gene.GeneRegistry;
import com.genecore.foundation.phenotype.AbilityRegistry;
import com.genecore.foundation.phenotype.AbilitySpec;

/**
 * Registry of species ability adapters. Built-ins cover the core and native GeneCore species with
 * the open default (all compatible abilities); addons can register an adapter for a third-party
 * species or override a built-in one through lifecycle-managed contributions, and external
 * integrations can supply immediate adapters.
 */
public final class SpeciesAbilityAdapterRegistry {
    public record SupportResult(boolean supported, String code, String detail) {
        public SupportResult {
            code = code == null ? "" : code;
            detail = detail == null ? "" : detail;
        }
    }

    private record TrackedAdapter(SpeciesAbilityAdapterSpec spec, String extensionId, String contributionId) {
        private boolean active() {
            if (!contributionId.isEmpty()) {
                return ContributionRegistry.isActive(contributionId);
            }
            return extensionId.isEmpty() || ExtensionRegistry.isActive(extensionId);
        }
    }

    private static final Map<String, SpeciesAbilityAdapterSpec> BUILTIN = new LinkedHashMap<>();
    private static final Map<String, List<TrackedAdapter>> EXTENSION = new LinkedHashMap<>();
    private static final Map<String, SpeciesAbilityAdapterSpec> EXTERNAL = new LinkedHashMap<>();
    private static final Map<String, String> EXTERNAL_IDS = new LinkedHashMap<>();
    private static volatile boolean frozen = false;
    private static volatile long version = 1L;

    static {
        for (String species : List.of("minecraft:chicken", "minecraft:cow", "minecraft:sheep",
                "minecraft:pig", "minecraft:rabbit", "minecraft:horse",
                "genecore:luminous_chicken", "genecore:thorn_cow", "genecore:frost_crystal_sheep",
                "genecore:frosthorn_ram", "genecore:emberback_boar", "genecore:crystalback_borer",
                "genecore:lumen_weaver")) {
            BUILTIN.put(species, SpeciesAbilityAdapterSpec.allAbilities(species));
        }
        ContributionRegistry.registerCleanupHook(SpeciesAbilityAdapterRegistry::removeExtension);
        ContributionRegistry.registerChangeListener(SpeciesAbilityAdapterRegistry::bumpVersion);
    }

    private SpeciesAbilityAdapterRegistry() {
    }

    private static synchronized void bumpVersion() {
        version++;
    }

    private static String normalizeSpecies(String speciesId) {
        return speciesId == null ? "" : speciesId.trim().toLowerCase(Locale.ROOT);
    }

    public static synchronized void removeExtension(String extensionId) {
        boolean changed = false;
        for (java.util.Iterator<Map.Entry<String, List<TrackedAdapter>>> iterator = EXTENSION.entrySet().iterator();
                iterator.hasNext();) {
            Map.Entry<String, List<TrackedAdapter>> mapEntry = iterator.next();
            if (mapEntry.getValue().removeIf(entry -> extensionId.equals(entry.extensionId()))) {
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

    public static synchronized SpeciesAbilityAdapterSpec registerExtension(String ownerNamespace,
            SpeciesAbilityAdapterSpec spec) {
        return registerExtension(ownerNamespace, "", "", spec);
    }

    public static synchronized SpeciesAbilityAdapterSpec registerExtension(String ownerNamespace,
            String extensionId, String contributionId, SpeciesAbilityAdapterSpec spec) {
        if (frozen) {
            throw new IllegalStateException("species ability adapter registry is frozen");
        }
        if (spec == null) {
            throw new IllegalArgumentException("species ability adapter must not be null");
        }
        String id = normalizeSpecies(spec.entityTypeId());
        List<TrackedAdapter> list = EXTENSION.computeIfAbsent(id, ignored -> new ArrayList<>());
        if (extensionId != null && !extensionId.isBlank()) {
            list.removeIf(existing -> extensionId.equals(existing.extensionId()));
        } else {
            list.add(new TrackedAdapter(spec, "", ""));
            version++;
            return spec;
        }
        list.add(new TrackedAdapter(spec, extensionId, contributionId == null ? "" : contributionId));
        version++;
        return spec;
    }

    /** External bus adapter, available immediately even after the addon platform froze. */
    public static synchronized SpeciesAbilityAdapterSpec registerExternal(String owner, SpeciesAbilityAdapterSpec spec) {
        if (spec == null) {
            throw new IllegalArgumentException("species ability adapter must not be null");
        }
        String id = normalizeSpecies(spec.entityTypeId());
        EXTERNAL.put(id, spec);
        EXTERNAL_IDS.put(id, owner == null ? "external" : owner);
        version++;
        return spec;
    }

    private static SpeciesAbilityAdapterSpec activeExtension(String id) {
        List<TrackedAdapter> list = EXTENSION.get(id);
        if (list == null) {
            return null;
        }
        for (int i = list.size() - 1; i >= 0; i--) {
            TrackedAdapter entry = list.get(i);
            if (entry.active()) {
                return entry.spec();
            }
        }
        return null;
    }

    public static synchronized SpeciesAbilityAdapterSpec get(String speciesId) {
        String id = normalizeSpecies(speciesId);
        SpeciesAbilityAdapterSpec external = EXTERNAL.get(id);
        if (external != null) {
            return external;
        }
        SpeciesAbilityAdapterSpec extension = activeExtension(id);
        if (extension != null) {
            return extension;
        }
        return BUILTIN.get(id);
    }

    public static synchronized boolean hasRegisteredAdapter(String speciesId) {
        return get(speciesId) != null;
    }

    public static synchronized int adapterCount() {
        int extensionCount = 0;
        for (String id : EXTENSION.keySet()) {
            if (activeExtension(id) != null) {
                extensionCount++;
            }
        }
        return BUILTIN.size() + extensionCount + EXTERNAL.size();
    }

    /**
     * Checks blocked/whitelist rules and the gene-declared species compatibility of every source
     * gene. Empty gene compatible-species sets retain the open "all species" semantics.
     */
    public static SupportResult checkSupport(String speciesId, String abilityId, Collection<String> sourceGenes) {
        String species = normalizeSpecies(speciesId);
        String ability = abilityId == null ? "" : abilityId.trim().toLowerCase(Locale.ROOT);
        SpeciesAbilityAdapterSpec adapter = get(species);
        if (adapter != null) {
            if (adapter.blockedAbilities().contains(ability)) {
                return new SupportResult(false, "SPECIES_ABILITY_BLOCKED",
                        "species adapter blocks ability " + ability + " on " + species);
            }
            if (!adapter.supportedAbilities().isEmpty() && !adapter.supportedAbilities().contains(ability)) {
                return new SupportResult(false, "SPECIES_ABILITY_NOT_SUPPORTED",
                        "species adapter for " + species + " does not support " + ability);
            }
        }
        if (sourceGenes != null) {
            for (String source : sourceGenes) {
                GeneDefinition definition = GeneRegistry.get(source);
                if (definition == null) {
                    continue;
                }
                Set<String> compatible = definition.compatibleSpecies();
                if (!compatible.isEmpty() && !compatible.contains(species)) {
                    return new SupportResult(false, "GENE_SPECIES_INCOMPATIBLE",
                            "gene " + definition.id() + " is not compatible with " + species);
                }
            }
        }
        return new SupportResult(true, "", "");
    }

    /** Merges ability spec parameters with species adapter overrides. */
    public static Map<String, String> mergedParameters(String speciesId, String abilityId, AbilitySpec spec) {
        Map<String, String> merged = new LinkedHashMap<>();
        if (spec != null) {
            merged.putAll(spec.parameters());
        }
        SpeciesAbilityAdapterSpec adapter = get(speciesId);
        if (adapter != null && !adapter.parameters().isEmpty()) {
            for (String key : new ArrayList<>(merged.keySet())) {
                String override = adapter.overrideFor(abilityId, key);
                if (override != null) {
                    merged.put(key, override);
                }
            }
        }
        return Collections.unmodifiableMap(merged);
    }

    public static synchronized List<SpeciesAbilityAdapterSpec> all() {
        Map<String, SpeciesAbilityAdapterSpec> combined = new LinkedHashMap<>(BUILTIN);
        for (String id : EXTENSION.keySet()) {
            SpeciesAbilityAdapterSpec active = activeExtension(id);
            if (active != null) {
                combined.put(id, active);
            }
        }
        combined.putAll(EXTERNAL);
        return List.copyOf(combined.values());
    }

    public static synchronized long version() {
        return version;
    }

    public static synchronized void freeze() {
        frozen = true;
    }

    public static synchronized void resetExtensionsForTesting() {
        EXTENSION.clear();
        EXTERNAL.clear();
        EXTERNAL_IDS.clear();
        frozen = false;
        version++;
    }

    public static final class Snapshot {
        private final Map<String, List<TrackedAdapter>> extension;
        private final Map<String, SpeciesAbilityAdapterSpec> external;
        private final boolean frozen;
        private final long version;

        private Snapshot(Map<String, List<TrackedAdapter>> extension,
                Map<String, SpeciesAbilityAdapterSpec> external, boolean frozen, long version) {
            this.extension = new LinkedHashMap<>();
            for (Map.Entry<String, List<TrackedAdapter>> entry : extension.entrySet()) {
                this.extension.put(entry.getKey(), new ArrayList<>(entry.getValue()));
            }
            this.external = new LinkedHashMap<>(external);
            this.frozen = frozen;
            this.version = version;
        }
    }

    public static synchronized Snapshot snapshotState() {
        return new Snapshot(EXTENSION, EXTERNAL, frozen, version);
    }

    public static synchronized void restoreState(Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        EXTENSION.clear();
        for (Map.Entry<String, List<TrackedAdapter>> entry : snapshot.extension.entrySet()) {
            EXTENSION.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        }
        EXTERNAL.clear();
        EXTERNAL.putAll(snapshot.external);
        EXTERNAL_IDS.clear();
        for (String id : EXTERNAL.keySet()) {
            EXTERNAL_IDS.put(id, "external");
        }
        frozen = snapshot.frozen;
        version = snapshot.version;
    }
}
