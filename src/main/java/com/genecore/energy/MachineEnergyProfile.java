package com.genecore.energy;

/**
 * Immutable description of one machine's energy and cycle rules. Pure Java so it can be unit
 * tested without launching Minecraft.
 */
public record MachineEnergyProfile(
        String id,
        Kind kind,
        int capacity,
        int transfer,
        int baseTotalEnergy,
        int baseTime,
        int baseStartupCost) {

    public enum Kind {
        /** Recipe / fixed-cycle machine that consumes FE while working. */
        PROCESSOR,
        /** Burns fuel and outputs FE; never consumes process FE. */
        GENERATOR,
        /** Buffers / relays FE without per-tick process consumption. */
        LOGISTICS,
        /** Has no FE storage or FE consumption (display/diagnostic block). */
        PASSIVE
    }

    public MachineEnergyProfile {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("machine id must not be blank");
        }
        if (kind == null) {
            kind = Kind.PROCESSOR;
        }
        if (capacity < 0 || transfer < 0 || baseTotalEnergy < 0 || baseTime < 0 || baseStartupCost < 0) {
            throw new IllegalArgumentException("negative energy value for " + id);
        }
    }

    public int baseEnergyPerTick() {
        if (this.baseTime <= 0 || this.baseTotalEnergy <= 0) {
            return 0;
        }
        return Math.max(1, (this.baseTotalEnergy + this.baseTime - 1) / this.baseTime);
    }

    public String displayKey() {
        return "container.genecore." + this.id;
    }

    public boolean consumesFe() {
        return this.kind == Kind.PROCESSOR;
    }
}
