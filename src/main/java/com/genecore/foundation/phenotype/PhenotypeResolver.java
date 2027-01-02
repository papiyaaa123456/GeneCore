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
        long creatureVersion = com.genecore.foundation.adaptation.CreatureAdapterRegistry.version() * 37L
                + com.genecore.foundation.adaptation.CreatureSpeciesRegistry.version() * 41L
                + com.genecore.foundation.adaptation.CreatureCapabilityRegistry.version() * 43L;
        long abilityVersion = AbilityRegistry.version() * 31L
                + com.genecore.foundation.ability.AbilityExecutionRegistry.version() * 17L
                + com.genecore.foundation.ability.SpeciesAbilityAdapterRegistry.version()
                + creatureVersion;
        long traitVersion = AppearanceTraitRegistry.version();
        long adapterVersion = AppearanceAdapterRegistry.version() + creatureVersion;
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
        PhenotypeCache.AppearanceKey appearanceKey = new PhenotypeCache.AppearanceKey(safeInput.speciesId(),
                safeInput.growthStage(), safeInput.growthFactor(), safeExpression.appearance().orderedTraits(),
                traitVersion, adapterVersion, mechanicVersion);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("species", safeInput.speciesId());
        data.put("input", safeInput);
        data.put("expression", safeExpression);
        final ResolvedPhenotype[] baseHolder = new ResolvedPhenotype[1];
        java.util.function.Supplier<ResolvedPhenotype> original = () -> {
            if (baseHolder[0] != null) {
                return baseHolder[0];
            }
            EffectResolution resolution = cache.getEffect(effectKey);
            if (resolution == null) {
                resolution = computeEffectResolution(safeInput, safeExpression);
                EFFECT_LAYER_RESOLUTIONS.incrementAndGet();
                cache.putEffect(effectKey, resolution);
            }
            ResolvedAppearance appearance = cache.getAppearance(appearanceKey);
            if (appearance == null) {
                appearance = computeAppearanceResolution(safeInput, safeExpression);
                APPEARANCE_LAYER_RESOLUTIONS.incrementAndGet();
                cache.putAppearance(appearanceKey, appearance);
            }
            List<PhenotypeDiagnostic> diagnostics = new ArrayList<>();
            diagnostics.addAll(resolution.diagnostics());
            diagnostics.addAll(appearance.diagnostics());
            baseHolder[0] = new ResolvedPhenotype(PhenotypeVersions.PHENOTYPE_SCHEMA,
                    RESOLUTION_SEQUENCE.incrementAndGet(), safeExpression.inputFingerprint(),
                    safeExpression.expressionVersion(), safeInput.speciesId(), safeInput.growthStage(),
                    safeInput.growthFactor(), safeInput.combinationId(), safeExpression.activeGenes(),
                    safeExpression.suppressedGenes(), resolution.attributes(), resolution.mobEffects(),
                    resolution.abilities(), EffectResolver.abilityIds(resolution), resolution.metabolism(),
                    safeExpression.productionCapabilities(), safeExpression.environmentNeeds(),
                    safeExpression.proteins(), appearance, resolution.customEffects(), diagnostics);
            return baseHolder[0];
        };
        MechanicOutcome outcome = ExtensionHooks.mechanicLazy(MechanicPoint.PHENOTYPE_RESOLUTION,
                safeInput.speciesId(), data, () -> original.get());
        ResolvedPhenotype finalResult;
        if (outcome.failed()) {
            finalResult = neutralPhenotype(safeInput, safeExpression, RESOLUTION_SEQUENCE.incrementAndGet(),
                    safeExpression.inputFingerprint(), safeExpression.expressionVersion(), "MECHANIC_FAILED",
                    "default phenotype resolution failed under FAIL_CLOSED");
        } else if (outcome.cancelled()) {
            ResolvedPhenotype base = original.get();
            finalResult = neutralPhenotype(safeInput, safeExpression, base.resolutionId(),
                    base.genomeFingerprint(), base.expressionVersion(), "MECHANIC_CANCELLED",
                    "default phenotype resolution was cancelled by an extension hook");
        } else if (outcome.value() instanceof ResolvedPhenotype replaced) {
            finalResult = replaced;
        } else {
            finalResult = original.get();
        }
        cache.putPhenotype(phenotypeKey, finalResult);
        return finalResult;
    }

    private static ResolvedPhenotype neutralPhenotype(ExpressionInput safeInput, ExpressionResult safeExpression,
            long resolutionId, String genomeFingerprint, int expressionVersion, String diagnosticCode,
            String message) {
        return new ResolvedPhenotype(PhenotypeVersions.PHENOTYPE_SCHEMA, resolutionId,
                genomeFingerprint, expressionVersion, safeInput.speciesId(), safeInput.growthStage(),
                safeInput.growthFactor(), safeInput.combinationId(), java.util.Set.of(), List.of(), List.of(),
                List.of(), List.of(), List.of(), com.genecore.foundation.biology.MetabolismProfile.BASE, List.of(),
                List.of(), List.of(), AppearanceResolver.resolve(ExpressionResult.empty(), safeInput), List.of(),
                List.of(new PhenotypeDiagnostic(diagnosticCode, "phenotype", message, "extension")));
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
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("species", input.speciesId());
        data.put("input", input);
        data.put("expression", expression);
        data.put("context", context);
        final EffectResolution[] holder = new EffectResolution[1];
        java.util.function.Supplier<EffectResolution> original = () -> {
            if (holder[0] == null) {
                holder[0] = EffectResolver.resolve(functional, context);
            }
            return holder[0];
        };
        MechanicOutcome outcome = ExtensionHooks.mechanicLazy(MechanicPoint.EFFECT_RESOLUTION,
                input.speciesId(), data, () -> original.get());
        if (outcome.failed()) {
            return emptyEffectResolution("MECHANIC_FAILED",
                    "default effect resolution failed under FAIL_CLOSED");
        }
        if (outcome.cancelled()) {
            return emptyEffectResolution("MECHANIC_CANCELLED",
                    "default effect resolution was cancelled by an extension hook");
        }
        return outcome.value() instanceof EffectResolution replaced ? replaced : original.get();
    }

    private static EffectResolution emptyEffectResolution(String diagnosticCode, String message) {
        return new EffectResolution(List.of(), List.of(), List.of(), List.of(),
                com.genecore.foundation.biology.MetabolismProfile.BASE, List.of(),
                List.of(new PhenotypeDiagnostic(diagnosticCode, "effects", message, "extension")));
    }

    private static ResolvedAppearance computeAppearanceResolution(ExpressionInput input, ExpressionResult expression) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("species", input.speciesId());
        data.put("input", input);
        data.put("expression", expression);
        final ResolvedAppearance[] holder = new ResolvedAppearance[1];
        java.util.function.Supplier<ResolvedAppearance> original = () -> {
            if (holder[0] == null) {
                holder[0] = AppearanceResolver.resolve(expression, input);
            }
            return holder[0];
        };
        MechanicOutcome outcome = ExtensionHooks.mechanicLazy(MechanicPoint.APPEARANCE_RESOLUTION,
                input.speciesId(), data, () -> original.get());
        if (outcome.failed()) {
            return strippedAppearance(input, "MECHANIC_FAILED",
                    "default appearance resolution failed under FAIL_CLOSED");
        }
        if (outcome.cancelled()) {
            return strippedAppearance(input, "MECHANIC_CANCELLED",
                    "default appearance resolution was cancelled by an extension hook");
        }
        return outcome.value() instanceof ResolvedAppearance replaced ? replaced : original.get();
    }

    private static ResolvedAppearance strippedAppearance(ExpressionInput input, String diagnosticCode,
            String message) {
        ResolvedAppearance stripped = AppearanceResolver.resolve(ExpressionResult.empty(), input);
        List<PhenotypeDiagnostic> diagnostics = new ArrayList<>(stripped.diagnostics());
        diagnostics.add(new PhenotypeDiagnostic(diagnosticCode, "appearance", message, "extension"));
        return new ResolvedAppearance(stripped.schemaVersion(), stripped.speciesId(), stripped.adapterId(),
                stripped.adapterVersion(), stripped.expressedTraits(), stripped.suppressedTraits(),
                stripped.capabilities(), stripped.flags(), stripped.layers(), stripped.primaryColor(),
                stripped.accentColor(), stripped.glowColor(), stripped.bodyScale(), stripped.scaleX(),
                stripped.scaleY(), stripped.scaleZ(), diagnostics);
    }

    public static void clearCache() {
        PhenotypeCache.shared().clear();
    }
}
