package com.genecore.api;

import java.util.Set;

public record MachineSpec(String id, String displayNameKey, String kind, int energyCapacity, int maxReceivePerTick, int idleEnergyPerTick, int inputSlots, int outputSlots, String requiredGuideChapterId, Set<String> recipeIds) {
    public MachineSpec {
        id = id == null ? "" : id.trim();
        displayNameKey = displayNameKey == null || ((String)displayNameKey).isBlank() ? "machine." + id.replace(':', '.') : ((String)displayNameKey).trim();
        kind = kind == null || kind.isBlank() ? "addon_machine" : kind.trim();
        requiredGuideChapterId = requiredGuideChapterId == null ? "" : requiredGuideChapterId.trim();
        recipeIds = recipeIds == null ? Set.of() : Set.copyOf(recipeIds);
    }
}

