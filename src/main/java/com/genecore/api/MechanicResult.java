package com.genecore.api;

/** Result of one {@link MechanicHook} invocation. */
public final class MechanicResult {
    private static final MechanicResult PASS = new MechanicResult(MechanicDecision.PASS, null);

    private final MechanicDecision decision;
    private final Object value;

    private MechanicResult(MechanicDecision decision, Object value) {
        this.decision = decision == null ? MechanicDecision.PASS : decision;
        this.value = value;
    }

    public static MechanicResult pass() {
        return PASS;
    }

    public static MechanicResult replace(Object value) {
        return new MechanicResult(MechanicDecision.REPLACE, value);
    }

    public static MechanicResult cancel() {
        return new MechanicResult(MechanicDecision.CANCEL, null);
    }

    public MechanicDecision decision() {
        return this.decision;
    }

    public Object value() {
        return this.value;
    }
}
