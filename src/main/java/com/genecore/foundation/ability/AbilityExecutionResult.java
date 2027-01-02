package com.genecore.foundation.ability;

/** Outcome of a single ability executor invocation. */
public final class AbilityExecutionResult {
    public enum Outcome {
        SUCCESS,
        SKIPPED,
        FAILED
    }

    private final Outcome outcome;
    private final String code;
    private final String message;

    private AbilityExecutionResult(Outcome outcome, String code, String message) {
        this.outcome = outcome == null ? Outcome.FAILED : outcome;
        this.code = code == null ? "" : code;
        this.message = message == null ? "" : message;
    }

    public static AbilityExecutionResult success(String code) {
        return new AbilityExecutionResult(Outcome.SUCCESS, code, "");
    }

    public static AbilityExecutionResult success(String code, String message) {
        return new AbilityExecutionResult(Outcome.SUCCESS, code, message);
    }

    public static AbilityExecutionResult skipped(String code) {
        return new AbilityExecutionResult(Outcome.SKIPPED, code, "");
    }

    public static AbilityExecutionResult skipped(String code, String message) {
        return new AbilityExecutionResult(Outcome.SKIPPED, code, message);
    }

    public static AbilityExecutionResult failed(String code) {
        return new AbilityExecutionResult(Outcome.FAILED, code, "");
    }

    public static AbilityExecutionResult failed(String code, String message) {
        return new AbilityExecutionResult(Outcome.FAILED, code, message);
    }

    public Outcome outcome() {
        return this.outcome;
    }

    public String code() {
        return this.code;
    }

    public String message() {
        return this.message;
    }

    public boolean executed() {
        return this.outcome == Outcome.SUCCESS;
    }

    public boolean failed() {
        return this.outcome == Outcome.FAILED;
    }

    @Override
    public String toString() {
        return this.outcome + ":" + this.code + (this.message.isEmpty() ? "" : "(" + this.message + ")");
    }
}
