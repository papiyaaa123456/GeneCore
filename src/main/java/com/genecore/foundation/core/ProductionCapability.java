package com.genecore.foundation.core;

/**
 * A gene-driven production capability. Declared once on the owning gene's metadata and consumed by
 * the production module (cycle-based settlement) - never hard-coded inside a machine.
 *
 * @param id                       stable capability id, e.g. {@code mineral_crystallization}
 * @param sourceGene               gene id that grants the capability
 * @param proteinId                industrial protein translated from that gene (see ProteinRegistry)
 * @param outputItemId             item id produced per completed cycle (must exist in the item registry)
 * @param outputCount              items produced per cycle
 * @param cycleTicks               real time (ticks) needed for one production cycle
 * @param nutrientCost             nutrient units consumed per cycle (resource condition)
 * @param environmentRequirementId id of the {@link EnvironmentRequirement} that must hold ({@code any} = none)
 */
public record ProductionCapability(String id, String sourceGene, String proteinId, String outputItemId,
        int outputCount, int cycleTicks, int nutrientCost, String environmentRequirementId) {

    /** Lower bound for one production cycle so a single tick can never finish a cycle. */
    public static final int MIN_CYCLE_TICKS = 20;

    public ProductionCapability {
        id = id == null ? "" : id.trim();
        sourceGene = sourceGene == null ? "" : sourceGene.trim();
        proteinId = proteinId == null ? "" : proteinId.trim();
        outputItemId = outputItemId == null ? "" : outputItemId.trim();
        outputCount = Math.max(1, outputCount);
        cycleTicks = Math.max(MIN_CYCLE_TICKS, cycleTicks);
        nutrientCost = Math.max(0, nutrientCost);
        environmentRequirementId = environmentRequirementId == null || environmentRequirementId.isBlank()
                ? "any" : environmentRequirementId.trim();
    }

    public boolean requiresEnvironment() {
        return !"any".equals(this.environmentRequirementId);
    }
}
