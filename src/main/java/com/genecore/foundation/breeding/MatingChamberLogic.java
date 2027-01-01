package com.genecore.foundation.breeding;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.genecore.foundation.animal.AnimalData;
import com.genecore.foundation.animal.GrowthStageId;
import com.genecore.foundation.core.FoundationVersion;
import com.genecore.foundation.core.ProductionState;
import com.genecore.foundation.mutation.MutationRandom;
import com.genecore.foundation.mutation.MutationSource;

/**
 * Mating chamber cycle logic. Conditions are checked every tick: both parents present, same
 * species, adult, off cooldown, at least one food unit and free
 * offspring output space. A cycle takes {@link BreedingRules#CHAMBER_CYCLE_TICKS} ticks; on
 * completion one offspring is created by {@link GenomeInheritance} (so genes are inherited and a
 * breeding mutation roll can trigger) and the parents start their cooldown. The chamber never
 * duplicates parents: parents stay in the state until explicitly removed, and offspring are only
 * created when there is room in the bounded output queue.
 */
public final class MatingChamberLogic {
    @FunctionalInterface
    public interface IdSupplier {
        String nextId();
    }

    public record TickResult(MatingChamberState state, BreedingStatus status, boolean produced,
            AnimalData offspring, boolean mutated) {
        public TickResult {
            status = status == null ? BreedingStatus.READY : status;
        }
    }

    private MatingChamberLogic() {
    }

    /** Evaluates all breeding conditions (including chamber-only food/cooldown/output checks). */
    public static BreedingStatus evaluate(MatingChamberState state) {
        if (state == null || !state.hasBothParents()) {
            return BreedingStatus.MISSING_PARENT;
        }
        BreedingStatus base = BreedingRules.canBreed(state.parentA(), state.parentB());
        if (base != BreedingStatus.READY) {
            return base;
        }
        if (state.cooldownA() > 0 || state.cooldownB() > 0) {
            return BreedingStatus.COOLDOWN;
        }
        if (state.foodUnits() < BreedingRules.FOOD_PER_CYCLE) {
            return BreedingStatus.NO_FOOD;
        }
        if (state.offspring().size() >= BreedingRules.MAX_OFFSPRING) {
            return BreedingStatus.OUTPUT_FULL;
        }
        return BreedingStatus.READY;
    }

    /** Advances one game tick. Always ticks cooldowns; breeding progress only advances while READY. */
    public static TickResult tick(MatingChamberState current, MutationRandom random, IdSupplier idSupplier) {
        MatingChamberState state = current == null ? MatingChamberState.EMPTY : current;
        int cdA = Math.max(0, state.cooldownA() - 1);
        int cdB = Math.max(0, state.cooldownB() - 1);
        boolean cooldownWasActive = state.cooldownA() > 0 || state.cooldownB() > 0;
        if (cdA != state.cooldownA() || cdB != state.cooldownB()) {
            state = state.withCooldowns(cdA, cdB);
        }
        BreedingStatus status = evaluate(state);
        if (status != BreedingStatus.READY) {
            // Cycling progress is kept while output is full (paused) but cooldown blocks restart.
            return new TickResult(state, status, false, null, false);
        }
        int progress = state.progressTicks() + 1;
        if (progress < BreedingRules.CHAMBER_CYCLE_TICKS) {
            return new TickResult(state.withProgress(progress), status, false, null, false);
        }
        String childId = idSupplier == null ? "" : idSupplier.nextId();
        if (childId == null || childId.isBlank()) {
            return new TickResult(state, BreedingStatus.MISSING_PARENT, false, null, false);
        }
        AnimalData child = createOffspring(state.parentA(), state.parentB(), childId, random);
        List<AnimalData> queue = new ArrayList<>(state.offspring());
        queue.add(child);
        int newFood = state.foodUnits() - BreedingRules.FOOD_PER_CYCLE;
        boolean mutated = child.mutationCount() > 0;
        MatingChamberState next = new MatingChamberState(state.schemaVersion(), state.parentA(), state.parentB(), 0,
                BreedingRules.COOLDOWN_TICKS, BreedingRules.COOLDOWN_TICKS, newFood, queue,
                state.cyclesCompleted() + 1, state.mutationsObtained() + (mutated ? 1 : 0));
        return new TickResult(next, status, true, child, mutated);
    }

    /** Creates one newborn offspring record (JUVENILE stage, inherited genome, optional mutation). */
    public static AnimalData createOffspring(AnimalData parentA, AnimalData parentB, String childId,
            MutationRandom random) {
        String species = parentA == null ? "" : parentA.speciesId();
        GenomeInheritance.Offspring result = GenomeInheritance.inherit(species, parentA.genome(), parentB.genome(),
                random, MutationSource.BREEDING);
        Map<String, String> sources = new LinkedHashMap<>();
        if (result.mutated()) {
            sources.put(result.mutationGene(), MutationSource.BREEDING.id());
        }
        return AnimalData.ofWithTraits(FoundationVersion.ANIMAL_DATA_SCHEMA, childId, species, result.genome(),
                GrowthStageId.JUVENILE, GrowthStageId.expressionFactor(GrowthStageId.JUVENILE), 1,
                "", "", result.mutated() ? 1 : 0, sources, result.mutated() ? result.mutationGene() : "",
                ProductionState.INITIAL,
                AnimalData.Traits.DEFAULT);
    }

    /** Removes the oldest offspring from the output queue; returns null when empty. */
    public static OffspringTake takeOffspring(MatingChamberState state) {
        if (state == null || state.offspring().isEmpty()) {
            return null;
        }
        List<AnimalData> queue = new ArrayList<>(state.offspring());
        AnimalData first = queue.remove(0);
        MatingChamberState next = state.withOffspring(queue);
        return new OffspringTake(first, next);
    }

    public record OffspringTake(AnimalData offspring, MatingChamberState state) {
    }

    /** Removes one parent (used when the player takes a parent back out). Progress is preserved. */
    public static MatingChamberState removeParentA(MatingChamberState state) {
        return state.withParentA(AnimalData.empty());
    }

    public static MatingChamberState removeParentB(MatingChamberState state) {
        return state.withParentB(AnimalData.empty());
    }
}
