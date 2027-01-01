package com.genecore.foundation.mutation;

/** Cycle mode runs periodic rolls; active mode consumes mutagen doses for faster, stronger rolls. */
public enum MutagenesisMode {
    CYCLE(200, 3.0D, 0),
    ACTIVE(80, 5.0D, 1);

    private final int cycleTicks;
    private final double chanceMultiplier;
    private final int mutagenPerCycle;

    MutagenesisMode(int cycleTicks, double chanceMultiplier, int mutagenPerCycle) {
        this.cycleTicks = cycleTicks;
        this.chanceMultiplier = chanceMultiplier;
        this.mutagenPerCycle = mutagenPerCycle;
    }

    public int cycleTicks() {
        return this.cycleTicks;
    }

    public double chanceMultiplier() {
        return this.chanceMultiplier;
    }

    public int mutagenPerCycle() {
        return this.mutagenPerCycle;
    }

    public MutationSource source() {
        return this == ACTIVE ? MutationSource.MUTAGEN_ACTIVE : MutationSource.MUTAGEN_CYCLE;
    }

    public static MutagenesisMode byName(String raw) {
        if (raw != null) {
            for (MutagenesisMode mode : values()) {
                if (mode.name().equalsIgnoreCase(raw.trim())) {
                    return mode;
                }
            }
        }
        return CYCLE;
    }
}
