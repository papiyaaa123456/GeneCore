package com.genecore.api;

import java.util.Set;

/**
 * Machine catalogue descriptor (id, slots, energy defaults, recipe references).
 *
 * <p><strong>Stage 03 audit status: PARTIAL.</strong> The descriptor is indexed by
 * {@link ContentQuery} and used by {@code MachineSimulator}; native blocks/block entities and
 * menus must still be registered by the owning mod through NeoForge's registration lifecycle.
 * Real built-in machine processing and energy calculations are open to extensions through
 * {@link MechanicPoint#MACHINE_PROCESSING} and {@link MechanicPoint#MACHINE_ENERGY}, including all
 * Stage 03 control modes.</p>
 */
public record MachineSpec(String id, String displayNameKey, String kind, int energyCapacity, int maxReceivePerTick, int idleEnergyPerTick, int inputSlots, int outputSlots, String requiredGuideChapterId, Set<String> recipeIds) {
    public MachineSpec {
        id = id == null ? "" : id.trim();
        displayNameKey = displayNameKey == null || displayNameKey.isBlank() ? "machine." + id.replace(':', '.') : displayNameKey.trim();
        kind = kind == null || kind.isBlank() ? "addon_machine" : kind.trim();
        requiredGuideChapterId = requiredGuideChapterId == null ? "" : requiredGuideChapterId.trim();
        recipeIds = recipeIds == null ? Set.of() : Set.copyOf(recipeIds);
    }
}