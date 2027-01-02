package com.genecore.api;

/**
 * Stage 05: unified terminal status of one mechanic pipeline execution or hook result.
 *
 * <p>Legacy callers keep reading {@link MechanicDecision}; the status is the authoritative
 * Stage 05 classification. {@link MechanicOutcome} exposes both for backward compatibility.</p>
 */
public enum MechanicStatus {
    /** Mechanism executed normally (including additive observers). */
    SUCCESS,
    /** A contribution modified the working value/context and the pipeline continued. */
    MODIFIED,
    /** A REPLACE contribution owned the result; lower contributions and the original default were skipped. */
    REPLACED,
    /** A TAKEOVER contribution exclusively owned the point; every other contribution/wrapper/default was suppressed. */
    TAKEN_OVER,
    /** A CANCEL contribution stopped this invocation. */
    CANCELLED,
    /** A DISABLE contribution disabled the mechanism (or matching mechanism provider). */
    DISABLED,
    /** A failure was recovered by an inline fallback, explicit FALLBACK contribution or the original implementation. */
    FALLBACK,
    /** Execution failed and no fallback/original recovery was permitted or available. */
    FAILED
}
