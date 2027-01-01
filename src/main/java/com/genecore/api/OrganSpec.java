package com.genecore.api;

import java.util.Set;

public record OrganSpec(String id, String displayNameKey, String slot, String appearanceKey, String functionKey, Set<String> compatibleSpecies, int schemaVersion) {
    public OrganSpec {
        id = id == null ? "" : id.trim();
        displayNameKey = displayNameKey == null || ((String)displayNameKey).isBlank() ? "organ." + id.replace(':', '.') : ((String)displayNameKey).trim();
        slot = slot == null || slot.isBlank() ? "body" : slot.trim();
        appearanceKey = appearanceKey == null ? "" : appearanceKey.trim();
        functionKey = functionKey == null ? "" : functionKey.trim();
        compatibleSpecies = compatibleSpecies == null ? Set.of() : Set.copyOf(compatibleSpecies);
        schemaVersion = Math.max(1, schemaVersion);
    }
}

