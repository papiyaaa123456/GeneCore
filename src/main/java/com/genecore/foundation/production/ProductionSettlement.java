package com.genecore.foundation.production;

import java.util.List;

import com.genecore.foundation.animal.AnimalData;
import com.genecore.foundation.core.EnvironmentRequirement;
import com.genecore.foundation.core.ItemAmount;
import com.genecore.foundation.core.ProductionCapability;
import com.genecore.foundation.core.ProductionState;
import com.genecore.foundation.expression.ExpressionResult;
import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.gene.GeneRegistry;
import com.genecore.foundation.phenotype.ResolvedPhenotype;

/**
 * Event-driven production settlement: takes the elapsed game time between two settlements and
 * converts whole production cycles into outputs, without any per-tick metabolism simulation.
 *
 * <p>Rules: the production line is decided only by the animal's own expressed genes
 * ({@link ExpressionResult#primaryProductionCapability()}); the environment decides whether it can
 * run at all; energy (powered) and nutrient units decide how many cycles complete. A partial cycle
 * is preserved (the clock only advances by completed cycles); idle/blocked time is not banked.
 * Offline catch-up is bounded by {@link #MAX_CATCHUP_CYCLES} and the output buffer caps of
 * {@link ProductionState}.</p>
 */
public final class ProductionSettlement {
    /** Upper bound of cycles converted per single settlement call (bounded work, bounded offline gain). */
    public static final int MAX_CATCHUP_CYCLES = 64;

    public enum Status {
        /** At least one cycle completed. */
        SETTLED,
        /** Clock anchored (first settlement or production line absent): no time credited yet. */
        CLOCK_ANCHORED,
        /** No expressed production capability: the animal cannot produce here. */
        IDLE_NO_CAPABILITY,
        /** The chamber is not powered. */
        BLOCKED_NO_POWER,
        /** The environment requirement of the production line is not met. */
        BLOCKED_ENVIRONMENT,
        /** Not enough nutrient units for even one cycle. */
        BLOCKED_NO_NUTRIENTS,
        /** Not enough water units for even one cycle. */
        BLOCKED_NO_WATER,
        /** The bounded output buffer for this item is full. */
        OUTPUT_FULL
    }

    /** Water units consumed per production cycle when the animal still needs water. */
    public static final int WATER_PER_CYCLE = 1;
    public static final String PHOTOSYNTHESIS_GENE = "photosynthesis";
    public static final String WATER_FIXATION_GENE = "water_fixation";
    public static final String BIOMASS_ITEM = "genecore:bio_mass";

    /**
     * @param cycles            completed cycles converted in this settlement
     * @param produced          outputs added in this settlement
     * @param nutrientsConsumed nutrient (feed) units consumed by this settlement
     * @param waterConsumed     water units consumed by this settlement
     * @param newState          production state to store back on the animal
     * @param capabilityId      production capability that was settled ("" when none)
     */
    public record Result(Status status, int cycles, List<ItemAmount> produced, int nutrientsConsumed,
            int waterConsumed, ProductionState newState, String capabilityId) {
        /** Legacy constructor kept for callers that do not track water consumption. */
        public Result(Status status, int cycles, List<ItemAmount> produced, int nutrientsConsumed,
                ProductionState newState, String capabilityId) {
            this(status, cycles, produced, nutrientsConsumed, 0, newState, capabilityId);
        }

        public Result {
            produced = produced == null ? List.of() : List.copyOf(produced);
            newState = newState == null ? ProductionState.INITIAL : newState;
            capabilityId = capabilityId == null ? "" : capabilityId;
        }

        public boolean progressed() {
            return this.cycles > 0;
        }
    }

    private ProductionSettlement() {
    }

    /**
     * Settles production for the animal's primary production line up to {@code nowGameTime}.
     *
     * @param animal     current animal record (production state is read from it)
     * @param expression current expression result of the animal (must match the animal's genome)
     * @param environment sampled chamber environment
     * @param nowGameTime current game time (same clock the state was anchored with)
     */
    public static Result settle(AnimalData animal, ExpressionResult expression, ProductionEnvironment environment,
            long nowGameTime) {
        return settle(animal, expression, null, environment, nowGameTime);
    }

