package com.genecore.foundation.expression;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import com.genecore.api.MechanicOutcome;
import com.genecore.api.MechanicPoint;
import com.genecore.extension.ExtensionHooks;
import com.genecore.foundation.biology.MetabolismProfile;
import com.genecore.foundation.biology.ProteinAmount;
import com.genecore.foundation.biology.ProteinRegistry;
import com.genecore.foundation.biology.RnaTranscriptionService;
import com.genecore.foundation.core.EnvironmentRequirement;
import com.genecore.foundation.core.FoundationVersion;
import com.genecore.foundation.core.GeneEffect;
import com.genecore.foundation.core.ProductionCapability;
import com.genecore.foundation.gene.GeneAllele;
import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.gene.GeneRegistry;
import com.genecore.foundation.gene.Genome;
import com.genecore.foundation.phenotype.EffectResolution;
import com.genecore.foundation.phenotype.EffectResolver;
import com.genecore.foundation.phenotype.PhenotypeContext;

/**
 * The single unified gene expression service.
 *
 * <p>Pipeline: genome -> deterministic expression decision (all carried alleles express in genome
 * order unless suppressed by a conflicting active gene) -> temporary RNA transcription ->
 * functional protein translation -> abilities / appearance / production capabilities /
 * environment needs / metabolism.</p>
 *
 * <p>Server-authoritative: the runtime adapter calls this on the logical server and syncs only the
 * resulting active flags (through the existing profile attachment). Results are cached by
 * {@link ExpressionCacheKey}; a genome, combination, growth stage or expression version change
 * yields a different key, so no explicit invalidation pass is required (and
 * {@link ExpressionCache#invalidateOwner(String)} is available for eager cleanup).</p>
 */
public final class ExpressionService {
    private static final AtomicLong EVALUATION_SEQUENCE = new AtomicLong();

    private ExpressionService() {
    }

    /** Number of expression evaluations actually computed (cache hits do not increment it). */
    public static long evaluationCount() {
        return EVALUATION_SEQUENCE.get();
    }

    /**
     * Evaluates the expression of an input without caching. Never returns null.
     *
     * <p>Expression is deterministic: every registered allele expresses, in genome order, unless a
     * previously expressed allele conflicts with it.</p>
     */
    public static ExpressionResult evaluate(ExpressionInput input) {
        Objects.requireNonNull(input, "input");
        // Touch the registry so the built-in fixed gene library is bootstrapped on first use.
        GeneRegistry.size();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("species", input.speciesId());
        data.put("stage", input.growthStage());
        final ExpressionResult[] cached = new ExpressionResult[1];
        java.util.function.Supplier<ExpressionResult> original = () -> {
            if (cached[0] == null) {
                cached[0] = computeDefault(input);
            }
            return cached[0];
        };
        MechanicOutcome outcome = ExtensionHooks.mechanicLazy(MechanicPoint.GENE_EXPRESSION, input.speciesId(), data,
                () -> original.get());
        if (outcome.failed() || outcome.cancelled()) {
            return buildResult(input, Set.of(), List.of(), Set.of());
        }
        return outcome.value() instanceof ExpressionResult replaced ? replaced : original.get();
    }

    private static ExpressionResult computeDefault(ExpressionInput input) {
        Genome genome = input.genome();
        Set<String> active = new LinkedHashSet<>();
        List<GeneAllele> activeAlleles = new ArrayList<>();
        Set<String> suppressed = new LinkedHashSet<>();
        for (GeneAllele allele : genome.alleles()) {
            GeneDefinition definition = GeneRegistry.get(allele.geneId());
            if (definition == null) {
                continue;
            }
            if (conflictsWithActive(definition, active)) {
                suppressed.add(definition.id());
                continue;
            }
            if (active.add(definition.id())) {
                activeAlleles.add(allele);
            }
        }
        return buildResult(input, active, activeAlleles, suppressed);
    }

    /**
     * Cached evaluation: returns the cached result when the key was already computed, otherwise
     * computes, stores and returns a fresh result.
     */
    public static ExpressionResult evaluateCached(ExpressionCache cache, ExpressionCacheKey key,
            ExpressionInput input) {
        Objects.requireNonNull(cache, "cache");
        Objects.requireNonNull(key, "key");
        ExpressionResult cached = cache.get(key);
        if (cached != null) {
            return cached;
        }
        ExpressionResult fresh = evaluate(input);
        cache.put(key, fresh);
        return fresh;
    }

