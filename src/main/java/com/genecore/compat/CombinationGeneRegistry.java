package com.genecore.compat;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.genecore.genecore.GeneCatalog;

/**
 * Small curated registry of special gene combinations. Every entry triggers purely from its
 * required gene set.
 */
public final class CombinationGeneRegistry {
    public static final String RADIANT_VEIL = "radiant_veil";
    public static final String PRISMATIC_SHELL = "prismatic_shell";
    public static final String TEMPEST_STRIDE = "tempest_stride";

    private static final Map<String, CombinationGene> COMBINATIONS = new LinkedHashMap<>();

    static {
        register(new CombinationGene(RADIANT_VEIL,
                List.of(GeneCatalog.CRYSTAL, GeneCatalog.GLOW)));
        register(new CombinationGene(PRISMATIC_SHELL,
                List.of(GeneCatalog.CRYSTAL, GeneCatalog.ARMOR, GeneCatalog.SPIKE)));
        register(new CombinationGene(TEMPEST_STRIDE,
                List.of(GeneCatalog.GIANT, GeneCatalog.SWIFT)));
    }

    private CombinationGeneRegistry() {
    }

    private static void register(CombinationGene combination) {
        if (COMBINATIONS.containsKey(combination.id())) {
            throw new IllegalStateException("duplicate combination id: " + combination.id());
        }
        if (COMBINATIONS.size() >= 6) {
            throw new IllegalStateException("Stage 12 keeps the combination list small (max 6)");
        }
        COMBINATIONS.put(combination.id(), combination);
    }

    public static List<CombinationGene> all() {
        return List.copyOf(COMBINATIONS.values());
    }

    public static CombinationGene get(String id) {
        return id == null ? null : COMBINATIONS.get(id);
    }

    public static boolean exists(String id) {
        return id != null && COMBINATIONS.containsKey(id);
    }

    /** All combinations whose required genes are currently satisfied. */
    public static List<CombinationGene> matchAll(Collection<String> genes) {
        List<CombinationGene> matched = new ArrayList<>();
        for (CombinationGene combination : COMBINATIONS.values()) {
            if (combination.matches(genes)) {
                matched.add(combination);
            }
        }
        return List.copyOf(matched);
    }

    /** Deterministic first matching combination, or null when the genotype has no combination. */
    public static CombinationGene firstMatch(Collection<String> genes) {
        for (CombinationGene combination : COMBINATIONS.values()) {
            if (combination.matches(genes)) {
                return combination;
            }
        }
        return null;
    }

    /** Best match for a genotype. Used by {@link CombinationEngine} to persist discovery data. */
    public static CombinationGene bestMatch(Collection<String> genes) {
        return firstMatch(genes);
    }

    public static Map<String, CombinationGene> asMap() {
        return Collections.unmodifiableMap(COMBINATIONS);
    }
}
