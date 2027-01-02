package com.genecore.foundation.mechanic;

import com.genecore.api.ExtensionMode;
import com.genecore.api.MechanicControlOptions;
import com.genecore.api.MechanicHook;

/** Stage 05 immutable compiled view of one registered mechanic control. */
public record MechanicContribution(
        String extensionId,
        String ownerModId,
        String hookId,
        ExtensionMode mode,
        int priority,
        long registrationSequence,
        boolean legacy,
        MechanicHook hook,
        MechanicHook fallback,
        String contributionId,
        MechanicControlOptions options) {

    public MechanicContribution {
        extensionId = extensionId == null ? "" : extensionId;
        ownerModId = ownerModId == null ? "" : ownerModId;
        hookId = hookId == null ? "" : hookId;
        mode = mode == null ? ExtensionMode.APPEND : mode;
        contributionId = contributionId == null ? "" : contributionId;
        options = options == null ? MechanicControlOptions.defaults() : options;
    }

    public String qualifiedHookId() {
        return this.extensionId + "#" + this.hookId;
    }
}
