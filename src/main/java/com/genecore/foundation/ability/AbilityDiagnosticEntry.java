package com.genecore.foundation.ability;

/** Bounded diagnostic entry for ability execution (never per-tick spam; failures are throttled). */
public record AbilityDiagnosticEntry(String code, String abilityId, String entityRef, String message,
        long gameTime) {
    public AbilityDiagnosticEntry {
        code = code == null ? "" : code;
        abilityId = abilityId == null ? "" : abilityId;
        entityRef = entityRef == null ? "" : entityRef;
        message = message == null ? "" : message;
    }
}
