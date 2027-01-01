package com.genecore.genecore;

import java.util.HashSet;
import java.util.Set;

import com.genecore.config.MutantVariantConfig;
import com.genecore.entities.FrostCrystalSheepEntity;
import com.genecore.entities.LuminousChickenEntity;
import com.genecore.entities.ThornCowEntity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * Server-authoritative Stage 13 variant abilities. All methods are called from the game bus on
 * the logical server only. Periodic effects are throttled by the entity's profile tick counter and
 * configurable intervals; there is no random decision and no world-wide scan.
 */
public final class MutantVariantEffects {
    /**
     * Re-entrancy guard for reflected thorns damage. While a reflection chain is resolving, any
     * further incoming-damage event touching either participant returns before reflecting again,
     * so two thorn cows (or a thorn cow hitting itself through an AoE) can never recurse or loop.
     */
    private static final ThreadLocal<Set<Integer>> REFLECTION_GUARD = ThreadLocal.withInitial(HashSet::new);

    private MutantVariantEffects() {
    }

    /**
     * Called once per server tick for a living entity with a non-empty profile.
     *
     * <p>Stage 19 performance: config switches, species and the cheap interval check are evaluated
     * before anything else, and the variant is derived straight from the profile's active flags.
     * The old code built a normalised gene set (per-tick list/set allocation) on every tick for
     * every genetically tracked animal before even looking at the interval.</p>
     */
    public static void tick(LivingEntity living, GeneticProfile profile, ServerLevel level) {
        if (level.isClientSide || living.isDeadOrDying()) {
            return;
        }
        int counter = profile.tickCounter;
        if (counter <= 0) {
            return;
        }
        MutantVariantSettings settings = MutantVariantConfig.settings();
        // Luminous chicken species or legacy vanilla chicken + active luminous gene.
        if (settings.luminousEnabled()
                && (living instanceof LuminousChickenEntity || living.getType() == EntityType.CHICKEN)
                && profile.isFunctionActive(GeneCatalog.LUMINOUS)) {
            int interval = Math.max(1, settings.luminousIntervalTicks());
            if (counter % interval == 0 && isLuminousNight(level, living, settings)) {
                level.sendParticles(ParticleTypes.GLOW, living.getX(),
                        living.getY() + living.getBbHeight() * 0.70D, living.getZ(),
                        settings.luminousParticleCount(), 0.22D, 0.16D, 0.22D, 0.0D);
            }
        }
        // Frost crystal sheep species or legacy vanilla sheep + active frost adaptation/crystal gene.
        if (settings.frostAdaptationEnabled()
                && (living instanceof FrostCrystalSheepEntity || living.getType() == EntityType.SHEEP)
                && (profile.isFunctionActive(GeneCatalog.FROST_ADAPTATION) || profile.isFunctionActive(GeneCatalog.CRYSTAL))) {
            int interval = Math.max(1, settings.frostPulseIntervalTicks());
            if (counter % interval == 0 && isColdEnvironment(level, living, settings)) {
                living.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE,
                        settings.frostResistanceDurationTicks(), settings.frostResistanceAmplifier(), true, true));
                if (settings.frostFreezeReduction() > 0 && living.getTicksFrozen() > 0) {
                    living.setTicksFrozen(Math.max(0, living.getTicksFrozen() - settings.frostFreezeReduction()));
                }
            }
        }
    }

    /** Night + low local block light; returns a limited visual glow without touching world lighting. */
    public static boolean isLuminousNight(ServerLevel level, LivingEntity living, MutantVariantSettings settings) {
        return level.isNight() && level.getMaxLocalRawBrightness(living.blockPosition()) <= settings.luminousMaxBlockLight();
    }

    /** Cold biome test based on the biome's base temperature (no hard-coded biome ids). */
    public static boolean isColdEnvironment(ServerLevel level, LivingEntity living, MutantVariantSettings settings) {
        return level.getBiome(living.blockPosition()).value().getBaseTemperature() <= settings.frostMaxBiomeTemperature();
    }

    /**
     * Thorn cow melee reflection. Only direct living melee attackers trigger it; projectiles,
     * creative/spectator players, zero/negative hits and re-entrant reflection damage are ignored.
     * The reflected amount is capped by both config and the incoming hit so it always stays small.
     *
     * @return the reflected damage actually applied, or 0 when nothing was reflected
     */
    public static float reflectMeleeDamage(LivingEntity victim, GeneticProfile profile,
            LivingIncomingDamageEvent event, ServerLevel level) {
        if (level.isClientSide || victim == null || profile == null || event == null) {
            return 0.0F;
        }
        if (event.isCanceled() || event.getAmount() <= 0.0F) {
            return 0.0F;
        }
        // Stage 19: species + active flags checked directly (no per-event gene list allocation).
        if (!(victim instanceof ThornCowEntity || victim.getType() == EntityType.COW)
                || !(profile.isFunctionActive(GeneCatalog.THORN_ARMOR) || profile.isFunctionActive(GeneCatalog.ARMOR))) {
            return 0.0F;
        }
        MutantVariantSettings settings = MutantVariantConfig.settings();
        if (!settings.reflectsThorns()) {
            return 0.0F;
        }
        if (!(event.getSource().getDirectEntity() instanceof LivingEntity attacker) || attacker == victim) {
            return 0.0F;
        }
        if (!attacker.isAlive() || attacker.isSpectator()
                || (attacker instanceof Player player && player.getAbilities().instabuild)) {
            return 0.0F;
        }
        Set<Integer> guard = REFLECTION_GUARD.get();
        int victimId = victim.getId();
        int attackerId = attacker.getId();
        if (guard.contains(victimId) || guard.contains(attackerId)) {
            return 0.0F;
        }
        float amount = (float) Math.min(settings.thornReflectDamage(), (double) event.getAmount());
        if (amount <= 0.0F) {
            return 0.0F;
        }
        guard.add(victimId);
        guard.add(attackerId);
        try {
            attacker.hurt(level.damageSources().thorns(victim), amount);
            return amount;
        } finally {
            guard.remove(victimId);
            guard.remove(attackerId);
            if (guard.isEmpty()) {
                REFLECTION_GUARD.remove();
            }
        }
    }
}
