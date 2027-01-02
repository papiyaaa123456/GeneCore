package com.genecore.api;

/**
 * Result returned by one {@link MechanicHook} invocation.
 *
 * <p>Stage 05 adds a rich {@link #status()} while preserving the legacy {@link #decision()} /
 * {@link #value()} contract. {@code PASS}/{@code replace}/{@code cancel} keep their historical
 * meaning; new factories express explicit modification, takeover, disable, fallback and failure.</p>
 */
public final class MechanicResult {
    private static final MechanicResult PASS = new MechanicResult(MechanicDecision.PASS,
            MechanicStatus.SUCCESS, null, false, "");
    private static final MechanicResult CANCEL = new MechanicResult(MechanicDecision.CANCEL,
            MechanicStatus.CANCELLED, null, false, "");
    private static final MechanicResult DISABLED = new MechanicResult(MechanicDecision.CANCEL,
            MechanicStatus.DISABLED, null, false, "");

    private final MechanicDecision decision;
    private final MechanicStatus status;
    private final Object value;
    private final boolean hasValue;
    private final String error;

    private MechanicResult(MechanicDecision decision, MechanicStatus status, Object value, boolean hasValue,
            String error) {
        this.decision = decision == null ? MechanicDecision.PASS : decision;
        this.status = status == null ? MechanicStatus.SUCCESS : status;
        this.value = value;
        this.hasValue = hasValue;
        this.error = error == null ? "" : error;
    }

    public static MechanicResult pass() {
        return PASS;
    }

    public static MechanicResult replace(Object value) {
        return new MechanicResult(MechanicDecision.REPLACE, MechanicStatus.REPLACED, value, true, "");
    }

    public static MechanicResult cancel() {
        return CANCEL;
    }

    /** Explicit working-value modification that continues the pipeline. */
    public static MechanicResult modified(Object value) {
        return new MechanicResult(MechanicDecision.PASS, MechanicStatus.MODIFIED, value, true, "");
    }

    /** Explicit takeover value; terminal when returned by a TAKEOVER contribution. */
    public static MechanicResult takeover(Object value) {
        return new MechanicResult(MechanicDecision.REPLACE, MechanicStatus.TAKEN_OVER, value, true, "");
    }

    /** Disable the mechanism/provider for this invocation. */
    public static MechanicResult disabled() {
        return DISABLED;
    }

    /** Explicit fallback replacement value. */
    public static MechanicResult fallback(Object value) {
        return new MechanicResult(MechanicDecision.REPLACE, MechanicStatus.FALLBACK, value, true, "");
    }

    /** Explicit failure; the pipeline records the error and applies fallback/original recovery policy. */
    public static MechanicResult failed(String error) {
        return new MechanicResult(MechanicDecision.PASS, MechanicStatus.FAILED, null, false, error);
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

    public boolean hasValue() {
        return this.hasValue;
    }

    public String error() {
        return this.error;
    }

    public boolean failed() {
        return this.status == MechanicStatus.FAILED;
    }

    public boolean cancelled() {
        return this.status == MechanicStatus.CANCELLED || this.status == MechanicStatus.DISABLED;
    }

    public boolean modified() {
        return this.status == MechanicStatus.MODIFIED;
    }

    public boolean hasError() {
        return !this.error.isEmpty();
    }
}
