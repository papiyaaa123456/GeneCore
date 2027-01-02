package com.genecore.api;

import java.util.List;

/**
 * Final outcome of one mechanic pipeline execution (Stage 05).
 *
 * <p>Legacy accessors {@link #decision()}, {@link #value()}, {@link #passed()},
 * {@link #replaced()} and {@link #cancelled()} remain available for callers written against
 * Stages 01-04. New callers can inspect {@link #status()} and the execution metadata: actual
 * executor, modifying sources, whether the original implementation was called or used, whether
 * lower contributions were allowed, whether a fallback was triggered, errors and the full trace.</p>
 */
public final class MechanicOutcome {
    private final MechanicDecision decision;
    private final MechanicStatus status;
    private final Object value;
    private final String executor;
    private final String hookId;
    private final List<String> modifiers;
    private final boolean defaultCalled;
    private final boolean allowLower;
    private final boolean fallbackTriggered;
    private final String error;
    private final List<String> errors;
    private final List<MechanicTraceStep> trace;

    /** Legacy Stage 01-04 constructor. */
    public MechanicOutcome(MechanicDecision decision, Object value) {
        MechanicDecision normalized = decision == null ? MechanicDecision.PASS : decision;
        MechanicStatus derived = normalized == MechanicDecision.CANCEL ? MechanicStatus.CANCELLED
                : normalized == MechanicDecision.REPLACE ? MechanicStatus.REPLACED : MechanicStatus.SUCCESS;
        this.decision = normalized;
        this.status = derived;
        this.value = value;
        this.executor = normalized == MechanicDecision.PASS ? "genecore:original" : "genecore";
        this.hookId = "";
        this.modifiers = List.of();
        this.defaultCalled = normalized == MechanicDecision.PASS;
        this.allowLower = normalized == MechanicDecision.PASS;
        this.fallbackTriggered = false;
        this.error = "";
        this.errors = List.of();
        this.trace = List.of();
    }

    public MechanicOutcome(MechanicDecision decision, MechanicStatus status, Object value, String executor,
            String hookId, List<String> modifiers, boolean defaultCalled, boolean allowLower,
            boolean fallbackTriggered, String error, List<String> errors, List<MechanicTraceStep> trace) {
        this.decision = decision == null ? MechanicDecision.PASS : decision;
        this.status = status == null ? MechanicStatus.SUCCESS : status;
        this.value = value;
        this.executor = executor == null || executor.isBlank() ? "genecore" : executor;
        this.hookId = hookId == null ? "" : hookId;
        this.modifiers = modifiers == null ? List.of() : List.copyOf(modifiers);
        this.defaultCalled = defaultCalled;
        this.allowLower = allowLower;
        this.fallbackTriggered = fallbackTriggered;
        this.errors = errors == null ? List.of() : List.copyOf(errors);
        this.error = error != null && !error.isBlank() ? error
                : (this.errors.isEmpty() ? "" : this.errors.get(0));
        this.trace = trace == null ? List.of() : List.copyOf(trace);
    }

    public static MechanicOutcome pass(Object value) {
        return new MechanicOutcome(MechanicDecision.PASS, value);
    }

    public MechanicDecision decision() {
        return this.decision;
    }

    public MechanicStatus status() {
        return this.status;
    }

    public Object value() {
        return this.value;
    }

    /** Actual executor extension id, or {@code genecore:original}/{@code genecore:fallback}/{@code genecore}. */
    public String executor() {
        return this.executor;
    }

    public String actualExecutor() {
        return this.executor;
    }

    public String actor() {
        return this.executor;
    }

    public String hookId() {
        return this.hookId;
    }

    /** Extension ids/sources that modified the working value/context, in execution order. */
    public List<String> modifiers() {
        return this.modifiers;
    }

    public List<String> sources() {
        return this.modifiers;
    }

    /** Whether the original/default implementation result participates in the final outcome. */
    public boolean defaultCalled() {
        return this.defaultCalled;
    }

    /** Whether the original implementation was actually invoked (eager compatibility supplies it precomputed). */
    public boolean originalCalled() {
        return this.defaultCalled;
    }

    public boolean allowLowerContributions() {
        return this.allowLower;
    }

    public boolean allowLower() {
        return this.allowLower;
    }

    public boolean fallbackTriggered() {
        return this.fallbackTriggered;
    }

    public String error() {
        return this.error;
    }

    public List<String> errors() {
        return this.errors;
    }

    public List<MechanicTraceStep> trace() {
        return this.trace;
    }

    public boolean degraded() {
        return !this.errors.isEmpty();
    }

    public boolean failed() {
        return this.status == MechanicStatus.FAILED;
    }

    public boolean disabled() {
        return this.status == MechanicStatus.DISABLED;
    }

    public boolean takenOver() {
        return this.status == MechanicStatus.TAKEN_OVER;
    }

    public boolean passed() {
        return this.status == MechanicStatus.SUCCESS || this.status == MechanicStatus.MODIFIED;
    }

    public boolean replaced() {
        return this.status == MechanicStatus.REPLACED || this.status == MechanicStatus.TAKEN_OVER
                || (this.status == MechanicStatus.FALLBACK && this.decision == MechanicDecision.REPLACE);
    }

    public boolean cancelled() {
        return this.status == MechanicStatus.CANCELLED || this.status == MechanicStatus.DISABLED;
    }
}
