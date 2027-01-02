package com.genecore.genecore;

import com.genecore.config.MutantVariantConfig;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * Compatibility facade retained for API 1.x callers. Stage 02 removed the old species-hardcoded
 * ability implementation from this class; all live execution goes through
 * {@link AbilityExecutionSystem}. New code should use the ability system directly.
 */
@Deprecated
public final class MutantVariantEffects {
    private MutantVariantEffects() {
    }

    /** Delegates to the unified scheduler; GeneCoreEvents no longer calls this (ExpressionEngine does). */
    @Deprecated
    public static void tick(LivingEntity living, GeneticProfile profile, ServerLevel level) {
        if (living == null || profile == null || level == null || level.isClientSide) {
            return;
        }
        AbilityExecutionSystem.tick(living, profile);
    }

    public static boolean isLuminousNight(ServerLevel level, LivingEntity living) {
        return level != null && living != null && level.isNight()
                && level.getMaxLocalRawBrightness(living.blockPosition())
                        <= MutantVariantConfig.settings().luminousMaxBlockLight();
    }

    public static boolean isColdEnvironment(ServerLevel level, LivingEntity living) {
        return level != null && living != null && level.getBiome(living.blockPosition()).value().getBaseTemperature()
                <= MutantVariantConfig.settings().frostMaxBiomeTemperature();
    }

    /**
     * Delegates the old manual entry to the unified event dispatcher. The returned amount is no
     * longer computed here; callers that need the reflected value should read ability diagnostics.
     */
    @Deprecated
    public static float reflectMeleeDamage(LivingEntity victim, GeneticProfile profile,
            LivingIncomingDamageEvent event, ServerLevel level) {
        if (victim == null || profile == null || event == null || level == null || level.isClientSide()) {
            return 0.0F;
        }
        AbilityExecutionSystem.handleEvent("incoming_damage", victim, profile, event, java.util.Map.of());
        return 0.0F;
    }

    /** Compatibility helper used by old source checks/tests. */
    @Deprecated
    public static boolean canExecuteLegacy(LivingEntity entity, GeneticProfile profile, String abilityId) {
        return PhenotypeRuntime.canExecute(entity, profile, abilityId);
    }
}
