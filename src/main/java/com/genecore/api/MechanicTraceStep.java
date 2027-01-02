package com.genecore.api;

/**
 * One immutable step in a mechanic execution trace. Traces are carried by
 * {@link MechanicOutcome#trace()} and a bounded copy is kept in OverrideRegistry diagnostics.
 */
public record MechanicTraceStep(
        int order,
        MechanicPoint point,
        String targetId,
        String extensionId,
        String ownerModId,
        String hookId,
        ExtensionMode mode,
        MechanicExecutionPhase phase,
        MechanicStatus status,
        String detail,
        boolean error,
        long elapsedNanos) {

    public MechanicTraceStep {
        targetId = targetId == null ? "" : targetId;
        extensionId = extensionId == null ? "" : extensionId;
        ownerModId = ownerModId == null ? "" : ownerModId;
        hookId = hookId == null ? "" : hookId;
        phase = phase == null ? MechanicExecutionPhase.CREATED : phase;
        status = status == null ? MechanicStatus.SUCCESS : status;
        detail = detail == null ? "" : detail;
        elapsedNanos = Math.max(0L, elapsedNanos);
    }
}
