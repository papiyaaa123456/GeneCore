package com.genecore.foundation.mutation;

/** Deterministic randomness hook so mutation logic stays pure-Java testable. */
@FunctionalInterface
public interface MutationRandom {
    double nextDouble();

    /** Returns an int in [0, bound); bound must be positive. */
    default int nextInt(int bound) {
        if (bound <= 1) {
            return 0;
        }
        int value = (int) (this.nextDouble() * bound);
        return Math.max(0, Math.min(bound - 1, value));
    }

    MutationRandom ALWAYS_FAIL = () -> 0.999999D;
    MutationRandom ALWAYS_SUCCEED = () -> 0.0D;
}
