package com.genecore.genecore;

import com.genecore.extension.ExtensionPlatform;

import javax.annotation.Nullable;

import com.genecore.registry.ModAttachments;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

/**
 * Stage 8 growth helpers. Growth itself remains the vanilla {@link AgeableMob} age field; this
 * class only derives the three-stage view, keeps a synced stage attachment for client rendering
 * and refreshes attribute bonuses when the logical stage boundary is crossed.
 */
public final class GrowthSystem {
    private GrowthSystem() {
    }

    public static boolean isSupportedSpecies(String speciesId) {
        return GeneCatalog.SPECIES_CHICKEN.equals(speciesId)
                || GeneCatalog.SPECIES_COW.equals(speciesId)
                || GeneCatalog.SPECIES_SHEEP.equals(speciesId)
                || ExtensionPlatform.isSpeciesSupported(speciesId);
    }

    public static boolean isSupportedSpecies(EntityType<?> type) {
        if (type == null) {
            return false;
        }
        ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        return key != null && isSupportedSpecies(key.toString());
    }

    public static boolean isSupportedEntity(Entity entity) {
        return entity != null && isSupportedSpecies(entity.getType());
    }

    /**
     * Logical stage of a supported entity, or null for unsupported species / non-ageable entities.
     * On the logical server the value is always re-derived from the live vanilla age field; on the
     * client it comes from the synced {@code GROWTH_STAGE} attachment with a baby fallback for the
     * first frame before the attachment arrives.
     */
    @Nullable
    public static GrowthStage stageOf(Entity entity) {
        if (!(entity instanceof AgeableMob mob) || !isSupportedSpecies(mob.getType())) {
            return null;
        }
        if (!entity.level().isClientSide()) {
            return GrowthStage.fromAge(mob.getAge());
        }
        if (entity.hasData(ModAttachments.GROWTH_STAGE.get())) {
            return entity.getData(ModAttachments.GROWTH_STAGE.get());
        }
        return mob.isBaby() ? GrowthStage.JUVENILE : GrowthStage.ADULT;
    }

    public static GrowthStage stageOrAdult(Entity entity) {
        GrowthStage stage = stageOf(entity);
        return stage == null ? GrowthStage.ADULT : stage;
    }

    public static float expressionFactor(Entity entity) {
        return stageOrAdult(entity).expressionFactor();
    }

    /** Vanilla growth progress 0..100 (adult or non-growing = 100). */
    public static int growthPercent(int age) {
        if (age >= 0) {
            return 100;
        }
        int total = -GrowthStage.BABY_START_AGE;
        float ratio = (float) (-age) / (float) total;
        int percent = Math.round((1.0F - ratio) * 100.0F);
        // Negative age is still growing; reserve 100% for actual adulthood (age >= 0).
        return Math.max(0, Math.min(99, percent));
    }

    public static int growthPercent(@Nullable Entity entity) {
        if (entity instanceof AgeableMob mob && isSupportedSpecies(mob.getType())) {
            return growthPercent(mob.getAge());
        }
        return 100;
    }

    public static GrowthOrigin originOf(Entity entity, @Nullable GeneticProfile profile) {
        boolean hasGenes = profile != null && !profile.isEmpty();
        return GrowthOrigin.classify(false, hasGenes);
    }

    /**
     * Server-side: syncs the derived stage to the client only when it changed (or first seen), and
     * refreshes the entity's gene attributes on a stage transition. Called on join and from the
     * existing entity tick event; it does not advance or reset the vanilla age.
     */
    public static void syncIfChanged(ServerLevel level, AgeableMob mob) {
        if (!isSupportedSpecies(mob.getType())) {
            return;
        }
        GrowthStage next = GrowthStage.fromAge(mob.getAge());
        GrowthStage current = mob.hasData(ModAttachments.GROWTH_STAGE.get())
                ? mob.getData(ModAttachments.GROWTH_STAGE.get()) : null;
        if (current == next) {
            return;
        }
        mob.setData(ModAttachments.GROWTH_STAGE.get(), next);
        mob.syncData(ModAttachments.GROWTH_STAGE.get());
        if (mob.hasData(ModAttachments.GENETIC_PROFILE.get())) {
            GeneticProfile profile = mob.getData(ModAttachments.GENETIC_PROFILE.get());
            if (!profile.isEmpty()) {
                ExpressionEngine.refresh(mob, profile, true);
            }
        }
    }
}