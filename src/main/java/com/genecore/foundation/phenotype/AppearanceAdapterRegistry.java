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

/**
 * Registry of species appearance adapters. Core species and native GeneCore species support the
 * full built-in capability set. Third-party species without an adapter use a conservative fallback
 * (scale, tint, generic accessories) with diagnostics; addons register a full adapter through the
 * official API without Gene Core depending on the optional mod.
 */
public final class AppearanceAdapterRegistry {
    private static final Map<String, SpeciesAppearanceAdapterSpec> ADAPTERS = new LinkedHashMap<>();
    private static final Map<String, SpeciesAppearanceAdapterSpec> BUILTINS = new LinkedHashMap<>();
    private static final Set<String> EXTENSION_IDS = new LinkedHashSet<>();
    private static volatile boolean frozen = false;
    private static volatile long version = 1;

    private AppearanceAdapterRegistry() {
    }

    private static String tex(String name) {
        return "genecore:textures/entity/" + name;
    }

    private static void registerBuiltin(SpeciesAppearanceAdapterSpec spec) {
        BUILTINS.put(spec.entityTypeId(), spec);
        ADAPTERS.put(spec.entityTypeId(), spec);
    }

    static {
        Set<String> full = AppearanceLayerSpec.BUILTIN_CAPABILITIES;
        registerBuiltin(new SpeciesAppearanceAdapterSpec("minecraft:cow", 2, full,
                0xFF22D3EE, 0xFFA5F3FC, 0xFFB8F5FF,
                List.of(SpeciesAppearanceAdapterSpec.deriveFlag("armor", "horn"),
                        SpeciesAppearanceAdapterSpec.deriveLayer("chicken_feather",
                                AppearanceLayerSpec.skin("skin.plumed_cow", tex("plumed_cow.png"), 70)))));
        registerBuiltin(new SpeciesAppearanceAdapterSpec("minecraft:sheep", 2, full,
                0xFFC084FC, 0xFF67E8F9, 0xFFE9D5FF,
                List.of(SpeciesAppearanceAdapterSpec.deriveLayer("chicken_feather",
                                AppearanceLayerSpec.skin("skin.feathered_sheep", tex("feathered_sheep.png"), 80)),
                        SpeciesAppearanceAdapterSpec.deriveLayer("bioluminescence",
                                AppearanceLayerSpec.skin("skin.mutant_sheep", tex("mutant_sheep.png"), 70)))));
        registerBuiltin(new SpeciesAppearanceAdapterSpec("minecraft:chicken", 2, full,
                0xFF7DE3FF, 0xFF38BDF8, 0xFFB8F5FF,
                List.of(SpeciesAppearanceAdapterSpec.deriveLayer("bioluminescence",
                        AppearanceLayerSpec.skin("skin.prism_chicken", tex("prism_chicken.png"), 70)))));
        for (String species : List.of("minecraft:horse", "minecraft:villager",
                "genecore:luminous_chicken", "genecore:thorn_cow", "genecore:frost_crystal_sheep",
                "genecore:frosthorn_ram", "genecore:emberback_boar", "genecore:crystalback_borer",
                "genecore:lumen_weaver")) {
            registerBuiltin(new SpeciesAppearanceAdapterSpec(species, 1, full,
                    0xFF7DE3FF, 0xFF38BDF8, 0xFFB8F5FF, List.of()));
        }
    }

    public static synchronized SpeciesAppearanceAdapterSpec registerExtension(String ownerNamespace,
            SpeciesAppearanceAdapterSpec spec) {
        if (frozen) {
            throw new IllegalStateException("appearance adapter registry is frozen");
        }
        if (spec == null) {
            throw new IllegalArgumentException("species appearance adapter must not be null");
        }
        String id = spec.entityTypeId();
        if (id.indexOf(':') < 0) {
            String ns = ownerNamespace == null || ownerNamespace.isBlank() ? "addon" : ownerNamespace.trim().toLowerCase(Locale.ROOT);
            id = ns + ":" + id;
            spec = new SpeciesAppearanceAdapterSpec(id, spec.version(), spec.capabilities(),
                    spec.palettePrimary(), spec.paletteAccent(), spec.paletteGlow(), spec.derivedRules());
        }
        if (SpeciesAppearanceAdapterSpec.FALLBACK_ID.equals(id)) {
            throw new IllegalArgumentException("cannot replace the fallback adapter");
        }
        ADAPTERS.put(id, spec);
        EXTENSION_IDS.add(id);
        version++;
        return spec;
    }

