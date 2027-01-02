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

import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.gene.GeneRegistry;
import com.genecore.foundation.phenotype.AbilityRegistry;
import com.genecore.foundation.phenotype.AbilitySpec;

/**
 * Registry of species ability adapters. Built-ins cover the core and native GeneCore species with
 * the open default (all compatible abilities); addons can register an adapter for a third-party
 * species or override a built-in one, and external integrations can supply immediate adapters.
 */
public final class SpeciesAbilityAdapterRegistry {
    public record SupportResult(boolean supported, String code, String detail) {
        public SupportResult {
            code = code == null ? "" : code;
            detail = detail == null ? "" : detail;
        }
    }

    private static final Map<String, SpeciesAbilityAdapterSpec> BUILTIN = new LinkedHashMap<>();
    private static final Map<String, SpeciesAbilityAdapterSpec> EXTENSION = new LinkedHashMap<>();
    private static final Map<String, SpeciesAbilityAdapterSpec> EXTERNAL = new LinkedHashMap<>();
    private static final Set<String> EXTENSION_IDS = new LinkedHashSet<>();
    private static final Set<String> EXTERNAL_IDS = new LinkedHashSet<>();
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
    }

    private SpeciesAbilityAdapterRegistry() {
    }

    private static String normalizeSpecies(String speciesId) {
        return speciesId == null ? "" : speciesId.trim().toLowerCase(Locale.ROOT);
    }

    public static synchronized SpeciesAbilityAdapterSpec registerExtension(String ownerNamespace,
            SpeciesAbilityAdapterSpec spec) {
        if (frozen) {
            throw new IllegalStateException("species ability adapter registry is frozen");
        }
        if (spec == null) {
            throw new IllegalArgumentException("species ability adapter must not be null");
        }
        String id = normalizeSpecies(spec.entityTypeId());
        EXTENSION.put(id, spec);
        EXTENSION_IDS.add(id);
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
        EXTERNAL_IDS.add(id);
        version++;
        return spec;
    }

    public static synchronized SpeciesAbilityAdapterSpec get(String speciesId) {
        String id = normalizeSpecies(speciesId);
        SpeciesAbilityAdapterSpec external = EXTERNAL.get(id);
        if (external != null) {
            return external;
        }
        SpeciesAbilityAdapterSpec extension = EXTENSION.get(id);
        if (extension != null) {
            return extension;
        }
        return BUILTIN.get(id);
    }

    public static synchronized boolean hasRegisteredAdapter(String speciesId) {
        return get(speciesId) != null;
    }

    public static synchronized int adapterCount() {
        return BUILTIN.size() + EXTENSION.size() + EXTERNAL.size();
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
        combined.putAll(EXTENSION);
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
        EXTENSION_IDS.clear();
        EXTERNAL_IDS.clear();
        frozen = false;
        version++;
    }

    public static final class Snapshot {
        private final Map<String, SpeciesAbilityAdapterSpec> extension;
        private final Map<String, SpeciesAbilityAdapterSpec> external;
        private final boolean frozen;
        private final long version;

        private Snapshot(Map<String, SpeciesAbilityAdapterSpec> extension,
                Map<String, SpeciesAbilityAdapterSpec> external, boolean frozen, long version) {
            this.extension = new LinkedHashMap<>(extension);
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
        EXTENSION.putAll(snapshot.extension);
        EXTERNAL.clear();
        EXTERNAL.putAll(snapshot.external);
        EXTENSION_IDS.clear();
        EXTENSION_IDS.addAll(EXTENSION.keySet());
        EXTERNAL_IDS.clear();
        EXTERNAL_IDS.addAll(EXTERNAL.keySet());
        frozen = snapshot.frozen;
        version = snapshot.version;
    }
}
