package com.genecore.api;

/** Stage 05 bounded mechanism diagnostic (registration rejection, conflict resolution, execution failure). */
public record MechanicDiagnostic(String code, MechanicPoint point, String extensionId, String detail,
        long sequence) {
    public MechanicDiagnostic {
        code = code == null ? "" : code;
        extensionId = extensionId == null ? "" : extensionId;
        detail = detail == null ? "" : detail;
    }
}
