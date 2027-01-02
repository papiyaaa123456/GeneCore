package com.genecore.foundation.phenotype;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import com.genecore.api.MechanicOutcome;
import com.genecore.api.MechanicPoint;
import com.genecore.extension.ExtensionHooks;
import com.genecore.extension.OverrideRegistry;
import com.genecore.foundation.expression.ExpressionInput;
import com.genecore.foundation.expression.ExpressionResult;
import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.gene.GeneRegistry;

/**
 * Single phenotype resolution pipeline shared by living entities, renderers and the embryo editor
 * preview. Uses layered caches: effect configuration changes never rebuild appearance entries and
 * appearance/adapter changes never rebuild effect entries; a final phenotype cache reuses the
 * immutable resolved object on exact hits.
 */
public final class PhenotypeResolver {
    private static final AtomicLong RESOLUTION_SEQUENCE = new AtomicLong();
    private static final AtomicLong EFFECT_LAYER_RESOLUTIONS = new AtomicLong();
    private static final AtomicLong APPEARANCE_LAYER_RESOLUTIONS = new AtomicLong();

    private PhenotypeResolver() {
    }

    public static long resolutionCount() {
        return RESOLUTION_SEQUENCE.get();
    }

    /** Number of times the effect layer actually recomputed after a layer-cache miss. */
    public static long effectLayerResolutionCount() {
        return EFFECT_LAYER_RESOLUTIONS.get();
    }

    /** Number of times the appearance layer actually recomputed after a layer-cache miss. */
    public static long appearanceLayerResolutionCount() {
        return APPEARANCE_LAYER_RESOLUTIONS.get();
    }

    public static ResolvedPhenotype resolve(ExpressionInput input, ExpressionResult expression) {
        PhenotypeCache cache = PhenotypeCache.shared();
        return resolve(cache, input, expression);
    }

    public static ResolvedPhenotype resolve(PhenotypeCache cache, ExpressionInput input, ExpressionResult expression) {
        ExpressionInput safeInput = input == null ? ExpressionInput.of("", null, "adult", 1.0f) : input;
        ExpressionResult safeExpression = expression == null ? ExpressionResult.empty() : expression;
        String activeFingerprint = String.join(",", safeExpression.activeGenes());
        long geneVersion = GeneRegistry.version();
        long effectVersion = EffectTypeRegistry.version();
        long combinerVersion = EffectCombinerRegistry.version();
        long contributorVersion = PhenotypeContributors.version();
        long abilityVersion = AbilityRegistry.version() * 31L
                + com.genecore.foundation.ability.AbilityExecutionRegistry.version() * 17L
                + com.genecore.foundation.ability.SpeciesAbilityAdapterRegistry.version();
        long traitVersion = AppearanceTraitRegistry.version();
        long adapterVersion = AppearanceAdapterRegistry.version();
        long mechanicVersion = OverrideRegistry.mechanicVersion() * 31L
                + com.genecore.foundation.extension.ExtensionRegistry.version();
        PhenotypeCache.PhenotypeKey phenotypeKey = new PhenotypeCache.PhenotypeKey(
                safeExpression.inputFingerprint(), activeFingerprint, safeInput.expressionVersion(),
                safeInput.speciesId(), safeInput.growthStage(), safeInput.growthFactor(), safeInput.combinationId(),
                geneVersion, effectVersion, combinerVersion, contributorVersion, abilityVersion,
                traitVersion, adapterVersion, mechanicVersion, PhenotypeVersions.PHENOTYPE_SCHEMA);
        ResolvedPhenotype cached = cache.getPhenotype(phenotypeKey);
        if (cached != null) {
            return cached;
        }
        PhenotypeCache.EffectKey effectKey = new PhenotypeCache.EffectKey(activeFingerprint,
                safeInput.speciesId(), safeInput.growthStage(), safeInput.growthFactor(), safeInput.combinationId(),
                safeInput.expressionVersion(), geneVersion, effectVersion, combinerVersion, contributorVersion,
                abilityVersion, mechanicVersion);
        EffectResolution resolution = cache.getEffect(effectKey);
        if (resolution == null) {
            resolution = computeEffectResolution(safeInput, safeExpression);
            EFFECT_LAYER_RESOLUTIONS.incrementAndGet();
            cache.putEffect(effectKey, resolution);
        }
        PhenotypeCache.AppearanceKey appearanceKey = new PhenotypeCache.AppearanceKey(safeInput.speciesId(),
                safeInput.growthStage(), safeInput.growthFactor(), safeExpression.appearance().orderedTraits(),
                traitVersion, adapterVersion, mechanicVersion);
        ResolvedAppearance appearance = cache.getAppearance(appearanceKey);
        if (appearance == null) {
            appearance = computeAppearanceResolution(safeInput, safeExpression);
            APPEARANCE_LAYER_RESOLUTIONS.incrementAndGet();
            cache.putAppearance(appearanceKey, appearance);
        }
        List<PhenotypeDiagnostic> diagnostics = new ArrayList<>();
        diagnostics.addAll(resolution.diagnostics());
        diagnostics.addAll(appearance.diagnostics());
        ResolvedPhenotype base = new ResolvedPhenotype(PhenotypeVersions.PHENOTYPE_SCHEMA,
                RESOLUTION_SEQUENCE.incrementAndGet(), safeExpression.inputFingerprint(),
                safeExpression.expressionVersion(), safeInput.speciesId(), safeInput.growthStage(),
                safeInput.growthFactor(), safeInput.combinationId(), safeExpression.activeGenes(),
                safeExpression.suppressedGenes(), resolution.attributes(), resolution.mobEffects(),
                resolution.abilities(), EffectResolver.abilityIds(resolution), resolution.metabolism(),
                safeExpression.productionCapabilities(), safeExpression.environmentNeeds(),
                safeExpression.proteins(), appearance, resolution.customEffects(), diagnostics);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("species", safeInput.speciesId());
        data.put("input", safeInput);
        data.put("expression", safeExpression);
        data.put("resolution", resolution);
        data.put("appearance", appearance);
        MechanicOutcome outcome = ExtensionHooks.mechanic(MechanicPoint.PHENOTYPE_RESOLUTION,
                safeInput.speciesId(), data, base);
        ResolvedPhenotype finalResult = base;
        if (outcome.cancelled()) {
            finalResult = new ResolvedPhenotype(PhenotypeVersions.PHENOTYPE_SCHEMA, base.resolutionId(),
                    base.genomeFingerprint(), base.expressionVersion(), base.speciesId(), base.growthStage(),
                    base.growthFactor(), base.combinationId(), java.util.Set.of(), List.of(), List.of(), List.of(),
                    List.of(), List.of(), com.genecore.foundation.biology.MetabolismProfile.BASE, List.of(),
                    List.of(), List.of(), AppearanceResolver.resolve(ExpressionResult.empty(), safeInput), List.of(),
                    List.of(new PhenotypeDiagnostic("MECHANIC_CANCELLED", "phenotype",
                            "default phenotype resolution was cancelled by an extension hook", "extension")));
        } else if (outcome.value() instanceof ResolvedPhenotype replaced) {
            finalResult = replaced;
        }
        cache.putPhenotype(phenotypeKey, finalResult);
        return finalResult;
    }

