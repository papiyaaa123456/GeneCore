package com.genecore.foundation.breeding;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import com.genecore.foundation.animal.AnimalData;
import com.genecore.foundation.core.FoundationVersion;

/**
 * Persistent state of one mating chamber: two hosted parents, cycle progress, cooldowns, food units
 * and a bounded queue of produced offspring (newborn {@link AnimalData} waiting for safe release).
 */
public record MatingChamberState(int schemaVersion, AnimalData parentA, AnimalData parentB, int progressTicks,
        int cooldownA, int cooldownB, int foodUnits, List<AnimalData> offspring, int cyclesCompleted,
        int mutationsObtained) {

    public static final MatingChamberState EMPTY = new MatingChamberState(FoundationVersion.MATING_CHAMBER_SCHEMA,
            AnimalData.empty(), AnimalData.empty(), 0, 0, 0, 0, List.of(), 0, 0);

    public static final Codec<MatingChamberState> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.INT.optionalFieldOf("schema", FoundationVersion.MATING_CHAMBER_SCHEMA)
                    .forGetter(MatingChamberState::schemaVersion),
            AnimalData.CODEC.optionalFieldOf("parent_a", AnimalData.empty()).forGetter(MatingChamberState::parentA),
            AnimalData.CODEC.optionalFieldOf("parent_b", AnimalData.empty()).forGetter(MatingChamberState::parentB),
            Codec.INT.optionalFieldOf("progress", 0).forGetter(MatingChamberState::progressTicks),
            Codec.INT.optionalFieldOf("cooldown_a", 0).forGetter(MatingChamberState::cooldownA),
            Codec.INT.optionalFieldOf("cooldown_b", 0).forGetter(MatingChamberState::cooldownB),
            Codec.INT.optionalFieldOf("food", 0).forGetter(MatingChamberState::foodUnits),
            AnimalData.CODEC.listOf().optionalFieldOf("offspring", List.of())
                    .forGetter(MatingChamberState::offspring),
            Codec.INT.optionalFieldOf("cycles", 0).forGetter(MatingChamberState::cyclesCompleted),
            Codec.INT.optionalFieldOf("mutations", 0).forGetter(MatingChamberState::mutationsObtained)
    ).apply(inst, MatingChamberState::new));

    public MatingChamberState {
        schemaVersion = schemaVersion <= 0 ? FoundationVersion.MATING_CHAMBER_SCHEMA : schemaVersion;
        parentA = parentA == null ? AnimalData.empty() : parentA;
        parentB = parentB == null ? AnimalData.empty() : parentB;
        progressTicks = Math.max(0, progressTicks);
        cooldownA = Math.max(0, cooldownA);
        cooldownB = Math.max(0, cooldownB);
        foodUnits = Math.max(0, foodUnits);
        if (offspring == null || offspring.isEmpty()) {
            offspring = List.of();
        } else {
            List<AnimalData> copy = new ArrayList<>(offspring);
            if (copy.size() > BreedingRules.MAX_OFFSPRING) {
                copy = new ArrayList<>(copy.subList(0, BreedingRules.MAX_OFFSPRING));
            }
            offspring = List.copyOf(copy);
        }
        cyclesCompleted = Math.max(0, cyclesCompleted);
        mutationsObtained = Math.max(0, mutationsObtained);
    }

    public boolean hasParentA() {
        return this.parentA.hasIndividualId();
    }

    public boolean hasParentB() {
        return this.parentB.hasIndividualId();
    }

    public boolean hasBothParents() {
        return this.hasParentA() && this.hasParentB();
    }

    public MatingChamberState withParents(AnimalData a, AnimalData b) {
        return new MatingChamberState(this.schemaVersion, a, b, 0, this.cooldownA, this.cooldownB, this.foodUnits,
                this.offspring, this.cyclesCompleted, this.mutationsObtained);
    }

    public MatingChamberState withParentA(AnimalData a) {
        return new MatingChamberState(this.schemaVersion, a, this.parentB, this.progressTicks, this.cooldownA,
                this.cooldownB, this.foodUnits, this.offspring, this.cyclesCompleted, this.mutationsObtained);
    }

    public MatingChamberState withParentB(AnimalData b) {
        return new MatingChamberState(this.schemaVersion, this.parentA, b, this.progressTicks, this.cooldownA,
                this.cooldownB, this.foodUnits, this.offspring, this.cyclesCompleted, this.mutationsObtained);
    }

    public MatingChamberState withFood(int newFoodUnits) {
        return new MatingChamberState(this.schemaVersion, this.parentA, this.parentB, this.progressTicks,
                this.cooldownA, this.cooldownB, newFoodUnits, this.offspring, this.cyclesCompleted,
                this.mutationsObtained);
    }

    public MatingChamberState withProgress(int newProgress) {
        return new MatingChamberState(this.schemaVersion, this.parentA, this.parentB, newProgress, this.cooldownA,
                this.cooldownB, this.foodUnits, this.offspring, this.cyclesCompleted, this.mutationsObtained);
    }

    public MatingChamberState withCooldowns(int newA, int newB) {
        return new MatingChamberState(this.schemaVersion, this.parentA, this.parentB, this.progressTicks, newA,
                newB, this.foodUnits, this.offspring, this.cyclesCompleted, this.mutationsObtained);
    }

    public MatingChamberState withOffspring(List<AnimalData> newOffspring) {
        return new MatingChamberState(this.schemaVersion, this.parentA, this.parentB, this.progressTicks,
                this.cooldownA, this.cooldownB, this.foodUnits, newOffspring, this.cyclesCompleted,
                this.mutationsObtained);
    }
}