    /**
     * Stage 02 authoritative overload: ability-driven production rules (photosynthesis / water
     * fixation) are read from the ResolvedPhenotype produced by the unified pipeline, never from
     * raw genes. The legacy overload remains for pure tests that do not build a full phenotype.
     */
    public static Result settle(AnimalData animal, ExpressionResult expression, ResolvedPhenotype phenotype,
            ProductionEnvironment environment, long nowGameTime) {
        ProductionState state = animal == null ? ProductionState.INITIAL : animal.productionState();
        ProductionCapability capability = phenotype != null
                ? productionCapability(phenotype) : productionCapability(expression);
        if (capability == null) {
            return new Result(Status.IDLE_NO_CAPABILITY, 0, List.of(), 0, state.withLastSettle(nowGameTime), "");
        }
        if (!state.started()) {
            return new Result(Status.CLOCK_ANCHORED, 0, List.of(), 0, state.withLastSettle(nowGameTime),
                    capability.id());
        }
        if (environment == null) {
            environment = ProductionEnvironment.basic(false, 0);
        }
        long elapsed = nowGameTime - state.lastSettleGameTime();
        if (elapsed <= 0L) {
            // World time went backwards / same tick: never credit time.
            return new Result(Status.SETTLED, 0, List.of(), 0, 0, state, capability.id());
        }
        if (!environment.powered()) {
            return blocked(Status.BLOCKED_NO_POWER, state, nowGameTime, capability);
        }
        EnvironmentRequirement requirement = requirementOf(capability);
        if (!requirement.test(environment.blockLight(), environment.biomeTemperature(), environment.night())) {
            return blocked(Status.BLOCKED_ENVIRONMENT, state, nowGameTime, capability);
        }
        long elapsedCycles = elapsed / capability.cycleTicks();
        if (elapsedCycles <= 0L) {
            // Partial cycle: keep the clock so progress is not lost.
            return new Result(Status.SETTLED, 0, List.of(), 0, 0, state, capability.id());
        }

        int nutrientPerCycle = phenotype != null
                ? foodCostPerCycle(capability, phenotype) : foodCostPerCycle(capability, expression);
        int waterPerCycle = phenotype != null
                ? waterCostPerCycle(phenotype) : waterCostPerCycle(expression);
        int cycles = (int) Math.min(elapsedCycles, MAX_CATCHUP_CYCLES);
        boolean cappedByCatchUp = elapsedCycles > MAX_CATCHUP_CYCLES;
        if (waterPerCycle > 0) {
            int affordableWater = environment.waterUnits() / waterPerCycle;
            if (affordableWater <= 0) {
                // Water is a hard input for every non-water-fixating animal, photosynthetic or not.
                return blocked(Status.BLOCKED_NO_WATER, state, nowGameTime, capability);
            }
            cycles = Math.min(cycles, affordableWater);
        }
        if (nutrientPerCycle > 0) {
            int affordable = environment.nutrientUnits() / nutrientPerCycle;
            if (affordable <= 0) {
                // Without nutrients the line idles; do not bank the idle time.
                return blocked(Status.BLOCKED_NO_NUTRIENTS, state, nowGameTime, capability);
            }
            cycles = Math.min(cycles, affordable);
        }
        int roomPerCycle = capability.outputCount();
        int room = (ProductionState.MAX_COUNT_PER_ITEM - state.storedCount(capability.outputItemId())) / roomPerCycle;
        if (room <= 0) {
            return blocked(Status.OUTPUT_FULL, state, nowGameTime, capability);
        }
        cycles = Math.min(cycles, room);
        if (cycles <= 0) {
            return new Result(Status.SETTLED, 0, List.of(), 0, 0, state, capability.id());
        }

        long consumedTicks = (long) cycles * capability.cycleTicks();
        long newLastSettle = cappedByCatchUp ? nowGameTime : state.lastSettleGameTime() + consumedTicks;
        ItemAmount produced = new ItemAmount(capability.outputItemId(), capability.outputCount() * cycles);
        ProductionState newState = state.withCycleProgress(newLastSettle, cycles, List.of(produced));
        return new Result(Status.SETTLED, cycles, List.of(produced), cycles * nutrientPerCycle,
                cycles * waterPerCycle, newState, capability.id());
    }

    private static Result blocked(Status status, ProductionState state, long nowGameTime,
            ProductionCapability capability) {
        return new Result(status, 0, List.of(), 0, 0, state.withLastSettle(nowGameTime), capability.id());
    }

