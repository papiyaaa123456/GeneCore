package com.genecore.foundation.runtime;

import java.util.Optional;
import java.util.UUID;

import com.genecore.foundation.animal.AnimalData;
import com.genecore.foundation.animal.GrowthStageId;
import com.genecore.foundation.core.ProductionState;
import com.genecore.foundation.expression.ExpressionInput;
import com.genecore.foundation.expression.ExpressionResult;
import com.genecore.foundation.phenotype.PhenotypeResolver;
import com.genecore.foundation.phenotype.ResolvedPhenotype;
import com.genecore.foundation.production.ChamberLocation;
import com.genecore.foundation.production.HostedAnimalData;
import com.genecore.foundation.production.HostingRegistry;
import com.genecore.foundation.production.ProductionEnvironment;
import com.genecore.foundation.production.ProductionSettlement;
import com.genecore.genecore.ExpressionEngine;
import com.genecore.genecore.GeneticProfile;
import com.genecore.genecore.GrowthStage;
import com.genecore.registry.ModAttachments;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;

/**
 * Data-hosting service for production chambers (Stage 19: hosting interface + data layer only; the
 * chamber block itself and the lightweight display model arrive with the production block stage).
 *
 * <p>Hosting protocol:</p>
 * <ol>
 *   <li>capture the animal's complete {@link AnimalData} (biological unique id, genome, growth,
 *       combination, mutation trace, individual production state from {@link HostedAnimalStore});</li>
 *   <li>reserve the chamber in the authoritative {@link HostingRegistry} (rejects duplicate unique
 *       ids and occupied chambers);</li>
 *   <li>flush the world {@link HostedAnimalStore} to disk, and only after the save succeeded remove
 *       the original world entity (the entity stays alive in the world when anything fails);</li>
 *   <li>while hosted, the original entity does not exist in any level (no AI, pathfinding,
 *       collision or entity tick); the chamber only keeps the record;</li>
 *   <li>release removes the record (persisted) first, then recreates the original individual from
 *       its record - same UUID, same genome/combination/mutation trace, same growth stage
 *       and expression version - and re-hosts the record if spawning fails.</li>
 * </ol>
 */
public final class HostingService {
    public enum Status {
        OK,
        /** Entity carries no genetic profile (or an empty one). */
        NOT_GENETIC_ANIMAL,
        /** Hosted record is missing its individual id / UUID. */
        INVALID,
        /** The same biological unique id already exists (hosted elsewhere or live in the level). */
        DUPLICATE_UUID,
        /** The target chamber already hosts another animal. */
        CHAMBER_OCCUPIED,
        /** The store could not be written to disk; the animal was not removed from the world. */
        PERSIST_FAILED,
        /** No hosted animal at this chamber. */
        NOT_FOUND,
        /** The entity could not be recreated (unknown species, spawn refused...); record kept. */
        SPAWN_FAILED
    }

    public record Outcome(Status status, String individualId) {
        public boolean ok() {
            return this.status == Status.OK;
        }
    }

    static {
        // Ensure the built-in gene library is present before any hosted animal is settled.
        com.genecore.genecore.GeneCatalog.all();
    }

    private HostingService() {
    }

    /** Stable chamber address of a block position in a dimension. */
    public static ChamberLocation chamberOf(ServerLevel level, BlockPos pos) {
        return ChamberLocation.of(level.dimension().location().toString(), pos.getX(), pos.getY(), pos.getZ());
    }

    public static boolean isHosted(ServerLevel level, BlockPos pos) {
        return HostedAnimalStore.get(level).registry().get(chamberOf(level, pos)) != null;
    }

    public static HostedAnimalData recordAt(ServerLevel level, BlockPos pos) {
        return HostedAnimalStore.get(level).registry().get(chamberOf(level, pos));
    }

    public static int hostedCount(ServerLevel level) {
        return HostedAnimalStore.get(level).registry().size();
    }