    /** Convenience overload that derives the cache key from the input and owner id. */
    public static ExpressionResult evaluateCached(ExpressionCache cache, String ownerId, ExpressionInput input) {
        return evaluateCached(cache, ExpressionCacheKey.of(ownerId, input), input);
    }

    private static boolean conflictsWithActive(GeneDefinition gene, Set<String> activeIds) {
        for (String activeId : activeIds) {
            if (gene.conflictsWith(activeId)) {
                return true;
            }
            GeneDefinition activeDefinition = GeneRegistry.get(activeId);
            if (activeDefinition != null && activeDefinition.conflictsWith(gene.id())) {
                return true;
            }
        }
        return false;
    }

    private static ExpressionResult buildResult(ExpressionInput input, Set<String> active,
            List<GeneAllele> activeAlleles, Set<String> suppressed) {
        Set<String> traits = new LinkedHashSet<>();
        List<ProductionCapability> capabilities = new ArrayList<>();
        List<EnvironmentRequirement> environment = new ArrayList<>();
        Set<String> environmentIds = new HashSet<>();
        List<String> functionalGeneIds = new ArrayList<>();
        List<GeneDefinition> functionalDefinitions = new ArrayList<>();

        for (GeneAllele allele : activeAlleles) {
            GeneDefinition definition = GeneRegistry.get(allele.geneId());
            if (definition == null) {
                continue;
            }
            if (definition.changesAppearance()) {
                traits.addAll(definition.appearanceTraits());
            }
            if (!definition.changesFunction()) {
                // Appearance-only genes never enter the functional pipeline (effects, metabolism,
                // production, environment, in-vivo RNA/protein translation).
                continue;
            }
            functionalDefinitions.add(definition);
            for (ProductionCapability capability : definition.productionCapabilities()) {
                capabilities.add(capability);
            }
            for (EnvironmentRequirement requirement : definition.environmentNeeds()) {
                if (environmentIds.add(requirement.id())) {
                    environment.add(requirement);
                }
            }
            functionalGeneIds.add(definition.id());
        }

        // Unified effect resolution: abilities and metabolism come from the same contribution
        // resolver that PhenotypeResolver uses for attributes, status effects and custom effects.
        PhenotypeContext context = new PhenotypeContext(input.speciesId(), input.growthStage(),
                input.growthFactor(), input.combinationId(), List.copyOf(active));
        EffectResolution effectResolution = EffectResolver.resolve(functionalDefinitions, context);
        List<String> abilities = EffectResolver.abilityIds(effectResolution);
        MetabolismProfile metabolism = effectResolution.metabolism();

        // Stage 21 in-vivo central dogma pass: active functional DNA genes -> temporary RNA payloads
        // -> functional proteins -> RNA released. Appearance-only genes are skipped above.
        RnaTranscriptionService.Result transcription =
                RnaTranscriptionService.transcribeGenes(functionalGeneIds, 0L, 20, 64);
        List<ProteinAmount> proteins = transcription.ok()
                ? ProteinRegistry.translateInternalRna(transcription.rna()) : List.<ProteinAmount>of();

        long evaluationId = EVALUATION_SEQUENCE.incrementAndGet();
        return new ExpressionResult(
                FoundationVersion.EXPRESSION_SCHEMA,
                evaluationId,
                input.expressionVersion(),
                input.genome().fingerprint(),
                Collections.unmodifiableSet(active),
                abilities,
                AppearanceProfile.of(traits),
                capabilities,
                environment,
                metabolism,
                proteins,
                new ArrayList<>(suppressed));
    }

    private static MetabolismProfile applyMetabolism(MetabolismProfile base, GeneEffect effect) {
        return switch (effect.target()) {
            case "rate" -> base.plusRate(effect.amount());
            case "nutrient_demand" -> base.plusNutrientDemand(effect.amount());
            case "energy_demand" -> base.plusEnergyDemand(effect.amount());
            default -> base;
        };
    }
}
