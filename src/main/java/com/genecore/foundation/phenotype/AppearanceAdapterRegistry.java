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

/**
 * Registry of species appearance adapters. Core species and native GeneCore species support the
 * full built-in capability set. Third-party species without an adapter use a conservative fallback
 * (scale, tint, generic accessories) with diagnostics; addons register a full adapter through the
 * official API without Gene Core depending on the optional mod. Stage 04 tracks every addon
 * adapter/extend contribution so disabling or uninstalling restores the previous valid adapter.
 */
public final class AppearanceAdapterRegistry {
    private record TrackedAdapter(SpeciesAppearanceAdapterSpec spec, String extensionId, String contributionId) {
        private boolean active() {
            if (!contributionId.isEmpty()) {
                return ContributionRegistry.isActive(contributionId);
            }
            return extensionId.isEmpty() || ExtensionRegistry.isActive(extensionId);
        }
    }

    private static final Map<String, SpeciesAppearanceAdapterSpec> BUILTINS = new LinkedHashMap<>();
    private static final Map<String, List<TrackedAdapter>> EXTENSIONS = new LinkedHashMap<>();
    private static volatile boolean frozen = false;
    private static volatile long version = 1;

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
        ContributionRegistry.registerCleanupHook(AppearanceAdapterRegistry::removeExtension);
        ContributionRegistry.registerChangeListener(AppearanceAdapterRegistry::bumpVersion);
    }

    private AppearanceAdapterRegistry() {
    }

    private static synchronized void bumpVersion() {
        version++;
    }

    private static String tex(String name) {
        return "genecore:textures/entity/" + name;
    }

    private static void registerBuiltin(SpeciesAppearanceAdapterSpec spec) {
        BUILTINS.put(spec.entityTypeId(), spec);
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

    private static SpeciesAppearanceAdapterSpec activeOverride(String id) {
        List<TrackedAdapter> list = EXTENSIONS.get(id);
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

    public static synchronized void removeExtension(String extensionId) {
        boolean changed = false;
        for (java.util.Iterator<Map.Entry<String, List<TrackedAdapter>>> iterator = EXTENSIONS.entrySet().iterator();
                iterator.hasNext();) {
            Map.Entry<String, List<TrackedAdapter>> entry = iterator.next();
            if (entry.getValue().removeIf(tracked -> extensionId.equals(tracked.extensionId()))) {
                changed = true;
            }
            if (entry.getValue().isEmpty()) {
                iterator.remove();
            }
        }
        if (changed) {
            version++;
        }
    }

    public static synchronized SpeciesAppearanceAdapterSpec registerExtension(String ownerNamespace,
            SpeciesAppearanceAdapterSpec spec) {
        return registerExtension(ownerNamespace, "", "", spec);
    }

    public static synchronized SpeciesAppearanceAdapterSpec registerExtension(String ownerNamespace,
            String extensionId, String contributionId, SpeciesAppearanceAdapterSpec spec) {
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
        List<TrackedAdapter> list = EXTENSIONS.computeIfAbsent(id, ignored -> new ArrayList<>());
        if (extensionId != null && !extensionId.isBlank()) {
            list.removeIf(existing -> extensionId.equals(existing.extensionId()));
        }
        list.add(new TrackedAdapter(spec, extensionId == null ? "" : extensionId,
                contributionId == null ? "" : contributionId));
        version++;
        return spec;
    }

    /** Registers a capability addition for an existing entity type (extension-safe merge). */
    public static synchronized SpeciesAppearanceAdapterSpec extendCapabilities(String ownerNamespace,
            String entityTypeId, Set<String> extraCapabilities) {
        return extendCapabilities(ownerNamespace, "", "", entityTypeId, extraCapabilities);
    }

    public static synchronized SpeciesAppearanceAdapterSpec extendCapabilities(String ownerNamespace,
            String extensionId, String contributionId, String entityTypeId, Set<String> extraCapabilities) {
        if (frozen) {
            throw new IllegalStateException("appearance adapter registry is frozen");
        }
        String id = normalizeEntity(entityTypeId, ownerNamespace);
        SpeciesAppearanceAdapterSpec base = resolveSpec(id);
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
        List<TrackedAdapter> list = EXTENSIONS.computeIfAbsent(id, ignored -> new ArrayList<>());
        if (extensionId != null && !extensionId.isBlank()) {
            list.removeIf(existing -> extensionId.equals(existing.extensionId()));
        }
        list.add(new TrackedAdapter(spec, extensionId == null ? "" : extensionId,
                contributionId == null ? "" : contributionId));
        version++;
        return spec;
    }

    public static synchronized boolean isRegistered(String entityTypeId) {
        return get(entityTypeId) != null;
    }

    public static synchronized SpeciesAppearanceAdapterSpec get(String entityTypeId) {
        if (entityTypeId == null) {
            return null;
        }
        SpeciesAppearanceAdapterSpec override = activeOverride(entityTypeId);
        return override != null ? override : BUILTINS.get(entityTypeId);
    }

    public static synchronized SpeciesAppearanceAdapterSpec resolveSpec(String entityTypeId) {
        SpeciesAppearanceAdapterSpec spec = get(entityTypeId);
        return spec != null ? spec : SpeciesAppearanceAdapterSpec.fallback();
    }

    public static synchronized Collection<SpeciesAppearanceAdapterSpec> all() {
        Map<String, SpeciesAppearanceAdapterSpec> combined = new LinkedHashMap<>(BUILTINS);
        for (String id : EXTENSIONS.keySet()) {
            SpeciesAppearanceAdapterSpec override = activeOverride(id);
            if (override != null) {
                combined.put(id, override);
            }
        }
        return Collections.unmodifiableList(new ArrayList<>(combined.values()));
    }

    public static synchronized List<String> registeredSpecies() {
        Set<String> ids = new LinkedHashSet<>(BUILTINS.keySet());
        for (String id : EXTENSIONS.keySet()) {
            if (activeOverride(id) != null) {
                ids.add(id);
            }
        }
        return List.copyOf(ids);
    }

    public static synchronized long version() {
        return version;
    }

    public static synchronized void freeze() {
        frozen = true;
    }

    public static synchronized void resetExtensions() {
        EXTENSIONS.clear();
        frozen = false;
        version++;
    }

    static final class Snapshot {
        private final Map<String, List<TrackedAdapter>> extensions;
        private final boolean frozen;
        private final long version;

        private Snapshot(Map<String, List<TrackedAdapter>> extensions, boolean frozen, long version) {
            this.extensions = new LinkedHashMap<>();
            for (Map.Entry<String, List<TrackedAdapter>> entry : extensions.entrySet()) {
                this.extensions.put(entry.getKey(), new ArrayList<>(entry.getValue()));
            }
            this.frozen = frozen;
            this.version = version;
        }
    }

    static synchronized Snapshot snapshotState() {
        return new Snapshot(EXTENSIONS, frozen, version);
    }

    static synchronized void restoreState(Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        EXTENSIONS.clear();
        for (Map.Entry<String, List<TrackedAdapter>> entry : snapshot.extensions.entrySet()) {
            EXTENSIONS.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        }
        frozen = snapshot.frozen;
        version = snapshot.version;
    }
}