    private static EffectResolution computeEffectResolution(ExpressionInput input, ExpressionResult expression) {
        List<GeneDefinition> functional = new ArrayList<>();
        for (String geneId : expression.activeGenes()) {
            GeneDefinition definition = GeneRegistry.get(geneId);
            if (definition != null && definition.changesFunction()) {
                functional.add(definition);
            }
        }
        PhenotypeContext context = new PhenotypeContext(input.speciesId(), input.growthStage(),
                input.growthFactor(), input.combinationId(), List.copyOf(expression.activeGenes()));
        EffectResolution base = EffectResolver.resolve(functional, context);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("species", input.speciesId());
        data.put("input", input);
        data.put("expression", expression);
        data.put("context", context);
        MechanicOutcome outcome = ExtensionHooks.mechanic(MechanicPoint.EFFECT_RESOLUTION,
                input.speciesId(), data, base);
        if (outcome.cancelled()) {
            return new EffectResolution(List.of(), List.of(), List.of(), List.of(),
                    com.genecore.foundation.biology.MetabolismProfile.BASE, List.of(),
                    List.of(new PhenotypeDiagnostic("MECHANIC_CANCELLED", "effects",
                            "default effect resolution was cancelled by an extension hook", "extension")));
        }
        return outcome.value() instanceof EffectResolution replaced ? replaced : base;
    }

    private static ResolvedAppearance computeAppearanceResolution(ExpressionInput input, ExpressionResult expression) {
        ResolvedAppearance base = AppearanceResolver.resolve(expression, input);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("species", input.speciesId());
        data.put("input", input);
        data.put("expression", expression);
        MechanicOutcome outcome = ExtensionHooks.mechanic(MechanicPoint.APPEARANCE_RESOLUTION,
                input.speciesId(), data, base);
        if (outcome.cancelled()) {
            ResolvedAppearance stripped = AppearanceResolver.resolve(ExpressionResult.empty(), input);
            List<PhenotypeDiagnostic> diagnostics = new ArrayList<>(stripped.diagnostics());
            diagnostics.add(new PhenotypeDiagnostic("MECHANIC_CANCELLED", "appearance",
                    "default appearance resolution was cancelled by an extension hook", "extension"));
            return new ResolvedAppearance(stripped.schemaVersion(), stripped.speciesId(), stripped.adapterId(),
                    stripped.adapterVersion(), stripped.expressedTraits(), stripped.suppressedTraits(),
                    stripped.capabilities(), stripped.flags(), stripped.layers(), stripped.primaryColor(),
                    stripped.accentColor(), stripped.glowColor(), stripped.bodyScale(), stripped.scaleX(),
                    stripped.scaleY(), stripped.scaleZ(), diagnostics);
        }
        return outcome.value() instanceof ResolvedAppearance replaced ? replaced : base;
    }

    public static void clearCache() {
        PhenotypeCache.shared().clear();
    }
}
