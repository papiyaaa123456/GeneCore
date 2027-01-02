package com.genecore.foundation.mechanic;

import com.genecore.api.MechanicControlOptions;
import com.genecore.api.MechanicWrapper;

/** Stage 05 immutable compiled view of one registered mechanic wrapper. */
public record MechanicWrapperBinding(
        String extensionId,
        String ownerModId,
        String hookId,
        int priority,
        long registrationSequence,
        MechanicWrapper wrapper,
        String contributionId,
        MechanicControlOptions options) {

    public MechanicWrapperBinding {
        extensionId = extensionId == null ? "" : extensionId;
        ownerModId = ownerModId == null ? "" : ownerModId;
        hookId = hookId == null ? extensionId : hookId;
        contributionId = contributionId == null ? "" : contributionId;
        options = options == null ? MechanicControlOptions.defaults() : options;
    }
}
