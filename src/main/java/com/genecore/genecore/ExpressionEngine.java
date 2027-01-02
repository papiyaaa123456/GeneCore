package com.genecore.genecore;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.genecore.compat.CombinationEngine;
import com.genecore.compat.GeneCompatibilityRules;
import com.genecore.compat.HybridInheritanceLogic;
import com.genecore.foundation.expression.ExpressionCache;
import com.genecore.foundation.expression.ExpressionInput;
import com.genecore.foundation.expression.ExpressionResult;
import com.genecore.foundation.expression.ExpressionService;
import com.genecore.foundation.phenotype.EffectExecutionContext;
import com.genecore.foundation.phenotype.EffectExecutorRegistry;
import com.genecore.foundation.phenotype.EffectTypeRegistry;
import com.genecore.foundation.phenotype.PhenotypeResolver;
import com.genecore.foundation.phenotype.ResolvedEffect;
import com.genecore.foundation.phenotype.ResolvedPhenotype;
import com.genecore.foundation.runtime.AnimalDataService;
import com.genecore.registry.ModAttachments;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Server-authoritative gene expression runtime adapter.
 *
 * <p>All gameplay effects are read from the immutable {@link ResolvedPhenotype} produced by the
 * unified pipeline; this class no longer inspects gene ids to decide attributes, status effects or
 * production. It only applies the resolved result to the entity and syncs it to clients.</p>
 */
public final class ExpressionEngine {
    public static final float MUTATION_CHANCE = 0.04f;

    private ExpressionEngine() {
    }

    /**
     * Called every server tick for a living entity that has a profile attachment. Expression is
     * recomputed only on real events (forceRefresh / expression version bump); pulses and periodic
     * production consume the already-resolved phenotype.
     */
    public static void tick(LivingEntity entity, GeneticProfile profile) {
        if (entity.level().isClientSide || profile.isEmpty()) {
            return;
        }
        int t = ++profile.tickCounter;
        if (profile.forceRefresh) {
            profile.forceRefresh = false;
            refresh(entity, profile, true);
        }
        if (t % 60 == 30) {
            pulseEffects(entity, profile);
        }
        // Stage 02: event/periodic/state-change/active abilities all run through one dispatcher.
        // Periodic scheduling uses the cached ResolvedPhenotype; no gene list is parsed per tick.
        AbilityExecutionSystem.tick(entity, profile);
    }

    /**
     * Recomputes expression + phenotype, updates active flags, applies attributes/effect cleanup,
     * dispatches custom effect executors and syncs the resolved phenotype to clients.
     */
    public static void refresh(LivingEntity entity, GeneticProfile profile, boolean sync) {
        String oldCombination = profile.combinationId();
        String oldCombinationSource = profile.combinationSource();
        CombinationEngine.refresh(profile, CombinationEngine.SOURCE_LEGACY_LOAD);
        boolean combinationChanged = !oldCombination.equals(profile.combinationId())
                || !oldCombinationSource.equals(profile.combinationSource());

        AnimalDataService.ensureIdentity(entity, profile);
        ExpressionInput input = AnimalDataService.expressionInput(entity, profile);
        ExpressionResult result = ExpressionService.evaluateCached(ExpressionCache.shared(),
                profile.individualId(), input);
        ResolvedPhenotype previous = profile.resolvedPhenotype();
        ResolvedPhenotype phenotype = PhenotypeResolver.resolve(input, result);

        boolean activeChanged = profile.updateActiveStates(phenotype.activeGenes());
        profile.setResolvedPhenotype(phenotype);
        AttributeEffectExecutor.apply(entity, phenotype, previous);
        MobEffectExecutor.removeStale(entity, previous, phenotype);
        PhenotypeRuntime.executeCustomEffectTypes(entity, phenotype);
        AbilityExecutionSystem.onPhenotypeChanged(entity, profile, previous, phenotype);

        boolean phenotypeChanged = previous == null || previous.resolutionId() != phenotype.resolutionId()
                || !previous.equals(phenotype);
        if ((activeChanged || combinationChanged || phenotypeChanged) && sync) {
            entity.syncData(ModAttachments.GENETIC_PROFILE.get());
        }
        profile.forceRefresh = false;
    }

    private static void pulseEffects(LivingEntity entity, GeneticProfile profile) {
        MobEffectExecutor.pulse(entity, PhenotypeRuntime.of(entity, profile));
    }

    /** Creates the genetic profile of a child from two parents (50% per parental allele, compatibility filtering and fixed mutation risk). */
    public static GeneticProfile inherit(GeneticProfile parentA, GeneticProfile parentB, LivingEntity child) {
        String species = BuiltInRegistries.ENTITY_TYPE.getKey(child.getType()).toString();
        RandomSource random = child.getRandom();
        HybridInheritanceLogic.Parent a = toParent(parentA);
        HybridInheritanceLogic.Parent b = toParent(parentB);
        HybridInheritanceLogic.Rolls rolls = new HybridInheritanceLogic.Rolls() {
            @Override
            public double nextDouble() {
                return random.nextDouble();
            }

            @Override
            public int nextInt(int bound) {
                return bound <= 0 ? 0 : random.nextInt(bound);
            }
        };
        HybridInheritanceLogic.Outcome outcome = HybridInheritanceLogic.inherit(species, a, b,
                MutationRiskEngine.SOURCE_BREEDING, rolls);
        GeneticProfile result = new GeneticProfile();
        for (String geneId : outcome.genes()) {
            result.addInherited(geneId);
        }
        if (outcome.hasMutation()) {
            result.addMutationCount(1);
            result.recordMutationResult(outcome.mutationGene(), outcome.mutationSource());
        }
        CombinationEngine.apply(result, CombinationEngine.SOURCE_BREEDING);
        return result;
    }

    private static HybridInheritanceLogic.Parent toParent(GeneticProfile profile) {
        if (profile == null || profile.isEmpty()) {
            return new HybridInheritanceLogic.Parent(List.of());
        }
        return HybridInheritanceLogic.Parent.ofGenes(profile.allGeneIds());
    }

    /** Builds a profile for a given species from a list of gene ids (used by embryo items). */
    public static GeneticProfile buildFromGenes(String species, List<String> geneIds) {
        return buildFromGenes(species, geneIds, CombinationEngine.SOURCE_EMBRYO_INCUBATION);
    }

    /** Stage 12 overload allowing the caller to store the real combination discovery source. */
    public static GeneticProfile buildFromGenes(String species, List<String> geneIds,
            String combinationSource) {
        GeneticProfile profile = new GeneticProfile();
        for (String id : geneIds) {
            Gene gene = GeneCatalog.get(id);
            if (gene != null && gene.isCompatibleWith(species)) {
                profile.addInherited(gene.id());
            }
        }
        CombinationEngine.apply(profile, combinationSource);
        return profile;
    }

    public static boolean isActive(LivingEntity entity, String geneId) {
        return entity.hasData(ModAttachments.GENETIC_PROFILE.get())
                && entity.getData(ModAttachments.GENETIC_PROFILE.get()).isActive(geneId);
    }
}
