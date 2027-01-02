package com.genecore.foundation.gene;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.genecore.foundation.core.GeneCategory;
import com.genecore.foundation.core.GeneEffect;
import com.genecore.foundation.expression.ExpressionCache;

/**
 * Single authoritative gene definition registry.
 *
 * <p>{@code GeneCatalog} installs itself only as the bootstrapper that registers the built-in
 * definitions once; after bootstrap {@code GeneCatalog} is a thin facade over this registry.
 * External addon genes are namespaced and isolated from the core snapshot. Once frozen the
 * registry rejects further writes until {@link #resetExtensions()} is called.</p>
 */
public final class GeneRegistry {
    private static final Map<String, GeneDefinition> DEFINITIONS = new LinkedHashMap<>();
    private static final Map<String, GeneDefinition> CORE_BASELINE = new LinkedHashMap<>();
    /** Stage 22: ids registered by addons; removed again by {@link #resetExtensions()}. */
    private static final Set<String> EXTERNAL_IDS = new LinkedHashSet<>();
    // volatile: bootstrap state is read by worker/server threads without taking the registry lock
    private static volatile Runnable bootstrapper;
    private static volatile boolean bootstrapping;
    private static volatile boolean bootstrapped;
    private static volatile boolean frozen;
    private static volatile long version = 1L;

    private GeneRegistry() {
    }

    /**
     * Registers the supplier of the built-in gene library. Called once by {@code GeneCatalog}'s
     * static initializer (dependency inversion: the pure foundation never imports legacy code).
     */
    public static synchronized void setBootstrapper(Runnable bootstrap) {
        if (bootstrapper == null) {
            bootstrapper = bootstrap;
        }
    }

    public static synchronized boolean isBootstrapped() {
        return bootstrapped;
    }

    /**
     * Runs the bootstrapper exactly once without holding the registry lock during bootstrapping
     * (the bootstrapper may re-enter {@link #register(GeneDefinition)} while loading classes).
     */
    private static void ensureBootstrapped() {
        Runnable step;
        synchronized (GeneRegistry.class) {
            if (bootstrapped || bootstrapping) {
                return;
            }
            step = bootstrapper;
            if (step == null) {
                return;
            }
            bootstrapping = true;
        }
        try {
            step.run();
        } finally {
            synchronized (GeneRegistry.class) {
                bootstrapping = false;
                bootstrapped = true;
                if (CORE_BASELINE.isEmpty()) {
                    CORE_BASELINE.putAll(DEFINITIONS);
                }
            }
        }
    }

    /** Registers (or replaces, keeping registration order) a core gene definition. */
    public static synchronized void register(GeneDefinition definition) {
        if (definition == null || definition.id().isEmpty()) {
            return;
        }
        if (frozen && !bootstrapping) {
            throw new IllegalStateException("gene registry is frozen; cannot register " + definition.id());
        }
        GeneDefinition previous = DEFINITIONS.put(definition.id(), definition);
        if (!definition.equals(previous)) {
            touch();
        }
    }

    /**
     * Stage 22: registers an addon-owned gene definition. External ids keep their namespace and may
     * never shadow a core or previously registered definition. Returns false on conflict or when
     * the registry is frozen.
     */
    public static synchronized boolean registerExternal(GeneDefinition definition) {
        ensureBootstrapped();
        if (frozen || definition == null || definition.id().isEmpty() || definition.id().indexOf(':') < 0) {
            return false;
        }
        if (definition.id().startsWith("genecore:") || DEFINITIONS.containsKey(definition.id())) {
            return false;
        }
        DEFINITIONS.put(definition.id(), definition);
        EXTERNAL_IDS.add(definition.id());
        touch();
        return true;
    }

    /**
     * Stage 22: appends extension effects to an existing gene. Core effects are always preserved and
     * no existing effect is removed; addon contributions combine additively. Returns false when
     * frozen or the gene does not exist.
     */
    public static synchronized boolean addEffectsAdditive(String geneId, List<GeneEffect> extra) {
        ensureBootstrapped();
        if (frozen) {
            return false;
        }
        GeneDefinition definition = get(geneId);
        if (definition == null) {
            return false;
        }
        List<GeneEffect> merged = new ArrayList<>(definition.effects());
        boolean changed = false;
        if (extra != null) {
            for (GeneEffect effect : extra) {
                if (effect != null) {
                    merged.add(effect);
                    changed = true;
                }
            }
        }
        if (!changed) {
            return true;
        }
        GeneMetadata old = definition.metadata();
        GeneMetadata updated = new GeneMetadata(old.mutationCandidate(), merged,
                old.appearanceTraits(), old.production(), old.environment());
        GeneDefinition replacement = new GeneDefinition(definition.id(), definition.sourceSpecies(),
                definition.category(), definition.compatibleSpecies(), definition.conflicts(),
                definition.bandSize(), definition.bandColor(), definition.mutationOnly(), updated);
        DEFINITIONS.put(definition.id(), replacement);
        touch();
        return true;
    }

    private static void touch() {
        version++;
        ExpressionCache.shared().clear();
    }

    /** Immutable snapshot of core (non-addon) gene definitions keyed by id. */
    public static synchronized Map<String, GeneDefinition> coreSnapshot() {
        ensureBootstrapped();
        Map<String, GeneDefinition> snapshot = new LinkedHashMap<>();
        for (Map.Entry<String, GeneDefinition> entry : DEFINITIONS.entrySet()) {
            if (!EXTERNAL_IDS.contains(entry.getKey())) {
                snapshot.put(entry.getKey(), entry.getValue());
            }
        }
        return Collections.unmodifiableMap(snapshot);
    }

