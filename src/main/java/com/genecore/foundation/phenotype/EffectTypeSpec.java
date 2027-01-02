package com.genecore.foundation.phenotype;

import java.util.Locale;
import java.util.Set;

/**
 * Definition of an effect type: its id, the combination rules it accepts, its explicit default
 * rule, the runtime executor id and the optional custom combiner id.
 */
public record EffectTypeSpec(String id, Set<EffectCombineRule> allowedRules,
        EffectCombineRule defaultRule, String executorId, String combinerId) {

    public EffectTypeSpec {
        id = id == null ? "" : id.trim().toLowerCase(Locale.ROOT);
        if (id.isEmpty()) {
            throw new IllegalArgumentException("effect type id must not be blank");
        }
        allowedRules = allowedRules == null || allowedRules.isEmpty()
                ? Set.of(EffectCombineRule.ADD) : Set.copyOf(allowedRules);
        defaultRule = defaultRule == null ? EffectCombineRule.ADD : defaultRule;
        if (!allowedRules.contains(defaultRule)) {
            throw new IllegalArgumentException("default rule " + defaultRule + " is not allowed for effect type " + id);
        }
        executorId = executorId == null ? "" : executorId.trim();
        combinerId = combinerId == null ? "" : combinerId.trim();
    }

    public static EffectTypeSpec builtin(String id, Set<EffectCombineRule> allowed,
            EffectCombineRule defaultRule, String executorId) {
        return new EffectTypeSpec(id, allowed, defaultRule, executorId, "");
    }

    public boolean accepts(EffectCombineRule rule) {
        return rule != null && this.allowedRules.contains(rule);
    }
}
