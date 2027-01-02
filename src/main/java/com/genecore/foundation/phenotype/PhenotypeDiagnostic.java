package com.genecore.foundation.phenotype;

import java.util.Objects;

/**
 * One structured, non-fatal diagnostic emitted while resolving a phenotype. Diagnostics never
 * change gameplay by themselves; they explain degradations, missing executors, suppressed traits
 * and ignored contributions for tooling, tests and the embryo editor preview.
 */
public record PhenotypeDiagnostic(String code, String subject, String message, String source) {
    public PhenotypeDiagnostic {
        code = code == null ? "" : code.trim();
        subject = subject == null ? "" : subject;
        message = message == null ? "" : message;
        source = source == null ? "" : source;
    }

    public static PhenotypeDiagnostic of(String code, String subject, String message) {
        return new PhenotypeDiagnostic(code, subject, message, "");
    }

    public boolean hasSubject(String value) {
        return Objects.equals(this.subject, value);
    }
}
