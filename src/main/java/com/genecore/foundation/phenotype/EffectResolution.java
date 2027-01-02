package com.genecore.foundation.phenotype;

import java.util.List;

import com.genecore.foundation.biology.MetabolismProfile;

/** Complete result of resolving all effect contributions of one genotype context. */
public record EffectResolution(List<ResolvedAttributeEffect> attributes, List<ResolvedMobEffect> mobEffects,
        List<ResolvedAbility> abilities, List<ResolvedEffect> customEffects, MetabolismProfile metabolism,
        List<EffectContribution> contributions, List<PhenotypeDiagnostic> diagnostics) {
    public EffectResolution {
        attributes = attributes == null ? List.of() : List.copyOf(attributes);
        mobEffects = mobEffects == null ? List.of() : List.copyOf(mobEffects);
        abilities = abilities == null ? List.of() : List.copyOf(abilities);
        customEffects = customEffects == null ? List.of() : List.copyOf(customEffects);
        metabolism = metabolism == null ? MetabolismProfile.BASE : metabolism;
        contributions = contributions == null ? List.of() : List.copyOf(contributions);
        diagnostics = diagnostics == null ? List.of() : List.copyOf(diagnostics);
    }

    public List<String> abilityIds() {
        return this.abilities.stream().filter(ResolvedAbility::expressed).map(ResolvedAbility::id).toList();
    }
}
