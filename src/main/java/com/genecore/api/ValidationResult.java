package com.genecore.api;

public record ValidationResult(boolean valid, String code, String message) {
    public static final ValidationResult OK = new ValidationResult(true, "", "");

    public ValidationResult {
        code = code == null ? "" : code;
        message = message == null ? "" : message;
    }

    public static ValidationResult ok() {
        return OK;
    }

    public static ValidationResult fail(String code, String message) {
        return new ValidationResult(false, code == null ? "INVALID" : code, message == null ? "" : message);
    }

    public boolean failed() {
        return !this.valid;
    }
}