    /**
     * Hosts the given genetic animal in the chamber at {@code pos}. Never removes the entity unless
     * the complete record has been persisted successfully.
     */
    public static Outcome host(ServerLevel level, BlockPos pos, LivingEntity entity) {
        if (level == null || pos == null || entity == null) {
            return new Outcome(Status.INVALID, "");
        }
        if (!entity.hasData(ModAttachments.GENETIC_PROFILE.get())) {
            return new Outcome(Status.NOT_GENETIC_ANIMAL, "");
        }
        GeneticProfile profile = entity.getData(ModAttachments.GENETIC_PROFILE.get());
        if (profile.isEmpty()) {
            return new Outcome(Status.NOT_GENETIC_ANIMAL, "");
        }
        AnimalDataService.ensureIdentity(entity, profile);
        String individualId = profile.individualId();
        ChamberLocation chamber = chamberOf(level, pos);
        HostedAnimalStore store = HostedAnimalStore.get(level);

        // Individual production progress follows the animal across host -> release -> host.
        ProductionState remembered = store.productionStateOf(individualId);
        AnimalData animal = AnimalDataService.toAnimalData(entity, profile, remembered);
        HostedAnimalData record = HostedAnimalData.of(chamber, animal, level.getGameTime());

        HostingRegistry.HostResult reserved = store.registry().tryHost(chamber, record);
        if (!reserved.ok()) {
            Status status = switch (reserved.status()) {
                case DUPLICATE_UUID -> Status.DUPLICATE_UUID;
                case CHAMBER_OCCUPIED -> Status.CHAMBER_OCCUPIED;
                default -> Status.INVALID;
            };
            return new Outcome(status, individualId);
        }
        // Persist first: only after the save succeeded the world entity is removed.
        try {
            store.rememberProductionState(individualId, remembered);
            HostedAnimalStore.flush(store, level.getServer());
        } catch (RuntimeException saveFailure) {
            store.registry().release(chamber);
            store.setDirty();
            return new Outcome(Status.PERSIST_FAILED, individualId);
        }
        if (store.registry().get(chamber) == null) {
            // Store changed underneath us; keep the world entity.
            return new Outcome(Status.PERSIST_FAILED, individualId);
        }
        entity.discard();
        return new Outcome(Status.OK, individualId);
    }

    /**
     * Stage 20: hosts an already recorded {@link AnimalData} (from a bio sample container) without a
     * live entity. The individual id must be a valid UUID that is not currently alive in the level
     * and not hosted in another chamber. The record is persisted before this method returns OK.
     */
    public static Outcome hostData(ServerLevel level, BlockPos pos, AnimalData animal) {
        if (level == null || pos == null || animal == null || animal.individualId().isEmpty()) {
            return new Outcome(Status.INVALID, animal == null ? "" : animal.individualId());
        }
        UUID uuid;
        try {
            uuid = UUID.fromString(animal.individualId());
        } catch (IllegalArgumentException notUuid) {
            return new Outcome(Status.INVALID, animal.individualId());
        }
        if (level.getEntity(uuid) != null) {
            return new Outcome(Status.DUPLICATE_UUID, animal.individualId());
        }
        ChamberLocation chamber = chamberOf(level, pos);
        HostedAnimalStore store = HostedAnimalStore.get(level);
        HostedAnimalData record = HostedAnimalData.of(chamber, animal, level.getGameTime());
        HostingRegistry.HostResult reserved = store.registry().tryHost(chamber, record);
        if (!reserved.ok()) {
            Status status = switch (reserved.status()) {
                case DUPLICATE_UUID -> Status.DUPLICATE_UUID;
                case CHAMBER_OCCUPIED -> Status.CHAMBER_OCCUPIED;
                default -> Status.INVALID;
            };
            return new Outcome(status, animal.individualId());
        }
        try {
            store.rememberProductionState(animal.individualId(), animal.productionState());
            HostedAnimalStore.flush(store, level.getServer());
        } catch (RuntimeException saveFailure) {
            store.registry().release(chamber);
            store.setDirty();
            return new Outcome(Status.PERSIST_FAILED, animal.individualId());
        }
        if (store.registry().get(chamber) == null) {
            return new Outcome(Status.PERSIST_FAILED, animal.individualId());
        }
        return new Outcome(Status.OK, animal.individualId());
    }

    public record ExtractResult(Status status, AnimalData animal) {
        public boolean ok() {
            return this.status == Status.OK && this.animal != null;
        }
    }

