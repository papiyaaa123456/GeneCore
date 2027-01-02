package com.genecore.foundation.ability;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.genecore.foundation.core.GeneEffect;
import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.gene.GeneRegistry;

/** Cached reverse index: which genes declare a given ability target. */
public final class AbilityGeneIndex {
    private static long cachedVersion = Long.MIN_VALUE;
    private static Map<String, Set<String>> genesByAbility = Map.of();

    private AbilityGeneIndex() {
    }

    private static synchronized void ensure() {
        long version = GeneRegistry.version();
        if (version == cachedVersion) {
            return;
        }
        Map<String, Set<String>> built = new LinkedHashMap<>();
        for (GeneDefinition definition : GeneRegistry.all()) {
            for (GeneEffect effect : definition.effects()) {
                if (effect.kind() != GeneEffect.Kind.ABILITY) {
                    continue;
                }
                String abilityId = effect.target();
                if (abilityId == null || abilityId.isBlank()) {
                    continue;
                }
                built.computeIfAbsent(abilityId.trim().toLowerCase(java.util.Locale.ROOT),
                        ignored -> new LinkedHashSet<>()).add(definition.id());
            }
        }
        Map<String, Set<String>> immutable = new LinkedHashMap<>();
        for (Map.Entry<String, Set<String>> entry : built.entrySet()) {
            immutable.put(entry.getKey(), Collections.unmodifiableSet(new LinkedHashSet<>(entry.getValue())));
        }
        genesByAbility = Collections.unmodifiableMap(immutable);
        cachedVersion = version;
    }

    public static Set<String> grantingGenes(String abilityId) {
        ensure();
        if (abilityId == null) {
            return Set.of();
        }
        Set<String> genes = genesByAbility.get(abilityId.trim().toLowerCase(java.util.Locale.ROOT));
        return genes == null ? Set.of() : genes;
    }

    public static List<String> abilities() {
        ensure();
        return List.copyOf(genesByAbility.keySet());
    }
}
