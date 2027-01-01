package com.genecore.api;

import java.util.Map;
import java.util.Set;

public record BehaviorSpec(String id, String displayNameKey, String description, Set<String> speciesIds, Set<String> requiredGenes, Handler handler) {
    public BehaviorSpec {
        id = id == null ? "" : id.trim();
        displayNameKey = displayNameKey == null || ((String)displayNameKey).isBlank() ? "behavior." + id.replace(':', '.') : ((String)displayNameKey).trim();
        description = description == null ? "" : description;
        speciesIds = speciesIds == null ? Set.of() : Set.copyOf(speciesIds);
        requiredGenes = requiredGenes == null ? Set.of() : Set.copyOf(requiredGenes);
    }

    public boolean matches(String speciesId, Set<String> activeGenes) {
        if (this.handler == null) {
            return false;
        }
        if (!(this.speciesIds.isEmpty() || speciesId != null && this.speciesIds.contains(speciesId))) {
            return false;
        }
        if (!this.requiredGenes.isEmpty()) {
            if (activeGenes == null || activeGenes.isEmpty()) {
                return false;
            }
            for (String gene : this.requiredGenes) {
                if (activeGenes.contains(gene)) continue;
                return false;
            }
        }
        return true;
    }

    @FunctionalInterface
    public static interface Handler {
        public void run(BehaviorContext var1);
    }

    public record BehaviorContext(String speciesId, Set<String> activeGenes, long gameTime, Map<String, Object> state) {
    }
}

