package com.genecore.foundation.mechanic;

import com.genecore.api.MechanicPoint;

/** Internal deterministic conflict resolution detail; OverrideRegistry maps this to its public record. */
public record MechanicConflictDetail(MechanicPoint point, String firstExtensionId, String secondExtensionId,
        String winnerExtensionId, String reason) {
}
