package com.genecore.genecore;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import com.genecore.GeneCore;
import com.genecore.api.MechanicOutcome;
import com.genecore.api.MechanicPoint;
import com.genecore.extension.ExtensionHooks;
import com.genecore.foundation.expression.ExpressionInput;
import com.genecore.foundation.expression.ExpressionResult;
import com.genecore.foundation.expression.ExpressionService;
import com.genecore.foundation.animal.GrowthStageId;
import com.genecore.foundation.phenotype.EffectExecutionContext;
import com.genecore.foundation.phenotype.EffectExecutor;
import com.genecore.foundation.phenotype.EffectExecutorRegistry;
import com.genecore.foundation.phenotype.EffectTypeRegistry;
import com.genecore.foundation.phenotype.EffectTypeSpec;
import com.genecore.foundation.phenotype.PhenotypeResolver;
import com.genecore.foundation.phenotype.PhenotypeVersions;
import com.genecore.foundation.phenotype.ResolvedAbility;
import com.genecore.foundation.phenotype.ResolvedEffect;
import com.genecore.foundation.phenotype.ResolvedPhenotype;
import com.genecore.foundation.phenotype.EffectCombineRule;
import com.genecore.foundation.runtime.AnimalDataService;
import com.genecore.registry.ModAttachments;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.LivingEntity;

/**
 * Runtime bridge to resolved phenotypes. Entities and renderers read the server-resolved phenotype
 * attached to the profile; if a client-side preview profile has not received one yet, the same
 * pure read-only resolver derives a deterministic fallback (never mutating the real entity data).
 */
public final class PhenotypeRuntime {
    private PhenotypeRuntime() {
    }

    public static ResolvedPhenotype of(LivingEntity entity, GeneticProfile profile) {
        if (profile == null) {
            return empty(entity);
        }
        ExpressionInput input = AnimalDataService.expressionInput(entity, profile);
        ResolvedPhenotype existing = profile.resolvedPhenotype();
        if (isCurrent(existing, input)) {
            return existing;
        }
        ExpressionResult expression = ExpressionService.evaluate(input);
        ResolvedPhenotype resolved = PhenotypeResolver.resolve(input, expression);
        profile.setResolvedPhenotype(resolved);
        return resolved;
    }

    /**
     * A cached phenotype is reusable only when it still describes the current genotype and
     * context. Genome edits, growth changes, combination changes or species changes may happen
     * between two {@code ExpressionEngine.refresh()} calls; stale results must never be served
     * just because the slot is non-null.
     */
    public static boolean isCurrent(ResolvedPhenotype cached, ExpressionInput currentInput) {
        if (cached == null || currentInput == null || currentInput.genome() == null) {
            return false;
        }
        if (cached.schemaVersion() != PhenotypeVersions.PHENOTYPE_SCHEMA) {
            return false;
        }
        if (cached.expressionVersion() != currentInput.expressionVersion()) {
            return false;
        }
        if (!safe(cached.speciesId()).equals(safe(currentInput.speciesId()))) {
            return false;
        }
        if (!GrowthStageId.normalize(cached.growthStage())
                .equals(GrowthStageId.normalize(currentInput.growthStage()))) {
            return false;
        }
        float cachedFactor = cached.growthFactor();
        float currentFactor = currentInput.growthFactor();
        if (!Float.isFinite(cachedFactor) || !Float.isFinite(currentFactor)
                || Math.abs(cachedFactor - currentFactor) > 1e-4f) {
            return false;
        }
        if (!safe(cached.combinationId()).equals(safe(currentInput.combinationId()))) {
            return false;
        }
        return safe(cached.genomeFingerprint()).equals(currentInput.genome().fingerprint());
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }

    public static ResolvedPhenotype of(LivingEntity entity) {
        if (entity == null || !entity.hasData(ModAttachments.GENETIC_PROFILE.get())) {
            return empty(entity);
        }
        return of(entity, entity.getData(ModAttachments.GENETIC_PROFILE.get()));
    }

    public static String speciesId(LivingEntity entity) {
        if (entity == null) {
            return "";
        }
        net.minecraft.resources.ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        return key == null ? "" : com.genecore.foundation.adaptation.CreatureAdaptationService
                .runtimeSpeciesId(key.toString());
    }

    private static ResolvedPhenotype empty(LivingEntity entity) {
        ExpressionInput input = ExpressionInput.of(speciesId(entity), null, "adult", 1.0f);
        return PhenotypeResolver.resolve(input, ExpressionService.evaluate(input));
    }

