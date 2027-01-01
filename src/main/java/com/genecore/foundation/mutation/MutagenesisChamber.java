package com.genecore.foundation.mutation;

import java.util.ArrayList;
import java.util.List;

import com.genecore.foundation.gene.Genome;

/**
 * Cycle-based mutagen chamber state machine.
 *
 * <p>Rules implemented here: a cycle is a fixed number of ticks ({@link MutagenesisMode#cycleTicks()});
 * only when a cycle completes is one mutation roll performed; the roll uses the registered gene
 * pool only; the player may pause, resume or stop at any moment (stopping clears cycle progress so
 * a protected result cannot be changed while stopped); active mode consumes one mutagen dose per
 * completed cycle and pauses when no dose remains. The chamber never takes biome, temperature,
 * light or rarity inputs.</p>
 */
public final class MutagenesisChamber {
    public static final String REASON_OK = "ok";
    public static final String REASON_ALREADY_RUNNING = "already_running";
    public static final String REASON_NO_MUTAGEN = "no_mutagen";
    public static final String REASON_INVALID_TARGET = "invalid_target";

    private MutagenesisChamber() {
    }

    public record StartResult(boolean accepted, String reason, MutagenesisState state) {
        public StartResult {
            reason = reason == null ? "" : reason;
            state = state == null ? MutagenesisState.INITIAL : state;
        }
    }

    public record TickResult(MutagenesisState state, MutagenesisEngine.Outcome outcome, boolean cycleCompleted) {
        public boolean mutated() {
            return this.outcome != null && this.outcome.mutated();
        }
    }

    public static StartResult start(MutagenesisState current, MutagenesisMode mode, MutationTargetType targetType,
            int mutagenDoses) {
        MutagenesisState state = current == null ? MutagenesisState.INITIAL : current;
        if (state.running()) {
            return new StartResult(false, REASON_ALREADY_RUNNING, state);
        }
        MutagenesisMode safeMode = mode == null ? MutagenesisMode.CYCLE : mode;
        MutationTargetType safeTarget = targetType == null ? MutationTargetType.LIVE_ANIMAL : targetType;
        if (safeTarget == MutationTargetType.LIVE_ANIMAL && state.targetType() != safeTarget && state.stopped()) {
            // target type is chosen when the chamber is stopped; a mismatch is rejected by the caller
        }
        int doses = Math.max(0, mutagenDoses);
        if (safeMode == MutagenesisMode.ACTIVE && doses <= 0) {
            return new StartResult(false, REASON_NO_MUTAGEN, state);
        }
        // Paused state resumes with its current mode/progress; a new start chooses the new parameters.
        if (state.paused()) {
            MutagenesisState resumed = new MutagenesisState(state.schemaVersion(), MutagenesisPhase.RUNNING,
                    state.mode(), state.targetType(), state.progressTicks(), state.cyclesCompleted(),
                    state.mutationCount(), state.activeCyclesRemaining(), state.lastMutationGene(),
                    state.lastCycleMutated(), state.sequence(), state.history());
            return new StartResult(true, REASON_OK, resumed);
        }
        MutagenesisState started = new MutagenesisState(state.schemaVersion(), MutagenesisPhase.RUNNING, safeMode,
                safeTarget, 0, state.cyclesCompleted(), state.mutationCount(),
                safeMode == MutagenesisMode.ACTIVE ? doses : 0, state.lastMutationGene(),
                state.lastCycleMutated(), state.sequence(), state.history());
        return new StartResult(true, REASON_OK, started);
    }

    public static MutagenesisState pause(MutagenesisState current) {
        if (current == null || !current.running()) {
            return current == null ? MutagenesisState.INITIAL : current;
        }
        return current.withPhase(MutagenesisPhase.PAUSED);
    }

    public static MutagenesisState resume(MutagenesisState current) {
        if (current == null || !current.paused()) {
            return current == null ? MutagenesisState.INITIAL : current;
        }
        if (current.mode() == MutagenesisMode.ACTIVE && current.activeCyclesRemaining() <= 0) {
            return current;
        }
        return current.withPhase(MutagenesisPhase.RUNNING);
    }

    /** Stops the chamber and clears partial cycle progress; completed history is kept. */
    public static MutagenesisState stop(MutagenesisState current) {
        if (current == null) {
            return MutagenesisState.INITIAL;
        }
        return new MutagenesisState(current.schemaVersion(), MutagenesisPhase.STOPPED, current.mode(),
                current.targetType(), 0, current.cyclesCompleted(), current.mutationCount(), 0,
                current.lastMutationGene(),
                current.lastCycleMutated(), current.sequence(), current.history());
    }

    /** Adds active-mutagen doses while stopped or paused (does not start the chamber by itself). */
    public static MutagenesisState addMutagen(MutagenesisState current, int doses) {
        MutagenesisState state = current == null ? MutagenesisState.INITIAL : current;
        int added = Math.max(0, doses);
        if (added == 0) {
            return state;
        }
        return new MutagenesisState(state.schemaVersion(), state.phase(), state.mode(), state.targetType(),
                state.progressTicks(), state.cyclesCompleted(), state.mutationCount(),
                state.activeCyclesRemaining() + added, state.lastMutationGene(),
                state.lastCycleMutated(), state.sequence(), state.history());
    }

    /**
     * Advances the chamber by one tick. When the current cycle finishes, one mutation roll is
     * performed against {@code genome} (which must be the target's current genome).
     */
    public static TickResult tick(MutagenesisState current, String speciesId, Genome genome, MutationRandom random) {
        MutagenesisState state = current == null ? MutagenesisState.INITIAL : current;
        if (!state.running()) {
            return new TickResult(state, null, false);
        }
        int nextProgress = state.progressTicks() + 1;
        if (nextProgress < state.mode().cycleTicks()) {
            return new TickResult(state.withProgress(nextProgress), null, false);
        }
        MutagenesisEngine.Outcome outcome = MutagenesisEngine.roll(speciesId, genome, state.mode().source(),
                state.targetType(), random);
        long seq = state.sequence();
        int mutations = state.mutationCount();
        String lastGene = state.lastMutationGene();
        List<MutationEvent> history = new ArrayList<>(state.history());
        int cycles = state.cyclesCompleted() + 1;
        boolean mutated = outcome.mutated();
        if (mutated) {
            seq++;
            mutations++;
            lastGene = outcome.geneId();
            history.add(new MutationEvent(com.genecore.foundation.core.FoundationVersion.MUTAGENESIS_SCHEMA,
                    seq, state.mode().source().id(), state.targetType().name(), lastGene, cycles));
            if (history.size() > MutagenesisState.MAX_HISTORY) {
                history = new ArrayList<>(history.subList(history.size() - MutagenesisState.MAX_HISTORY,
                        history.size()));
            }
        }
        int remaining = state.activeCyclesRemaining();
        MutagenesisPhase phase = MutagenesisPhase.RUNNING;
        if (state.mode() == MutagenesisMode.ACTIVE) {
            remaining = Math.max(0, remaining - 1);
            if (remaining <= 0) {
                phase = MutagenesisPhase.PAUSED;
            }
        }
        MutagenesisState next = new MutagenesisState(state.schemaVersion(), phase, state.mode(), state.targetType(),
                0, cycles, mutations, remaining, lastGene, mutated, seq, history);
        return new TickResult(next, outcome, true);
    }

    /** Observable mutation history, newest last. */
    public static List<MutationEvent> observe(MutagenesisState state) {
        return state == null ? List.of() : state.history();
    }
}