    /** Whether the resolved phenotype grants an executable photosynthesis ability. */
    public static boolean isPhotosynthetic(ResolvedPhenotype phenotype) {
        return phenotype != null && phenotype.isAbilityExecutable(PHOTOSYNTHESIS_GENE);
    }

    /** Whether the resolved phenotype grants an executable water fixation ability. */
    public static boolean hasWaterFixation(ResolvedPhenotype phenotype) {
        return phenotype != null && phenotype.isAbilityExecutable(WATER_FIXATION_GENE);
    }

    public static ProductionCapability productionCapability(ResolvedPhenotype phenotype) {
        if (phenotype == null) {
            return null;
        }
        if (isPhotosynthetic(phenotype)) {
            for (ProductionCapability capability : phenotype.productionCapabilities()) {
                if (BIOMASS_ITEM.equals(capability.outputItemId())) {
                    return capability;
                }
            }
        }
        return phenotype.primaryProductionCapability();
    }

    public static int foodCostPerCycle(ProductionCapability capability, ResolvedPhenotype phenotype) {
        if (isPhotosynthetic(phenotype) || hasWaterFixation(phenotype)) {
            return 0;
        }
        return nutrientCostPerCycle(capability, phenotype.metabolism().nutrientDemand());
    }

    public static int waterCostPerCycle(ResolvedPhenotype phenotype) {
        return hasWaterFixation(phenotype) ? 0 : WATER_PER_CYCLE;
    }

    /** Whether the resolved expression grants the photosynthesis ability (legacy convenience). */
    public static boolean isPhotosynthetic(ExpressionResult expression) {
        return expression != null && expression.hasAbility(PHOTOSYNTHESIS_GENE);
    }

    /** Whether the resolved expression grants the water fixation ability. */
    public static boolean hasWaterFixation(ExpressionResult expression) {
        return expression != null && expression.hasAbility(WATER_FIXATION_GENE);
    }

    /**
     * Picks the production line settled by the chamber: a photosynthetic animal always produces
     * biomass; every other animal uses its first expressed production capability.
     */
    public static ProductionCapability productionCapability(ExpressionResult expression) {
        if (expression == null) {
            return null;
        }
        if (isPhotosynthetic(expression)) {
            ProductionCapability biomass = expression.capabilityForItem(BIOMASS_ITEM);
            if (biomass != null) {
                return biomass;
            }
        }
        return expression.primaryProductionCapability();
    }

    /**
     * Feed units consumed per cycle: zero for photosynthetic animals (they need no feed energy)
     * and for water-fixating animals; otherwise the gene's nutrient cost scaled by metabolism.
     */
    public static int foodCostPerCycle(ProductionCapability capability, ExpressionResult expression) {
        if (isPhotosynthetic(expression) || hasWaterFixation(expression)) {
            return 0;
        }
        return nutrientCostPerCycle(capability, expression);
    }

    /**
     * Water units consumed per cycle: water fixation removes the water requirement completely;
     * both photosynthetic and ordinary animals otherwise require water.
     */
    public static int waterCostPerCycle(ExpressionResult expression) {
        return hasWaterFixation(expression) ? 0 : WATER_PER_CYCLE;
    }

    /** Nutrient units consumed per cycle, scaled by the animal's metabolism (gene-driven). */
    public static int nutrientCostPerCycle(ProductionCapability capability, ExpressionResult expression) {
        float demand = expression == null ? 1.0f : expression.metabolism().nutrientDemand();
        return nutrientCostPerCycle(capability, demand);
    }

    public static int nutrientCostPerCycle(ProductionCapability capability, float nutrientDemand) {
        if (capability == null || capability.nutrientCost() <= 0) {
            return 0;
        }
        float demand = Float.isFinite(nutrientDemand) && nutrientDemand > 0.0f ? nutrientDemand : 1.0f;
        return Math.max(1, Math.round(capability.nutrientCost() * demand));
    }

    /** Resolves the environment requirement declared by the capability's source gene. */
    public static EnvironmentRequirement requirementOf(ProductionCapability capability) {
        if (capability == null) {
            return EnvironmentRequirement.any();
        }
        GeneDefinition definition = GeneRegistry.get(capability.sourceGene());
        if (definition == null) {
            return EnvironmentRequirement.any();
        }
        return definition.environmentRequirement(capability.environmentRequirementId());
    }
}
