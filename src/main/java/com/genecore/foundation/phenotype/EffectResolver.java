package com.genecore.foundation.phenotype;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import com.genecore.foundation.biology.MetabolismProfile;
import com.genecore.foundation.core.GeneEffect;
import com.genecore.foundation.gene.GeneDefinition;

/**
 * Resolves declarative effect contributions into typed, immutable final effects. Every effect type
 * goes through its registered {@link EffectTypeSpec} and a combination strategy; there is no
 * per-gene runtime branch and no ambiguous default combination.
 */
public final class EffectResolver {
    private EffectResolver() {
    }

    public static EffectResolution resolve(Collection<GeneDefinition> functionalDefinitions, PhenotypeContext context) {
        PhenotypeContext safeContext = context == null
                ? new PhenotypeContext("", "adult", 1.0f, "", List.of()) : context;
        List<EffectContribution> contributions = new ArrayList<>();
        int sequence = 0;
        if (functionalDefinitions != null) {
            for (GeneDefinition definition : functionalDefinitions) {
                if (definition == null || !definition.changesFunction()) {
                    continue;
                }
                for (GeneEffect effect : definition.effects()) {
                    contributions.add(EffectContribution.fromGeneEffect(definition.id(), effect, ++sequence));
                }
            }
        }
        for (EffectContribution extra : PhenotypeContributors.collect(safeContext)) {
            contributions.add(extra.withSequence(++sequence));
        }
        return resolveContributions(contributions, safeContext);
    }