    /** Unified ability execution entry: expressed + wired executor + optional ABILITY_EXECUTION hook. */
    public static boolean canExecute(LivingEntity entity, GeneticProfile profile, String abilityId) {
        if (profile == null) {
            return false;
        }
        if (!com.genecore.foundation.adaptation.CreatureAdaptationService
                .abilitySupport(speciesId(entity), abilityId).compatible()) {
            return false;
        }
        ResolvedPhenotype phenotype = of(entity, profile);
        if (!phenotype.isAbilityExecutable(abilityId)) {
            return false;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("species", speciesId(entity));
        data.put("ability", abilityId);
        data.put("executable", true);
        MechanicOutcome outcome = ExtensionHooks.mechanicLazy(MechanicPoint.ABILITY_EXECUTION, abilityId, data,
                () -> phenotype.isAbilityExecutable(abilityId));
        if (outcome.failed() || outcome.cancelled()) {
            return false;
        }
        return !(outcome.value() instanceof Boolean replaced) || replaced;
    }

    /**
     * Executes only addon-defined custom effect types. The unified ability entries are executed by
     * {@code AbilityExecutionSystem} on the exact same {@link ResolvedPhenotype}, so neither path
     * double-runs an ability.
     */
    public static int executeCustomEffectTypes(Object platformContext, ResolvedPhenotype phenotype) {
        if (phenotype == null) {
            return 0;
        }
        int dispatched = 0;
        Map<String, Object> baseData = new LinkedHashMap<>();
        baseData.put("phenotype", phenotype);
        for (ResolvedEffect effect : phenotype.customEffects()) {
            EffectTypeSpec spec = EffectTypeRegistry.get(effect.typeId());
            if (spec == null) {
                continue;
            }
            EffectExecutor executor = EffectExecutorRegistry.get(spec.executorId());
            if (executor == null) {
                continue;
            }
            Map<String, Object> data = new LinkedHashMap<>(baseData);
            data.put("effect", effect);
            data.put("target", effect.target());
            data.put("value", effect.value());
            try {
                executor.execute(new EffectExecutionContext(platformContext, data), effect);
                dispatched++;
            } catch (RuntimeException ex) {
                GeneCore.LOGGER.error("Custom effect executor {} failed for {}", spec.executorId(), effect.typeId(), ex);
            }
        }
        return dispatched;
    }

    /**
     * Legacy aggregate helper retained for API 1.x and direct Stage 01 tests: dispatches custom
     * effects and any resolved abilities whose executor lives in {@link EffectExecutorRegistry}.
     * The live game path uses {@link #executeCustomEffectTypes} plus AbilityExecutionSystem so an
     * ability is never executed twice.
     */
    public static int executeCustomEffects(Object platformContext, ResolvedPhenotype phenotype) {
        if (phenotype == null) {
            return 0;
        }
        int dispatched = executeCustomEffectTypes(platformContext, phenotype);
        Map<String, Object> baseData = new LinkedHashMap<>();
        baseData.put("phenotype", phenotype);
        for (ResolvedAbility ability : phenotype.resolvedAbilities()) {
            if (!ability.executedByExecutor()) {
                continue;
            }
            EffectExecutor executor = EffectExecutorRegistry.get(ability.executorId());
            if (executor == null) {
                continue;
            }
            ResolvedEffect synthetic = new ResolvedEffect("ability", ability.id(), 1.0f,
                    EffectCombineRule.UNIQUE, 0, ability.sources(), ability.executorId());
            Map<String, Object> data = new LinkedHashMap<>(baseData);
            data.put("ability", ability.id());
            data.put("effect", synthetic);
            try {
                executor.execute(new EffectExecutionContext(platformContext, data), synthetic);
                dispatched++;
            } catch (RuntimeException ex) {
                GeneCore.LOGGER.error("Ability executor {} failed for {}", ability.executorId(), ability.id(), ex);
            }
        }
        return dispatched;
    }

    /** Convenience for entity event handlers. */
    public static boolean canExecute(LivingEntity entity, String abilityId) {
        if (entity == null || !entity.hasData(ModAttachments.GENETIC_PROFILE.get())) {
            return false;
        }
        return canExecute(entity, entity.getData(ModAttachments.GENETIC_PROFILE.get()), abilityId);
    }
}
