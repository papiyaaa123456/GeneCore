package com.genecore.foundation.mutation;

public enum MutagenesisPhase {
    STOPPED,
    RUNNING,
    PAUSED;

    public static MutagenesisPhase byName(String raw) {
        if (raw != null) {
            for (MutagenesisPhase phase : values()) {
                if (phase.name().equalsIgnoreCase(raw.trim())) {
                    return phase;
                }
            }
        }
        return STOPPED;
    }
}