    public static EffectResolution resolveContributions(List<EffectContribution> rawContributions,
            PhenotypeContext context) {
        PhenotypeContext safeContext = context == null
                ? new PhenotypeContext("", "adult", 1.0f, "", List.of()) : context;
        List<PhenotypeDiagnostic> diagnostics = new ArrayList<>();
        List<EffectContribution> contributions = new ArrayList<>();
        if (rawContributions != null) {
            for (EffectContribution contribution : rawContributions) {
                if (contribution != null) {
                    contributions.add(contribution.scaledForGrowth(safeContext.growthFactor()));
                }
            }
        }
        Map<String, List<EffectContribution>> grouped = new LinkedHashMap<>();
        for (EffectContribution contribution : contributions) {
            String key = contribution.typeId() + "\u0000" + contribution.target();
            if ("attribute".equals(contribution.typeId())) {
                // Additive bonuses and base multipliers must resolve as separate final modifiers;
                // merging them would turn a flat +10 health and a x1.5 multiplier into one wrong value.
                key += "\u0000" + attributeOperation(contribution.target(), contribution.note());
            }
            grouped.computeIfAbsent(key, ignored -> new ArrayList<>()).add(contribution);
        }
        List<ResolvedAttributeEffect> attributes = new ArrayList<>();
        List<ResolvedMobEffect> mobEffects = new ArrayList<>();
        List<ResolvedAbility> abilities = new ArrayList<>();
        List<ResolvedEffect> customEffects = new ArrayList<>();
        float rateDelta = 0.0f;
        float nutrientDelta = 0.0f;
        float energyDelta = 0.0f;
        for (Map.Entry<String, List<EffectContribution>> group : grouped.entrySet()) {
            List<EffectContribution> groupContributions = group.getValue();
            if (groupContributions.isEmpty()) {
                continue;
            }
            String typeId = groupContributions.get(0).typeId();
            String target = groupContributions.get(0).target();
            EffectTypeSpec spec = EffectTypeRegistry.get(typeId);
            if (spec == null) {
                diagnostics.add(new PhenotypeDiagnostic("UNKNOWN_EFFECT_TYPE", typeId + "/" + target,
                        "effect type is not registered; contribution ignored", groupContributions.get(0).sourceGene()));
                continue;
            }
            EffectCombiner combiner = EffectCombinerRegistry.get(spec.combinerId());
            if (combiner == null) {
                diagnostics.add(new PhenotypeDiagnostic("EFFECT_COMBINER_MISSING", spec.combinerId(),
                        "effect combiner is not registered; contribution ignored", typeId));
                continue;
            }
            ResolvedEffect resolved;
            try {
                resolved = combiner.combine(typeId, target, List.copyOf(groupContributions), spec, diagnostics);
            } catch (RuntimeException ex) {
                diagnostics.add(new PhenotypeDiagnostic("EFFECT_COMBINER_ERROR", spec.combinerId(),
                        "combiner failed: " + ex.getClass().getSimpleName() + ": " + ex.getMessage(), typeId));
                continue;
            }
            if (resolved == null || Float.isNaN(resolved.value())) {
                diagnostics.add(new PhenotypeDiagnostic("EFFECT_RESOLUTION_EMPTY", typeId + "/" + target,
                        "combiner produced no usable result", typeId));
                continue;
            }
            switch (typeId) {
                case "attribute" -> {
                    String operation = attributeOperation(target, resolved.note());
                    attributes.add(new ResolvedAttributeEffect(target, operation, resolved.value(), resolved.priority(),
                            resolved.sources(), resolved.note()));
                }
                case "mob_effect" -> {
                    if (safeContext.isJuvenile() && "glowing".equals(target)) {
                        diagnostics.add(new PhenotypeDiagnostic("EFFECT_STAGE_RESTRICTED", "mob_effect/" + target,
                                "glowing pulse starts after the juvenile stage", "stage"));
                        continue;
                    }
                    int amplifier = Math.max(0, Math.min(255, Math.round(resolved.value())));
                    mobEffects.add(new ResolvedMobEffect(target, amplifier, mobEffectDuration(target), resolved.priority(),
                            resolved.sources()));
                }
                case "ability" -> {
                    if (target.isBlank()) {
                        continue;
                    }
                    abilities.add(AbilityRegistry.resolve(target, resolved.sources(), diagnostics));
                }
                case "metabolism" -> {
                    switch (target) {
                        case "rate" -> rateDelta += resolved.value();
                        case "nutrient_demand" -> nutrientDelta += resolved.value();
                        case "energy_demand" -> energyDelta += resolved.value();
                        default -> diagnostics.add(new PhenotypeDiagnostic("METABOLISM_TARGET_UNKNOWN", target,
                                "unknown metabolism target; contribution ignored", "metabolism"));
                    }
                }
                default -> {
                    if (spec.executorId().isEmpty() || !EffectExecutorRegistry.contains(spec.executorId())) {
                        diagnostics.add(new PhenotypeDiagnostic("EFFECT_EXECUTOR_MISSING",
                                spec.executorId().isEmpty() ? typeId : spec.executorId(),
                                "custom effect type has no registered executor", typeId));
                    }
                    customEffects.add(resolved);
                }
            }
        }
        MetabolismProfile metabolism = MetabolismProfile.BASE.plusRate(rateDelta)
                .plusNutrientDemand(nutrientDelta).plusEnergyDemand(energyDelta);
        return new EffectResolution(attributes, mobEffects, abilities, customEffects, metabolism,
                contributions, diagnostics);
    }

    public static String attributeOperation(String target, String note) {
        if (note != null && note.contains("multiplied_base")) {
            return ResolvedAttributeEffect.ADD_MULTIPLIED_BASE;
        }
        if ("movement_speed".equals(target) || "swim_speed".equals(target)) {
            return ResolvedAttributeEffect.ADD_MULTIPLIED_BASE;
        }
        return ResolvedAttributeEffect.ADD_VALUE;
    }

    public static int mobEffectDuration(String target) {
        return switch (target == null ? "" : target) {
            case "regeneration" -> 60;
            default -> 80;
        };
    }

    /** Convenience wrapper returning only distinct expressed ability ids in deterministic order. */
    public static List<String> abilityIds(EffectResolution resolution) {
        if (resolution == null) {
            return List.of();
        }
        LinkedHashSet<String> ids = new LinkedHashSet<>();
        for (ResolvedAbility ability : resolution.abilities()) {
            if (ability.expressed() && !ability.id().isBlank()) {
                ids.add(ability.id());
            }
        }
        return List.copyOf(ids);
    }
}
