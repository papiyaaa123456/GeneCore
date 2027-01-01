package com.genecore.recipe;

import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Pure-Java selection rule for already input-matched gene extraction recipes: a recipe gated by
 * {@code required_tech} is eligible only when the owner has that technology, and an eligible gated
 * recipe takes priority over an unrestricted fallback recipe. Extracted so Stage 17 logic tests can
 * exercise the rule without bootstrapping Minecraft registries.
 */
public final class GeneExtractionSelection {
    private GeneExtractionSelection() {
    }

    public static <T> T select(List<? extends T> matched, Function<? super T, String> techOf,
            Predicate<String> hasTech) {
        if (matched == null || matched.isEmpty()) {
            return null;
        }
        T unrestricted = null;
        for (T candidate : matched) {
            if (candidate == null) {
                continue;
            }
            String tech = techOf == null ? "" : techOf.apply(candidate);
            tech = tech == null ? "" : tech.trim();
            if (tech.isEmpty()) {
                if (unrestricted == null) {
                    unrestricted = candidate;
                }
                continue;
            }
            if (hasTech != null && hasTech.test(tech)) {
                return candidate;
            }
        }
        return unrestricted;
    }
}
