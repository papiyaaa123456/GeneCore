package com.genecore.foundation.runtime;

import java.util.ArrayList;
import java.util.List;

import com.genecore.foundation.animal.AnimalData;
import com.genecore.foundation.animal.GrowthStageId;
import com.genecore.foundation.core.FoundationVersion;
import com.genecore.foundation.core.ProductionState;
import com.genecore.foundation.expression.ExpressionInput;
import com.genecore.foundation.gene.GeneAllele;
import com.genecore.genecore.GeneticProfile;
import com.genecore.genecore.GeneInstance;
import com.genecore.genecore.GrowthStage;
import com.genecore.genecore.GrowthSystem;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * Runtime adapter between a live entity + its {@link GeneticProfile} attachment and the unified
 * foundation animal record ({@link AnimalData}).
 *
 * <p>Identity rule: the entity UUID is the biological unique id. The first time a genetic entity is
 * seen (join / first refresh) the id is bound into the persisted profile; if a copied entity gets a
 * new UUID (death copy, spawning) the id is re-bound to the new UUID, so one biological id never
 * refers to two live entities.</p>
 */
public final class AnimalDataService {
    static {
        // Loading the legacy catalog wires its 48 built-in genes into the unified GeneRegistry
        // (idempotent; in the mod this already happened during item registration).
        com.genecore.genecore.GeneCatalog.all();
    }

    private AnimalDataService() {
    }

    /** Full entity type id, e.g. {@code minecraft:cow}. */
    public static String speciesIdOf(Entity entity) {
        if (entity == null) {
            return "";
        }
        net.minecraft.resources.ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        return key == null ? "" : com.genecore.foundation.adaptation.CreatureAdaptationService
                .runtimeSpeciesId(key.toString());
    }

    /** Growth stage id in the foundation naming ({@code JUVENILE}/{@code ADOLESCENT}/{@code ADULT}). */
    public static String stageIdOf(LivingEntity entity) {
        return GrowthStageId.normalize(stageOf(entity).name());
    }

    public static float growthFactorOf(LivingEntity entity) {
        return stageOf(entity).expressionFactor();
    }

    /**
     * All ageable creatures keep their vanilla age-derived stage, including species without a
     * GeneCore growth profile (pigs, horses, villagers, ...). Non-ageable living entities are
     * always treated as adults.
     */
    public static GrowthStage stageOf(LivingEntity entity) {
        if (entity instanceof AgeableMob ageable) {
            return GrowthStage.fromAge(ageable.getAge());
        }
        return GrowthSystem.stageOrAdult(entity);
    }

    /**
     * Binds the persisted biological unique id to the live entity UUID. Returns the bound id.
     * Callers should persist/sync the profile when the id actually changed.
     */
    public static String ensureIdentity(LivingEntity entity, GeneticProfile profile) {
        if (entity == null || profile == null) {
            return "";
        }
        String uuid = entity.getUUID().toString();
        if (!uuid.equals(profile.individualId())) {
            profile.setIndividualId(uuid);
        }
        return profile.individualId();
    }

    /** Expression evaluation input of a live entity (genome, stage, combination, expression version). */
    public static ExpressionInput expressionInput(LivingEntity entity, GeneticProfile profile) {
        GrowthStage stage = stageOf(entity);
        return ExpressionInput.of(speciesIdOf(entity), profile.genome(), GrowthStageId.normalize(stage.name()),
                stage.expressionFactor(), profile.combinationId(), profile.expressionVersion());
    }

    /** Unified animal record of a live entity with the given individual production state. */
    public static AnimalData toAnimalData(LivingEntity entity, GeneticProfile profile, ProductionState state) {
        ensureIdentity(entity, profile);
        GrowthStage stage = stageOf(entity);
        String stageId = GrowthStageId.normalize(stage.name());
        return AnimalData.ofWithTraits(FoundationVersion.ANIMAL_DATA_SCHEMA, profile.individualId(),
                speciesIdOf(entity), profile.genome(), stageId, stage.expressionFactor(),
                profile.expressionVersion(), profile.combinationId(), profile.combinationSource(),
                profile.mutationCount(), profile.mutationSources(), profile.lastMutationGene(),
                state == null ? ProductionState.INITIAL : state,
                new AnimalData.Traits(profile.personality()));
    }

    public static AnimalData toAnimalData(LivingEntity entity, GeneticProfile profile) {
        return toAnimalData(entity, profile, ProductionState.INITIAL);
    }

    /** Rebuilds a persisted profile from a unified animal record (hosted animal release). */
    public static GeneticProfile restoreProfile(AnimalData data) {
        if (data == null) {
            return new GeneticProfile();
        }
        List<GeneInstance> instances = new ArrayList<>(data.genome().size());
        for (GeneAllele allele : data.genome().alleles()) {
            instances.add(new GeneInstance(allele.geneId(), allele.active()));
        }
        GeneticProfile profile = new GeneticProfile(instances, data.mutationCount(),
                data.mutationSources(), data.lastMutationGene(), data.combinationId(), data.combinationSource(),
                FoundationVersion.GENETIC_PROFILE_SCHEMA, data.individualId(), data.expressionVersion(),
                data.personality().name());
        profile.forceRefresh = true;
        return profile;
    }
}
