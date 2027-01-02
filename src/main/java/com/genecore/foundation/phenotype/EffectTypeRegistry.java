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
 * Registry of effect types. Built-in definitions cover ATTRIBUTE, MOB_EFFECT, ABILITY and
 * METABOLISM; addons register additional types before the registry is frozen.
 */
public final class EffectTypeRegistry {
    private static final Map<String, EffectTypeSpec> TYPES = new LinkedHashMap<>();
    private static final Set<String> EXTENSION_IDS = new LinkedHashSet<>();
    private static final Map<String, String> CONTRIBUTIONS = new LinkedHashMap<>();
    private static final Map<String, String> OWNERS = new LinkedHashMap<>();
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
        ContributionRegistry.registerCleanupHook(EffectTypeRegistry::removeExtension);
        ContributionRegistry.registerContributionCleanupHook(EffectTypeRegistry::removeContribution);
        ContributionRegistry.registerChangeListener(EffectTypeRegistry::bumpVersion);
    }

    private EffectTypeRegistry() {
    }

    private static synchronized void bumpVersion() {
        version++;
    }

    private static boolean active(String id) {
        String contribution = CONTRIBUTIONS.get(id);
        if (contribution != null && !contribution.isEmpty()) {
            return ContributionRegistry.isActive(contribution);
        }
        String extension = OWNERS.get(id);
        return extension == null || extension.isEmpty() || ExtensionRegistry.isActive(extension);
    }

    public static synchronized void removeExtension(String extensionId) {
        boolean changed = false;
        for (String id : new ArrayList<>(EXTENSION_IDS)) {
            if (extensionId.equals(OWNERS.get(id))) {
                TYPES.remove(id);
                EXTENSION_IDS.remove(id);
                CONTRIBUTIONS.remove(id);
                OWNERS.remove(id);
                changed = true;
            }
        }
        if (changed) {
            version++;
        }
    }

    public static synchronized void removeContribution(String contributionId) {
        boolean changed = false;
        for (String id : new ArrayList<>(EXTENSION_IDS)) {
            if (contributionId.equals(CONTRIBUTIONS.get(id))) {
                TYPES.remove(id);
                EXTENSION_IDS.remove(id);
                CONTRIBUTIONS.remove(id);
                OWNERS.remove(id);
                changed = true;
            }
        }
        if (changed) {
            version++;
        }
    }

    private static synchronized void registerBuiltin(EffectTypeSpec spec) {
        TYPES.put(spec.id(), spec);
    }

    public static synchronized EffectTypeSpec registerExtension(String ownerNamespace, EffectTypeSpec spec) {
        return registerExtension(ownerNamespace, "", "", spec);
    }

    public static synchronized EffectTypeSpec registerExtension(String ownerNamespace, String extensionId,
            String contributionId, EffectTypeSpec spec) {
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
        if (extensionId != null && !extensionId.isBlank()) {
            OWNERS.put(id, extensionId);
        }
        if (contributionId != null && !contributionId.isBlank()) {
            CONTRIBUTIONS.put(id, contributionId);
        }
        version++;
        return spec;
    }

    public static synchronized EffectTypeSpec get(String id) {
        if (id == null) {
            return null;
        }
        String normalized = id.trim().toLowerCase(Locale.ROOT);
        return active(normalized) ? TYPES.get(normalized) : null;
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
        ArrayList<EffectTypeSpec> result = new ArrayList<>();
        for (Map.Entry<String, EffectTypeSpec> entry : TYPES.entrySet()) {
            if (active(entry.getKey())) {
                result.add(entry.getValue());
            }
        }
        return Collections.unmodifiableList(result);
    }

    public static synchronized List<String> ids() {
        ArrayList<String> result = new ArrayList<>();
        for (String id : TYPES.keySet()) {
            if (active(id)) {
                result.add(id);
            }
        }
        return List.copyOf(result);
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
        CONTRIBUTIONS.clear();
        OWNERS.clear();
        frozen = false;
        version++;
    }

    /** Immutable baseline copy used by atomic extension commit/rollback. */
    static final class Snapshot {
        private final Map<String, EffectTypeSpec> types;
        private final Set<String> extensionIds;
        private final Map<String, String> contributions;
        private final Map<String, String> owners;
        private final boolean frozen;
        private final long version;

        private Snapshot(Map<String, EffectTypeSpec> types, Set<String> extensionIds,
                Map<String, String> contributions, Map<String, String> owners, boolean frozen, long version) {
            this.types = new LinkedHashMap<>(types);
            this.extensionIds = new LinkedHashSet<>(extensionIds);
            this.contributions = new LinkedHashMap<>(contributions);
            this.owners = new LinkedHashMap<>(owners);
            this.frozen = frozen;
            this.version = version;
        }
    }

    static synchronized Snapshot snapshotState() {
        return new Snapshot(TYPES, EXTENSION_IDS, CONTRIBUTIONS, OWNERS, frozen, version);
    }

    static synchronized void restoreState(Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        TYPES.clear();
        TYPES.putAll(snapshot.types);
        EXTENSION_IDS.clear();
        EXTENSION_IDS.addAll(snapshot.extensionIds);
        CONTRIBUTIONS.clear();
        CONTRIBUTIONS.putAll(snapshot.contributions);
        OWNERS.clear();
        OWNERS.putAll(snapshot.owners);
        frozen = snapshot.frozen;
        version = snapshot.version;
    }
}
