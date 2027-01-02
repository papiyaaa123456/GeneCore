package com.genecore.foundation.mechanic;

/**
 * One active contribution suppressed during compilation (explicit replacement, explicit conflict
 * policy, dependency guard or TAKEOVER conflict) with a diagnostic reason.
 */
public record MechanicSuppressed(
        String extensionId,
        String ownerModId,
        String hookId,
        com.genecore.api.ExtensionMode mode,
        int priority,
        long registrationSequence,
        String reason,
        boolean conflict) {

    public MechanicSuppressed {
        extensionId = extensionId == null ? "" : extensionId;
        ownerModId = ownerModId == null ? "" : ownerModId;
        hookId = hookId == null ? "" : hookId;
        mode = mode == null ? com.genecore.api.ExtensionMode.APPEND : mode;
        reason = reason == null ? "" : reason;
    }
}
