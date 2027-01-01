package com.genecore.api;

/** Final outcome of a {@link MechanicPoint} pipeline run. */
public record MechanicOutcome(MechanicDecision decision, Object value) {
    public MechanicOutcome {
        decision = decision == null ? MechanicDecision.PASS : decision;
    }

    public boolean passed() {
        return this.decision == MechanicDecision.PASS;
    }

    public boolean replaced() {
        return this.decision == MechanicDecision.REPLACE;
    }

    public boolean cancelled() {
        return this.decision == MechanicDecision.CANCEL;
    }
}
