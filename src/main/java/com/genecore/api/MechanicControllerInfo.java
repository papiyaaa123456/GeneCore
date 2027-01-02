package com.genecore.api;

/**
 * Stage 05 query view of one registered mechanic contribution/controller.
 */
public record MechanicControllerInfo(
        MechanicPoint point,
        String extensionId,
        String ownerModId,
        String hookId,
        ExtensionMode mode,
        int priority,
        long registrationSequence,
        String contributionId,
        boolean active,
        boolean controller,
        MechanicControlState state,
        String detail) {

    public MechanicControllerInfo {
        extensionId = extensionId == null ? "" : extensionId;
        ownerModId = ownerModId == null ? "" : ownerModId;
        hookId = hookId == null ? "" : hookId;
        contributionId = contributionId == null ? "" : contributionId;
        state = state == null ? MechanicControlState.INACTIVE : state;
        detail = detail == null ? "" : detail;
    }
}
