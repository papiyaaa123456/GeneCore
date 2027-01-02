package com.genecore.genecore;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.genecore.api.MechanicOutcome;
import com.genecore.api.MechanicPoint;
import com.genecore.extension.ExtensionHooks;

/**
 * Pure-Java rules deciding how a sampled stack's explicitly stored genes extend its species
 * extraction recipe.
 *
 * <p>The JSON species recipe still controls the baseline extraction of natural genes and its
 * probabilistic bonus genes. When a sample carries a stored {@code genecore:genes} list, every
 * valid gene in that list that is not part of the species' natural catalog is treated as an
 * acquired gene (a mutation, an engineered edit or an inherited foreign gene): it becomes a
 * guaranteed extract output, and if the baseline recipe already lists that gene its chance is
 * raised to 100%. Natural genes keep their original recipe chances so normal samples behave
 * exactly as before.</p>
 */
public final class SampleExtractionLogic {
    private static final ThreadLocal<java.util.function.Consumer<String>> ORIGINAL_INVOCATION_OBSERVER =
            new ThreadLocal<>();

    private SampleExtractionLogic() {
    }

    /** Package-visible test hook observing actual original-supplier invocations in this class. */
    static void setOriginalInvocationObserverForTests(java.util.function.Consumer<String> observer) {
        if (observer == null) {
            ORIGINAL_INVOCATION_OBSERVER.remove();
        } else {
            ORIGINAL_INVOCATION_OBSERVER.set(observer);
        }
    }

    private static void notifyOriginalInvocation(String mode) {
        java.util.function.Consumer<String> observer = ORIGINAL_INVOCATION_OBSERVER.get();
        if (observer != null) {
            observer.accept(mode);
        }
    }

    /** Natural catalog gene ids for a species, normalized; empty for null/unknown species. */
    public static Set<String> naturalGeneIds(String speciesId) {
        Set<String> out = new LinkedHashSet<>();
        if (speciesId == null || speciesId.isBlank()) {
            return Collections.unmodifiableSet(out);
        }
        for (Gene gene : GeneCatalog.naturalGenesOf(speciesId)) {
            out.add(gene.id());
        }
        return Collections.unmodifiableSet(out);
    }

    /**
     * Stored genes that need a new guaranteed extract output prepended to the baseline recipe:
     * valid, non-natural for the species, not already present among the recipe's output genes,
     * de-duplicated in stored order.
     */
    public static List<String> extraGeneIds(String speciesId, Collection<String> storedGenes,
            Collection<String> baseOutputGeneIds) {
        Set<String> natural = naturalGeneIds(speciesId);
        Set<String> base = normalizedIds(baseOutputGeneIds);
        String safeSpecies = speciesId == null ? "" : speciesId;
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("mode", "extra");
        data.put("species", safeSpecies);
        data.put("storedGenes", storedGenes == null ? List.of() : List.copyOf(storedGenes));
        data.put("baseGenes", List.copyOf(base));
        java.util.function.Supplier<List<String>> original = () -> {
            notifyOriginalInvocation("extra");
            return computeExtraGeneIds(storedGenes, natural, base);
        };
        MechanicOutcome outcome = ExtensionHooks.mechanicLazy(MechanicPoint.SAMPLE_EXTRACTION, safeSpecies, data,
                original::get);
        if (outcome.failed() || outcome.cancelled()) {
            return List.of();
        }
        Object value = outcome.value();
        if (value instanceof Collection<?>) {
            return normalizeCollection(value, List.of());
        }
        return normalizeCollection(value, original.get());
    }

    private static List<String> computeExtraGeneIds(Collection<String> storedGenes, Set<String> natural,
            Set<String> base) {
        Set<String> seen = new LinkedHashSet<>();
        List<String> out = new ArrayList<>();
        if (storedGenes != null) {
            for (String raw : storedGenes) {
                Gene gene = GeneCatalog.get(raw);
                if (gene == null) {
                    continue;
                }
                String id = gene.id();
                if (natural.contains(id) || base.contains(id) || !seen.add(id)) {
                    continue;
                }
                out.add(id);
            }
        }
        return List.copyOf(out);
    }

    /**
     * Valid stored genes that are not natural for the species. Any baseline recipe output whose
     * gene is in this set is guaranteed (100%) instead of its configured chance.
     */
    public static Set<String> guaranteedGeneIds(String speciesId, Collection<String> storedGenes) {
        Set<String> natural = naturalGeneIds(speciesId);
        String safeSpecies = speciesId == null ? "" : speciesId;
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("mode", "guaranteed");
        data.put("species", safeSpecies);
        data.put("storedGenes", storedGenes == null ? List.of() : List.copyOf(storedGenes));
        java.util.function.Supplier<Set<String>> original = () -> {
            notifyOriginalInvocation("guaranteed");
            return computeGuaranteedGeneIds(storedGenes, natural);
        };
        MechanicOutcome outcome = ExtensionHooks.mechanicLazy(MechanicPoint.SAMPLE_EXTRACTION, safeSpecies, data,
                original::get);
        if (outcome.failed() || outcome.cancelled()) {
            return Set.of();
        }
        Object value = outcome.value();
        List<String> normalized = value instanceof Collection<?> collection
                ? normalizeCollection(collection, List.of())
                : normalizeCollection(value, List.copyOf(original.get()));
        return Set.copyOf(normalized);
    }

    private static Set<String> computeGuaranteedGeneIds(Collection<String> storedGenes, Set<String> natural) {
        Set<String> out = new LinkedHashSet<>();
        if (storedGenes != null) {
            for (String raw : storedGenes) {
                Gene gene = GeneCatalog.get(raw);
                if (gene != null && !natural.contains(gene.id())) {
                    out.add(gene.id());
                }
            }
        }
        return Collections.unmodifiableSet(out);
    }

    private static List<String> normalizeCollection(Object value, List<String> fallback) {
        if (!(value instanceof Collection<?> collection)) {
            return fallback;
        }
        Set<String> seen = new LinkedHashSet<>();
        List<String> out = new ArrayList<>();
        for (Object raw : collection) {
            if (!(raw instanceof String text)) {
                continue;
            }
            Gene gene = GeneCatalog.get(text);
            if (gene != null && seen.add(gene.id())) {
                out.add(gene.id());
            }
        }
        return List.copyOf(out);
    }

    private static Set<String> normalizedIds(Collection<String> rawIds) {
        Set<String> out = new LinkedHashSet<>();
        if (rawIds == null) {
            return out;
        }
        for (String raw : rawIds) {
            Gene gene = GeneCatalog.get(raw);
            if (gene != null) {
                out.add(gene.id());
            }
        }
        return out;
    }
}
