package com.genecore.foundation.mutation;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import com.genecore.foundation.core.FoundationVersion;

/**
 * Persistent state of one mutagen chamber. The state never stores mutation directions, environment
 * requirements or rarity tables - only progress, mode, target type and the observed history.
 */
public record MutagenesisState(int schemaVersion, MutagenesisPhase phase, MutagenesisMode mode,
        MutationTargetType targetType, int progressTicks, int cyclesCompleted, int mutationCount,
        int activeCyclesRemaining, String lastMutationGene,
        boolean lastCycleMutated, long sequence, List<MutationEvent> history) {

    public static final int MAX_HISTORY = 32;
    public static final MutagenesisState INITIAL = new MutagenesisState(FoundationVersion.MUTAGENESIS_SCHEMA,
            MutagenesisPhase.STOPPED, MutagenesisMode.CYCLE, MutationTargetType.LIVE_ANIMAL, 0, 0, 0, 0, "",
            false, 0L, List.of());

    public static final Codec<MutagenesisState> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.INT.optionalFieldOf("schema", FoundationVersion.MUTAGENESIS_SCHEMA)
                    .forGetter(MutagenesisState::schemaVersion),
            Codec.STRING.optionalFieldOf("phase", MutagenesisPhase.STOPPED.name())
                    .forGetter(state -> state.phase().name()),
            Codec.STRING.optionalFieldOf("mode", MutagenesisMode.CYCLE.name())
                    .forGetter(state -> state.mode().name()),
            Codec.STRING.optionalFieldOf("target", MutationTargetType.LIVE_ANIMAL.name())
                    .forGetter(state -> state.targetType().name()),
            Codec.INT.optionalFieldOf("progress", 0).forGetter(MutagenesisState::progressTicks),
            Codec.INT.optionalFieldOf("cycles", 0).forGetter(MutagenesisState::cyclesCompleted),
            Codec.INT.optionalFieldOf("mutations", 0).forGetter(MutagenesisState::mutationCount),
            Codec.INT.optionalFieldOf("active_remaining", 0).forGetter(MutagenesisState::activeCyclesRemaining),
            Codec.STRING.optionalFieldOf("last_gene", "").forGetter(MutagenesisState::lastMutationGene),
            Codec.BOOL.optionalFieldOf("last_mutated", false).forGetter(MutagenesisState::lastCycleMutated),
            Codec.LONG.optionalFieldOf("sequence", 0L).forGetter(MutagenesisState::sequence),
            MutationEvent.CODEC.listOf().optionalFieldOf("history", List.of())
                    .forGetter(MutagenesisState::history)
    ).apply(inst, (schema, phase, mode, target, progress, cycles, mutations, activeRemaining, lastGene,
            lastMutated, sequence, history) -> new MutagenesisState(schema,
                    MutagenesisPhase.byName(phase), MutagenesisMode.byName(mode), MutationTargetType.byName(target),
                    progress, cycles, mutations, activeRemaining, lastGene, lastMutated, sequence,
                    history)));

    public MutagenesisState {
        schemaVersion = schemaVersion <= 0 ? FoundationVersion.MUTAGENESIS_SCHEMA : schemaVersion;
        phase = phase == null ? MutagenesisPhase.STOPPED : phase;
        mode = mode == null ? MutagenesisMode.CYCLE : mode;
        targetType = targetType == null ? MutationTargetType.LIVE_ANIMAL : targetType;
        progressTicks = Math.max(0, progressTicks);
        cyclesCompleted = Math.max(0, cyclesCompleted);
        mutationCount = Math.max(0, mutationCount);
        activeCyclesRemaining = Math.max(0, activeCyclesRemaining);
        lastMutationGene = lastMutationGene == null ? "" : lastMutationGene.trim();
        sequence = Math.max(0L, sequence);
        if (history == null || history.isEmpty()) {
            history = List.of();
        } else {
            List<MutationEvent> copy = new ArrayList<>(history);
            if (copy.size() > MAX_HISTORY) {
                copy = new ArrayList<>(copy.subList(copy.size() - MAX_HISTORY, copy.size()));
            }
            history = List.copyOf(copy);
        }
    }

    public boolean running() {
        return this.phase == MutagenesisPhase.RUNNING;
    }

    public boolean paused() {
        return this.phase == MutagenesisPhase.PAUSED;
    }

    public boolean stopped() {
        return this.phase == MutagenesisPhase.STOPPED;
    }

    public int cycleTicks() {
        return this.mode.cycleTicks();
    }

    public MutagenesisState withPhase(MutagenesisPhase newPhase) {
        return new MutagenesisState(this.schemaVersion, newPhase, this.mode, this.targetType, this.progressTicks,
                this.cyclesCompleted, this.mutationCount, this.activeCyclesRemaining, this.lastMutationGene,
                this.lastCycleMutated, this.sequence,
                this.history);
    }

    public MutagenesisState withProgress(int progress) {
        return new MutagenesisState(this.schemaVersion, this.phase, this.mode, this.targetType, progress,
                this.cyclesCompleted, this.mutationCount, this.activeCyclesRemaining, this.lastMutationGene,
                this.lastCycleMutated, this.sequence,
                this.history);
    }
}