    /** Stage 22: ids registered through {@link #registerExternal(GeneDefinition)}. */
    public static synchronized List<String> externalIds() {
        return List.copyOf(EXTERNAL_IDS);
    }

    /** Registry mutation version; participates in phenotype caches. */
    public static synchronized long version() {
        return version;
    }

    public static synchronized boolean isFrozen() {
        return frozen;
    }

    /** Freezes the registry after addon commit; further writes are rejected until reset. */
    public static synchronized void freeze() {
        ensureBootstrapped();
        frozen = true;
    }

    /** Testing/reload hook: clears external genes, restores core baseline and unfreezes. */
    public static synchronized void resetExtensions() {
        ensureBootstrapped();
        Set<String> baselineIds = new LinkedHashSet<>(CORE_BASELINE.keySet());
        DEFINITIONS.keySet().removeIf(id -> !baselineIds.contains(id));
        for (Map.Entry<String, GeneDefinition> entry : CORE_BASELINE.entrySet()) {
            DEFINITIONS.put(entry.getKey(), entry.getValue());
        }
        EXTERNAL_IDS.clear();
        frozen = false;
        touch();
    }

    /** Atomic distinct snapshot of the full registry state used to roll back a failed addon commit. */
    public record Snapshot(Map<String, GeneDefinition> definitions, Set<String> externalIds,
            long version, boolean frozen) {
        public Snapshot {
            definitions = Collections.unmodifiableMap(new LinkedHashMap<>(definitions));
            externalIds = Collections.unmodifiableSet(new LinkedHashSet<>(externalIds));
        }
    }

    public static synchronized Snapshot snapshotState() {
        ensureBootstrapped();
        return new Snapshot(new LinkedHashMap<>(DEFINITIONS), new LinkedHashSet<>(EXTERNAL_IDS), version, frozen);
    }

    public static synchronized void restoreState(Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        DEFINITIONS.clear();
        DEFINITIONS.putAll(snapshot.definitions());
        EXTERNAL_IDS.clear();
        EXTERNAL_IDS.addAll(snapshot.externalIds());
        version = snapshot.version();
        frozen = snapshot.frozen();
        ExpressionCache.shared().clear();
    }

    /** Strips the {@code genecore:} namespace (null-safe). */
    public static String normalize(String id) {
        return GeneDefinition.normalize(id);
    }

    public static synchronized int size() {
        ensureBootstrapped();
        return DEFINITIONS.size();
    }

    public static synchronized GeneDefinition get(String id) {
        ensureBootstrapped();
        if (id == null) {
            return null;
        }
        return DEFINITIONS.get(normalize(id));
    }

    public static boolean exists(String id) {
        return get(id) != null;
    }

    public static GeneDefinition require(String id) {
        GeneDefinition definition = get(id);
        if (definition == null) {
            throw new IllegalArgumentException("Unknown gene id: " + id);
        }
        return definition;
    }

    public static synchronized Collection<GeneDefinition> all() {
        ensureBootstrapped();
        return Collections.unmodifiableList(new ArrayList<>(DEFINITIONS.values()));
    }

    public static synchronized List<String> ids() {
        ensureBootstrapped();
        return List.copyOf(DEFINITIONS.keySet());
    }

    public static synchronized int indexOf(String id) {
        ensureBootstrapped();
        String path = normalize(id);
        int i = 0;
        for (String key : DEFINITIONS.keySet()) {
            if (key.equals(path)) {
                return i;
            }
            i++;
        }
        return Integer.MAX_VALUE;
    }

    /** Mutation-only genes in registration order. */
    public static synchronized List<GeneDefinition> mutations() {
        ensureBootstrapped();
        List<GeneDefinition> result = new ArrayList<>();
        for (GeneDefinition definition : DEFINITIONS.values()) {
            if (definition.mutationOnly()) {
                result.add(definition);
            }
        }
        return Collections.unmodifiableList(result);
    }

    /** All mutation-pool candidates (mutation-only genes plus flagged core / variant genes). */
    public static synchronized List<GeneDefinition> mutationPool() {
        ensureBootstrapped();
        List<GeneDefinition> result = new ArrayList<>();
        for (GeneDefinition definition : DEFINITIONS.values()) {
            if (definition.mutationCandidate()) {
                result.add(definition);
            }
        }
        return Collections.unmodifiableList(result);
    }

    /** Natural (non-mutation) genes whose source species matches the given entity type id. */
    public static synchronized List<GeneDefinition> naturalGenesOf(String speciesId) {
        ensureBootstrapped();
        List<GeneDefinition> result = new ArrayList<>();
        for (GeneDefinition definition : DEFINITIONS.values()) {
            if (!definition.mutationOnly() && definition.sourceSpecies().equals(speciesId)) {
                result.add(definition);
            }
        }
        return Collections.unmodifiableList(result);
    }

    /** Genes a species can host (empty compatibleSpecies = all species). */
    public static synchronized List<GeneDefinition> compatibleWith(String speciesId) {
        ensureBootstrapped();
        List<GeneDefinition> result = new ArrayList<>();
        for (GeneDefinition definition : DEFINITIONS.values()) {
            if (definition.isCompatibleWith(speciesId)) {
                result.add(definition);
            }
        }
        return Collections.unmodifiableList(result);
    }

    public static synchronized List<GeneDefinition> byCategory(GeneCategory category) {
        ensureBootstrapped();
        List<GeneDefinition> result = new ArrayList<>();
        for (GeneDefinition definition : DEFINITIONS.values()) {
            if (definition.category() == category) {
                result.add(definition);
            }
        }
        return Collections.unmodifiableList(result);
    }
}
