package com.genecore.foundation.ability;

import java.util.Collections;
import java.util.List;

/**
 * Diagnostic status of one ability on one entity. {@code reasonCode} always distinguishes why the
 * ability is not in {@link AbilityState#IMPLEMENTED}: no gene, not expressed, suppressed, species
 * incompatible, not implemented, disabled, cancelled, missing executor or runtime failure.
 */
public record AbilityStatus(String abilityId, AbilityState state, boolean expressed, boolean executable,
        String executorId, String reasonCode, String detail, List<String> sources) {
    public AbilityStatus {
        abilityId = abilityId == null ? "" : abilityId;
        state = state == null ? AbilityState.REGISTERED : state;
        executorId = executorId == null ? "" : executorId;
        reasonCode = reasonCode == null ? "" : reasonCode;
        detail = detail == null ? "" : detail;
        sources = sources == null ? List.of() : List.copyOf(sources);
    }

    public boolean effective() {
        return this.state == AbilityState.IMPLEMENTED;
    }

    public AbilityStatus withFailure(String failureCode, String failureMessage) {
        if (failureCode == null || failureCode.isBlank()) {
            return this;
        }
        return new AbilityStatus(this.abilityId, AbilityState.FAILED, this.expressed, this.executable,
                this.executorId, failureCode, failureMessage == null ? "" : failureMessage, this.sources);
    }

    public String summary() {
        return this.abilityId + "=" + this.state + (this.reasonCode.isEmpty() ? "" : "[" + this.reasonCode + "]")
                + (this.detail.isEmpty() ? "" : ": " + this.detail);
    }

    public static List<String> codes() {
        return Collections.unmodifiableList(java.util.Arrays.stream(AbilityState.values()).map(Enum::name).toList());
    }
}
