package com.genecore.foundation.phenotype;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.genecore.foundation.biology.MetabolismProfile;
import com.genecore.foundation.biology.ProteinAmount;
import com.genecore.foundation.core.EnvironmentRequirement;
import com.genecore.foundation.core.ProductionCapability;

/**
 * Immutable, complete result of the unified genetic pipeline:
 * Genotype -> GeneDefinition -> ExpressionResult -> PhenotypeResolver -> this object.
 *
 * <p>Living entities, renderers and the embryo editor preview all consume this same resolved
 * result. It carries expressed/suppressed genes, final attribute effects, status effects,
 * abilities (with executable status), metabolism, production, environment, proteins, adapted
 * appearance and diagnostics.</p>
 */
public record ResolvedPhenotype(int schemaVersion, long resolutionId, String genomeFingerprint,
        int expressionVersion, String speciesId, String growthStage, float growthFactor,
        String combinationId, Set<String> activeGenes, List<String> suppressedGenes,
        List<ResolvedAttributeEffect> attributes, List<ResolvedMobEffect> mobEffects,
        List<ResolvedAbility> resolvedAbilities, List<String> abilities, MetabolismProfile metabolism,
        List<ProductionCapability> productionCapabilities, List<EnvironmentRequirement> environmentNeeds,
        List<ProteinAmount> proteins, ResolvedAppearance appearance, List<ResolvedEffect> customEffects,
        List<PhenotypeDiagnostic> diagnostics) {

    public ResolvedPhenotype {
        schemaVersion = schemaVersion <= 0 ? PhenotypeVersions.PHENOTYPE_SCHEMA : schemaVersion;
        genomeFingerprint = genomeFingerprint == null ? "" : genomeFingerprint;
        speciesId = speciesId == null ? "" : speciesId;
        growthStage = growthStage == null ? "adult" : growthStage;
        combinationId = combinationId == null ? "" : combinationId;
        activeGenes = activeGenes == null || activeGenes.isEmpty()
                ? Set.of() : java.util.Collections.unmodifiableSet(new LinkedHashSet<>(activeGenes));
        suppressedGenes = suppressedGenes == null ? List.of() : List.copyOf(suppressedGenes);
        attributes = attributes == null ? List.of() : List.copyOf(attributes);
        mobEffects = mobEffects == null ? List.of() : List.copyOf(mobEffects);
        resolvedAbilities = resolvedAbilities == null ? List.of() : List.copyOf(resolvedAbilities);
        abilities = abilities == null ? List.of() : List.copyOf(abilities);
        metabolism = metabolism == null ? MetabolismProfile.BASE : metabolism;
        productionCapabilities = productionCapabilities == null ? List.of() : List.copyOf(productionCapabilities);
        environmentNeeds = environmentNeeds == null ? List.of() : List.copyOf(environmentNeeds);
        proteins = proteins == null ? List.of() : List.copyOf(proteins);
        appearance = appearance == null ? AppearanceResolver.resolve(com.genecore.foundation.expression.ExpressionResult.empty(),
                com.genecore.foundation.expression.ExpressionInput.of("", null, "adult", 1.0f)) : appearance;
        customEffects = customEffects == null ? List.of() : List.copyOf(customEffects);
        diagnostics = diagnostics == null ? List.of() : List.copyOf(diagnostics);
    }

    public boolean hasGene(String geneId) {
        return geneId != null && this.activeGenes.contains(geneId);
    }

    public boolean hasSuppressedGene(String geneId) {
        return geneId != null && this.suppressedGenes.contains(geneId);
    }

    /** True when the genotype expresses this ability (execution still requires {@link #isAbilityExecutable}). */
    public boolean hasAbility(String abilityId) {
        return this.resolvedAbilities.stream().anyMatch(a -> a.expressed() && a.id().equals(abilityId));
    }

    public ResolvedAbility ability(String abilityId) {
        for (ResolvedAbility ability : this.resolvedAbilities) {
            if (ability.id().equals(abilityId)) {
                return ability;
            }
        }
        return null;
    }

    public boolean isAbilityExecutable(String abilityId) {
        ResolvedAbility ability = this.ability(abilityId);
        return ability != null && ability.executedByExecutor();
    }

    public ResolvedAttributeEffect attribute(String target) {
        for (ResolvedAttributeEffect effect : this.attributes) {
            if (effect.target().equals(target)) {
                return effect;
            }
        }
        return null;
    }

    public ResolvedMobEffect mobEffect(String target) {
        for (ResolvedMobEffect effect : this.mobEffects) {
            if (effect.target().equals(target)) {
                return effect;
            }
        }
        return null;
    }

    public ProductionCapability primaryProductionCapability() {
        return this.productionCapabilities.isEmpty() ? null : this.productionCapabilities.get(0);
    }

    public boolean hasTrait(String traitId) {
        return this.appearance.hasTrait(traitId);
    }

    public boolean hasAppearanceFlag(String flag) {
        return this.appearance.hasFlag(flag);
    }

    public boolean hasDiagnostic(String code) {
        for (PhenotypeDiagnostic diagnostic : this.diagnostics) {
            if (diagnostic.code().equals(code)) {
                return true;
            }
        }
        return false;
    }
}