    /** Registers a capability addition for an existing entity type (extension-safe merge). */
    public static synchronized SpeciesAppearanceAdapterSpec extendCapabilities(String ownerNamespace,
            String entityTypeId, Set<String> extraCapabilities) {
        if (frozen) {
            throw new IllegalStateException("appearance adapter registry is frozen");
        }
        String id = normalizeEntity(entityTypeId, ownerNamespace);
        SpeciesAppearanceAdapterSpec base = ADAPTERS.getOrDefault(id, SpeciesAppearanceAdapterSpec.fallback());
        Set<String> merged = new LinkedHashSet<>(base.capabilities());
        if (extraCapabilities != null) {
            for (String capability : extraCapabilities) {
                if (capability != null && !capability.isBlank()) {
                    merged.add(capability.trim().toLowerCase(Locale.ROOT));
                }
            }
        }
        SpeciesAppearanceAdapterSpec spec = new SpeciesAppearanceAdapterSpec(id, base.version() + 1, merged,
                base.palettePrimary(), base.paletteAccent(), base.paletteGlow(), base.derivedRules());
        ADAPTERS.put(id, spec);
        EXTENSION_IDS.add(id);
        version++;
        return spec;
    }

    private static String normalizeEntity(String entityTypeId, String ownerNamespace) {
        String id = entityTypeId == null ? "" : entityTypeId.trim();
        if (id.isEmpty()) {
            throw new IllegalArgumentException("entity type id must not be blank");
        }
        if (id.indexOf(':') < 0 && !"fallback".equals(id)) {
            String ns = ownerNamespace == null || ownerNamespace.isBlank() ? "addon" : ownerNamespace.trim().toLowerCase(Locale.ROOT);
            id = ns + ":" + id;
        }
        return id;
    }

    public static synchronized boolean isRegistered(String entityTypeId) {
        return entityTypeId != null && ADAPTERS.containsKey(entityTypeId);
    }

    public static synchronized SpeciesAppearanceAdapterSpec get(String entityTypeId) {
        return entityTypeId == null ? null : ADAPTERS.get(entityTypeId);
    }

    public static synchronized SpeciesAppearanceAdapterSpec resolveSpec(String entityTypeId) {
        SpeciesAppearanceAdapterSpec spec = entityTypeId == null ? null : ADAPTERS.get(entityTypeId);
        return spec != null ? spec : SpeciesAppearanceAdapterSpec.fallback();
    }

    public static synchronized Collection<SpeciesAppearanceAdapterSpec> all() {
        return Collections.unmodifiableList(new ArrayList<>(ADAPTERS.values()));
    }

    public static synchronized List<String> registeredSpecies() {
        return List.copyOf(ADAPTERS.keySet());
    }

    public static synchronized long version() {
        return version;
    }

    public static synchronized void freeze() {
        frozen = true;
    }

    public static synchronized void resetExtensions() {
        for (String id : EXTENSION_IDS) {
            ADAPTERS.remove(id);
        }
        EXTENSION_IDS.clear();
        for (Map.Entry<String, SpeciesAppearanceAdapterSpec> entry : BUILTINS.entrySet()) {
            ADAPTERS.put(entry.getKey(), entry.getValue());
        }
        frozen = false;
        version++;
    }

    static final class Snapshot {
        private final Map<String, SpeciesAppearanceAdapterSpec> adapters;
        private final Set<String> extensionIds;
        private final boolean frozen;
        private final long version;

        private Snapshot(Map<String, SpeciesAppearanceAdapterSpec> adapters, Set<String> extensionIds,
                boolean frozen, long version) {
            this.adapters = new LinkedHashMap<>(adapters);
            this.extensionIds = new LinkedHashSet<>(extensionIds);
            this.frozen = frozen;
            this.version = version;
        }
    }

    static synchronized Snapshot snapshotState() {
        return new Snapshot(ADAPTERS, EXTENSION_IDS, frozen, version);
    }

    static synchronized void restoreState(Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        ADAPTERS.clear();
        ADAPTERS.putAll(snapshot.adapters);
        EXTENSION_IDS.clear();
        EXTENSION_IDS.addAll(snapshot.extensionIds);
        frozen = snapshot.frozen;
        version = snapshot.version;
    }
}
