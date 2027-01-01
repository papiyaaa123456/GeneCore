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

/**
 * Unified, fixed gene registry (plan A: fixed gene library).
 *
 * <p>The registry is a passive store: the legacy {@code GeneCatalog} installs itself as bootstrapper
 * and registers the 48 built-in {@link GeneDefinition}s once. Foundation services resolve genes only
 * through this registry - no machine or entity keeps its own hard-coded gene table.</p>
 */
public final class GeneRegistry {
    private static final Map<String, GeneDefinition> DEFINITIONS = new LinkedHashMap<>();
    /** Stage 22: ids registered by addons; removed again by {@link #resetExtensions()}. */
    private static final Set<String> EXTERNAL_IDS = new LinkedHashSet<>();
    // volatile: bootstrap state is read by worker/server threads without taking the registry lock
    private static volatile Runnable bootstrapper;
    private static volatile boolean bootstrapping;
    private static volatile boolean bootstrapped;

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
            }
        }
    }

    /** Registers (or replaces, keeping registration order) a gene definition. */
    public static synchronized void register(GeneDefinition definition) {
        if (definition == null || definition.id().isEmpty()) {
            return;
        }
        DEFINITIONS.put(definition.id(), definition);
    }

    /**
     * Stage 22: registers an addon-owned gene definition. External ids keep their namespace and may
     * never shadow a core or previously registered definition. Returns false on conflict.
     */
    public static synchronized boolean registerExternal(GeneDefinition definition) {
        ensureBootstrapped();
        if (definition == null || definition.id().isEmpty() || definition.id().indexOf(':') < 0) {
            return false;
        }
        if (DEFINITIONS.containsKey(definition.id())) {
            return false;
        }
        DEFINITIONS.put(definition.id(), definition);
        EXTERNAL_IDS.add(definition.id());
        return true;
    }

    /**
     * Stage 22: appends extension effects to an existing gene. Core effects are always preserved and
     * no existing effect is removed; addon contributions combine additively.
     */
    public static synchronized boolean addEffectsAdditive(String geneId, List<GeneEffect> extra) {
        ensureBootstrapped();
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
        return true;
    }

    /** Stage 22: immutable snapshot of core (non-addon) gene definitions keyed by id. */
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

    /** Stage 22: removes all addon-registered genes and restored core definitions on reload. */
    public static synchronized void resetExtensions() {
        for (String id : EXTERNAL_IDS) {
            DEFINITIONS.remove(id);
        }
        EXTERNAL_IDS.clear();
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
