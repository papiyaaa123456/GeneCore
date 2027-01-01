package com.genecore.api;

public record Diagnostic(Severity severity, String code, String source, String message) {
    public Diagnostic {
        severity = severity == null ? Severity.INFO : severity;
        code = code == null ? "" : code;
        source = source == null ? "" : source;
        message = message == null ? "" : message;
    }

    public static Diagnostic info(String code, String source, String message) {
        return new Diagnostic(Severity.INFO, code, source, message);
    }

    public static Diagnostic warn(String code, String source, String message) {
        return new Diagnostic(Severity.WARN, code, source, message);
    }

    public static Diagnostic error(String code, String source, String message) {
        return new Diagnostic(Severity.ERROR, code, source, message);
    }

    public boolean isError() {
        return this.severity == Severity.ERROR;
    }

    @Override
    public String toString() {
        return "[" + String.valueOf((Object)this.severity) + "] " + this.code + " (" + this.source + "): " + this.message;
    }

    public static enum Severity {
        INFO,
        WARN,
        ERROR;

    }
}

