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
 * Registry of effect types. Built-in definitions cover ATTRIBUTE, MOB_EFFECT, ABILITY and
 * METABOLISM; addons register additional types before the registry is frozen.
 */
public final class EffectTypeRegistry {
    private static final Map<String, EffectTypeSpec> TYPES = new LinkedHashMap<>();
    private static final Set<String> EXTENSION_IDS = new LinkedHashSet<>();
    private static volatile boolean frozen = false;
    private static volatile long version = 1;

    static {
        registerBuiltin(EffectTypeSpec.builtin("attribute",
                Set.of(EffectCombineRule.ADD, EffectCombineRule.MULTIPLY, EffectCombineRule.OVERRIDE,
                        EffectCombineRule.UNIQUE, EffectCombineRule.MAX, EffectCombineRule.MIN),
                EffectCombineRule.ADD, "genecore:attribute"));
        registerBuiltin(EffectTypeSpec.builtin("mob_effect",
                Set.of(EffectCombineRule.MAX, EffectCombineRule.OVERRIDE, EffectCombineRule.UNIQUE,
                        EffectCombineRule.ADD),
                EffectCombineRule.MAX, "genecore:mob_effect"));
        registerBuiltin(EffectTypeSpec.builtin("ability",
                Set.of(EffectCombineRule.UNIQUE, EffectCombineRule.OVERRIDE),
                EffectCombineRule.UNIQUE, "genecore:ability"));
        registerBuiltin(EffectTypeSpec.builtin("metabolism",
                Set.of(EffectCombineRule.ADD, EffectCombineRule.MULTIPLY, EffectCombineRule.OVERRIDE,
                        EffectCombineRule.UNIQUE, EffectCombineRule.MAX, EffectCombineRule.MIN),
                EffectCombineRule.ADD, "genecore:metabolism"));
    }

    private EffectTypeRegistry() {
    }

    private static synchronized void registerBuiltin(EffectTypeSpec spec) {
        TYPES.put(spec.id(), spec);
    }

    public static synchronized EffectTypeSpec registerExtension(String ownerNamespace, EffectTypeSpec spec) {
        if (frozen) {
            throw new IllegalStateException("effect type registry is frozen");
        }
        if (spec == null) {
            throw new IllegalArgumentException("effect type spec must not be null");
        }
        String id = spec.id();
        if (id.indexOf(':') < 0 && ownerNamespace != null && !ownerNamespace.isBlank()) {
            id = ownerNamespace.trim().toLowerCase(Locale.ROOT) + ":" + id;
            spec = new EffectTypeSpec(id, spec.allowedRules(), spec.defaultRule(), spec.executorId(), spec.combinerId());
        }
        if (id.indexOf(':') < 0) {
            throw new IllegalArgumentException("extension effect type id must be namespaced: " + id);
        }
        if (TYPES.containsKey(id)) {
            throw new IllegalArgumentException("effect type already registered: " + id);
        }
        TYPES.put(id, spec);
        EXTENSION_IDS.add(id);
        version++;
        return spec;
    }

    public static synchronized EffectTypeSpec get(String id) {
        return id == null ? null : TYPES.get(id.trim().toLowerCase(Locale.ROOT));
    }

    public static synchronized EffectTypeSpec require(String id) {
        EffectTypeSpec spec = get(id);
        if (spec == null) {
            throw new IllegalArgumentException("Unknown effect type: " + id);
        }
        return spec;
    }

    public static synchronized boolean contains(String id) {
        return get(id) != null;
    }

    public static synchronized Collection<EffectTypeSpec> all() {
        return Collections.unmodifiableList(new ArrayList<>(TYPES.values()));
    }

    public static synchronized List<String> ids() {
        return List.copyOf(TYPES.keySet());
    }

    public static synchronized long version() {
        return version;
    }

    public static boolean isFrozen() {
        return frozen;
    }

    public static synchronized void freeze() {
        frozen = true;
    }

    public static synchronized void resetExtensions() {
        for (String id : EXTENSION_IDS) {
            TYPES.remove(id);
        }
        EXTENSION_IDS.clear();
        frozen = false;
        version++;
    }

    /** Immutable baseline copy used by atomic extension commit/rollback. */
    static final class Snapshot {
        private final Map<String, EffectTypeSpec> types;
        private final Set<String> extensionIds;
        private final boolean frozen;
        private final long version;

        private Snapshot(Map<String, EffectTypeSpec> types, Set<String> extensionIds, boolean frozen, long version) {
            this.types = new LinkedHashMap<>(types);
            this.extensionIds = new LinkedHashSet<>(extensionIds);
            this.frozen = frozen;
            this.version = version;
        }
    }

    static synchronized Snapshot snapshotState() {
        return new Snapshot(TYPES, EXTENSION_IDS, frozen, version);
    }

    static synchronized void restoreState(Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        TYPES.clear();
        TYPES.putAll(snapshot.types);
        EXTENSION_IDS.clear();
        EXTENSION_IDS.addAll(snapshot.extensionIds);
        frozen = snapshot.frozen;
        version = snapshot.version;
    }
}