    /**
     * Removes the hosted record and returns its complete animal data (used when the chamber block
     * is broken and the animal cannot be spawned into the world, so the player receives a filled
     * bio container instead of silently losing the individual).
     */
    public static ExtractResult extractToItem(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) {
            return new ExtractResult(Status.INVALID, null);
        }
        HostedAnimalStore store = HostedAnimalStore.get(level);
        ChamberLocation chamber = chamberOf(level, pos);
        HostedAnimalData record = store.registry().get(chamber);
        if (record == null) {
            return new ExtractResult(Status.NOT_FOUND, null);
        }
        HostedAnimalData removed = store.registry().release(chamber);
        if (removed == null) {
            return new ExtractResult(Status.NOT_FOUND, null);
        }
        try {
            store.setDirty();
            HostedAnimalStore.flush(store, level.getServer());
        } catch (RuntimeException saveFailure) {
            store.registry().tryHost(chamber, record);
            store.setDirty();
            return new ExtractResult(Status.PERSIST_FAILED, null);
        }
        return new ExtractResult(Status.OK, removed.animal());
    }

    /**
     * Spawns a standalone individual restored from a unified record (mating chamber offspring or
     * parent release, bio container release). Refuses when the UUID is already alive.
     */
    public static Outcome spawnIndividual(ServerLevel level, AnimalData animal, Vec3 spawn) {
        if (level == null || animal == null || spawn == null || animal.individualId().isEmpty()) {
            return new Outcome(Status.INVALID, animal == null ? "" : animal.individualId());
        }
        UUID uuid;
        try {
            uuid = UUID.fromString(animal.individualId());
        } catch (IllegalArgumentException notUuid) {
            return new Outcome(Status.INVALID, animal.individualId());
        }
        if (level.getEntity(uuid) != null) {
            return new Outcome(Status.DUPLICATE_UUID, animal.individualId());
        }
        LivingEntity restored = createEntity(level, animal, uuid, spawn);
        if (restored == null || !level.addFreshEntity(restored)) {
            if (restored != null) {
                restored.discard();
            }
            return new Outcome(Status.SPAWN_FAILED, animal.individualId());
        }
        GeneticProfile profile = restored.getData(ModAttachments.GENETIC_PROFILE.get());
        ExpressionEngine.refresh(restored, profile, true);
        restored.setHealth(restored.getMaxHealth());
        restored.syncData(ModAttachments.GENETIC_PROFILE.get());
        return new Outcome(Status.OK, animal.individualId());
    }

    /**
     * Releases the animal hosted at {@code pos} back into the world at the default position above
     * the chamber block.
     */
    public static Outcome release(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) {
            return new Outcome(Status.INVALID, "");
        }
        return releaseAt(level, chamberOf(level, pos), Vec3.atBottomCenterOf(pos.above()));
    }

    /**
     * Evacuates a hosted animal when the chamber block is broken: the animal is released at
     * {@code spawnPos} (never silently lost). If spawning fails the hosted record is kept.
     */
    public static Outcome evacuate(ServerLevel level, BlockPos chamberPos, BlockPos spawnPos) {
        if (level == null || chamberPos == null || spawnPos == null) {
            return new Outcome(Status.INVALID, "");
        }
        return releaseAt(level, chamberOf(level, chamberPos), Vec3.atBottomCenterOf(spawnPos));
    }

    private static Outcome releaseAt(ServerLevel level, ChamberLocation chamber, Vec3 spawn) {
        HostedAnimalStore store = HostedAnimalStore.get(level);
        HostedAnimalData record = store.registry().get(chamber);
        if (record == null) {
            return new Outcome(Status.NOT_FOUND, "");
        }
        AnimalData animal = record.animal();
        String individualId = animal.individualId();
        UUID uuid;
        try {
            uuid = UUID.fromString(individualId);
        } catch (IllegalArgumentException notUuid) {
            return new Outcome(Status.INVALID, individualId);
        }
        // One biological id never exists twice: a live entity with this UUID blocks the release.
        if (level.getEntity(uuid) != null) {
            return new Outcome(Status.DUPLICATE_UUID, individualId);
        }

        // Remove + persist the hosted record first, so a crash can never duplicate the animal.
        HostedAnimalData removed = store.registry().release(chamber);
        if (removed == null) {
            return new Outcome(Status.NOT_FOUND, individualId);
        }
        store.rememberProductionState(individualId, animal.productionState());
        HostedAnimalStore.flush(store, level.getServer());

        LivingEntity restored = createEntity(level, animal, uuid, spawn);
        if (restored == null || !level.addFreshEntity(restored)) {
            if (restored != null) {
                restored.discard();
            }
            // Roll back: put the individual back into the chamber so it is never lost.
            store.registry().tryHost(chamber, record);
            HostedAnimalStore.flush(store, level.getServer());
            return new Outcome(Status.SPAWN_FAILED, individualId);
        }
        GeneticProfile profile = restored.getData(ModAttachments.GENETIC_PROFILE.get());
        ExpressionEngine.refresh(restored, profile, true);
        restored.setHealth(restored.getMaxHealth());
        restored.syncData(ModAttachments.GENETIC_PROFILE.get());
        return new Outcome(Status.OK, individualId);
    }

    public static LivingEntity createEntity(ServerLevel level, AnimalData animal, UUID uuid, Vec3 spawn) {
        ResourceLocation key = ResourceLocation.tryParse(animal.speciesId());
        if (key == null) {
            return null;
        }
        Optional<EntityType<?>> type = BuiltInRegistries.ENTITY_TYPE.getOptional(key);
        if (type.isEmpty()) {
            return null;
        }
        Entity created = type.get().create(level);
        if (!(created instanceof LivingEntity living)) {
            if (created != null) {
                created.discard();
            }
            return null;
        }
        // Same biological identity: original UUID, original persisted genetic profile.
        living.setUUID(uuid);
        living.moveTo(spawn.x, spawn.y, spawn.z, living.getYRot(), living.getXRot());
        living.setData(ModAttachments.GENETIC_PROFILE.get(), AnimalDataService.restoreProfile(animal));
        if (living instanceof AgeableMob ageable) {
            applyGrowthStage(ageable, animal.growthStage());
        }
        AnimalDataService.ensureIdentity(living, living.getData(ModAttachments.GENETIC_PROFILE.get()));
        return living;
    }

    /** Rebuilds the vanilla age field from the stored growth stage (same stage boundaries). */
    private static void applyGrowthStage(AgeableMob ageable, String stage) {
        switch (GrowthStageId.normalize(stage)) {
            case GrowthStageId.JUVENILE -> {
                ageable.setBaby(true);
                ageable.setAge(GrowthStage.BABY_START_AGE + 4000);
            }
            case GrowthStageId.ADOLESCENT -> {
                ageable.setBaby(true);
                ageable.setAge(GrowthStage.ADOLESCENT_START_AGE + 2000);
            }
            default -> {
                ageable.setBaby(false);
                ageable.setAge(0);
            }
        }
    }

    /**
     * Samples the chamber surroundings for settlement. Energy and nutrient inputs are supplied by
     * the chamber block once it exists; until then callers pass them in.
     */
    public static ProductionEnvironment sampleEnvironment(ServerLevel level, BlockPos pos, boolean powered,
            int nutrientUnits) {
        return sampleEnvironment(level, pos, powered, nutrientUnits, 64);
    }

    /** Samples the chamber surroundings including the chamber's water buffer. */
    public static ProductionEnvironment sampleEnvironment(ServerLevel level, BlockPos pos, boolean powered,
            int nutrientUnits, int waterUnits) {
        int blockLight = level.getBrightness(LightLayer.BLOCK, pos);
        float temperature = level.getBiome(pos).value().getBaseTemperature();
        boolean night = level.isNight();
        return new ProductionEnvironment(powered, nutrientUnits, blockLight, temperature, night, waterUnits);
    }

    /**
     * Event-driven settlement of the animal hosted at {@code pos}. Never simulates metabolism per
     * tick: elapsed game time since the stored clock is converted into whole cycles.
     */
    public static ProductionSettlement.Result settle(ServerLevel level, BlockPos pos, ProductionEnvironment environment) {
        if (level == null || pos == null) {
            return null;
        }
        HostedAnimalStore store = HostedAnimalStore.get(level);
        HostedAnimalData record = store.registry().get(chamberOf(level, pos));
        if (record == null) {
            return null;
        }
        return settleRecord(store, record, environment, level.getGameTime());
    }

    /** Settles one hosted record and writes the new production state back to the store. */
    public static ProductionSettlement.Result settleRecord(HostedAnimalStore store, HostedAnimalData record,
            ProductionEnvironment environment, long nowGameTime) {
        AnimalData animal = record.animal();
        ExpressionInput input = new ExpressionInput(animal.speciesId(), animal.genome(), animal.growthStage(),
                animal.growthFactor(), animal.combinationId(), animal.expressionVersion());
        ExpressionResult expression = AnimalData.deriveExpression(animal.speciesId(), animal.genome(),
                animal.growthStage(), animal.growthFactor(), animal.combinationId(), animal.expressionVersion());
        ResolvedPhenotype phenotype = PhenotypeResolver.resolve(input, expression);
        ProductionSettlement.Result result = ProductionSettlement.settle(animal, expression, phenotype, environment,
                nowGameTime);
        ProductionState before = animal.productionState();
        ProductionState after = result.newState();
        if (!after.equals(before)) {
            store.registry().update(record.chamber(), record.withAnimal(animal.withProductionState(after)));
            store.rememberProductionState(animal.individualId(), after);
            store.setDirty();
        }
        return result;
    }
}
