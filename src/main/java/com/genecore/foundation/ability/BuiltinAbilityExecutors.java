package com.genecore.foundation.ability;

/**
 * Built-in ability executors. Every executor is platform neutral: it reads only the resolved
 * phenotype/parameters and performs gameplay effects through {@link AbilityHost}. No executor
 * performs concrete species class checks or references entity type ids.
 */
public final class BuiltinAbilityExecutors {
    private BuiltinAbilityExecutors() {
    }

    public static void registerAll() {
        AbilityExecutionRegistry.registerBuiltinExecutor("genecore:lay_egg", BuiltinAbilityExecutors::layEgg);
        AbilityExecutionRegistry.registerBuiltinExecutor("genecore:milk_production", BuiltinAbilityExecutors::milk);
        AbilityExecutionRegistry.registerBuiltinExecutor("genecore:wool_growth", BuiltinAbilityExecutors::wool);
        AbilityExecutionRegistry.registerBuiltinExecutor("genecore:trade", BuiltinAbilityExecutors::trade);
        AbilityExecutionRegistry.registerBuiltinExecutor("genecore:toxic_spines", BuiltinAbilityExecutors::toxicSpines);
        AbilityExecutionRegistry.registerBuiltinExecutor("genecore:thorn_reflect", BuiltinAbilityExecutors::thornReflect);
        AbilityExecutionRegistry.registerBuiltinExecutor("genecore:cold_resistance", BuiltinAbilityExecutors::coldResistance);
        AbilityExecutionRegistry.registerBuiltinExecutor("genecore:luminous_night_glow", BuiltinAbilityExecutors::luminous);
        AbilityExecutionRegistry.registerBuiltinExecutor("genecore:production_settlement", BuiltinAbilityExecutors::productionPassive);
        AbilityExecutionRegistry.registerBuiltinExecutor("genecore:wall_climb", BuiltinAbilityExecutors::wallClimb);
        AbilityExecutionRegistry.registerBuiltinExecutor("genecore:water_breathing", BuiltinAbilityExecutors::waterBreathing);
        AbilityExecutionRegistry.registerBuiltinExecutor("genecore:dim_camouflage", BuiltinAbilityExecutors::dimCamouflage);
        AbilityExecutionRegistry.registerBuiltinExecutor("genecore:growth_rate", BuiltinAbilityExecutors::growthRate);
        AbilityExecutionRegistry.registerBuiltinExecutor("genecore:litter_size_plus_one", BuiltinAbilityExecutors::litterSize);
        AbilityExecutionRegistry.registerBuiltinExecutor("genecore:heat_resistance", BuiltinAbilityExecutors::heatResistance);
        AbilityExecutionRegistry.registerBuiltinExecutor("genecore:poison_immunity", BuiltinAbilityExecutors::poisonImmunity);
        AbilityExecutionRegistry.registerBuiltinExecutor("genecore:pheromone_call", BuiltinAbilityExecutors::pheromoneCall);
        AbilityExecutionRegistry.registerBuiltinExecutor("genecore:ore_sense", BuiltinAbilityExecutors::oreSense);
        AbilityExecutionRegistry.registerBuiltinExecutor("genecore:adrenaline_rush", BuiltinAbilityExecutors::adrenalineRush);
        AbilityExecutionRegistry.registerBuiltinExecutor("genecore:emergency_molt", BuiltinAbilityExecutors::emergencyMolt);
        AbilityExecutionRegistry.registerBuiltinExecutor("genecore:echolocation", BuiltinAbilityExecutors::echolocation);
        AbilityExecutionRegistry.registerBuiltinExecutor("genecore:static_discharge", BuiltinAbilityExecutors::staticDischarge);
        AbilityExecutionRegistry.registerBuiltinExecutor("genecore:intimidate", BuiltinAbilityExecutors::intimidate);
        AbilityExecutionRegistry.registerBuiltinExecutor("genecore:fall_cushion", BuiltinAbilityExecutors::fallCushion);
        AbilityExecutionRegistry.registerBuiltinExecutor("genecore:venom_bite", BuiltinAbilityExecutors::venomBite);
        AbilityExecutionRegistry.registerBuiltinExecutor("genecore:hardy", BuiltinAbilityExecutors::hardy);
    }

    private static AbilityExecutionResult layEgg(AbilityExecutionContext context) {
        AbilityHost host = context.host();
        double chance = context.doubleParam("chance", 0.08D);
        if (host.randomDouble() >= chance) {
            return AbilityExecutionResult.skipped("CHANCE_NOT_ROLLED");
        }
        String item = context.param("item", "minecraft:egg");
        if (!host.dropItem(item, 1, 1)) {
            return AbilityExecutionResult.failed("DROP_FAILED", "could not drop " + item);
        }
        host.playSound(context.param("sound", "minecraft:entity.chicken.egg"), 0.8F, 1.0F);
        return AbilityExecutionResult.success("EGG_LAID");
    }

    private static AbilityExecutionResult milk(AbilityExecutionContext context) {
        AbilityHost host = context.host();
        if (host.isBaby()) {
            return AbilityExecutionResult.skipped("JUVENILE");
        }
        boolean ok = host.milkWithBucket(context.param("container", "minecraft:bucket"),
                context.param("result", "minecraft:milk_bucket"),
                context.intParam("player_cooldown", 20),
                context.param("sound", "minecraft:entity.cow.milk"));
        return ok ? AbilityExecutionResult.success("MILKED") : AbilityExecutionResult.skipped("NO_BUCKET_OR_COOLDOWN");
    }

    private static AbilityExecutionResult wool(AbilityExecutionContext context) {
        AbilityHost host = context.host();
        if (host.isBaby()) {
            return AbilityExecutionResult.skipped("JUVENILE");
        }
        boolean ok = host.shearWool(context.param("tool", "minecraft:shears"),
                context.param("item", "minecraft:white_wool"),
                context.intParam("min_count", 1), context.intParam("max_count", 3),
                context.intParam("player_cooldown", 60),
                context.param("sound", "minecraft:entity.sheep.shear"));
        return ok ? AbilityExecutionResult.success("WOOL_SHEARED") : AbilityExecutionResult.skipped("NO_SHEARS_OR_COOLDOWN");
    }

    private static AbilityExecutionResult trade(AbilityExecutionContext context) {
        AbilityHost host = context.host();
        if (host.isBaby()) {
            return AbilityExecutionResult.skipped("JUVENILE");
        }
        return host.openTradeMenu() ? AbilityExecutionResult.success("TRADE_OPENED")
                : AbilityExecutionResult.skipped("NOT_INTERACTABLE");
    }

    private static AbilityExecutionResult toxicSpines(AbilityExecutionContext context) {
        boolean applied = context.host().effectAttacker(context.param("effect", "minecraft:poison"),
                context.intParam("duration", 80), context.intParam("amplifier", 0), false);
        return applied ? AbilityExecutionResult.success("TOXIN_APPLIED") : AbilityExecutionResult.skipped("NO_ATTACKER");
    }

    private static AbilityExecutionResult thornReflect(AbilityExecutionContext context) {
        AbilityHost host = context.host();
        if (!host.isFeatureEnabled("thorn")) {
            return AbilityExecutionResult.skipped("FEATURE_DISABLED");
        }
        boolean reflected = host.reflectMeleeDamage(context.doubleParam("damage", 1.0D),
                context.booleanParam("cap_by_incoming", true));
        return reflected ? AbilityExecutionResult.success("THORNS_REFLECTED") : AbilityExecutionResult.skipped("NO_MELEE_ATTACKER");
    }

    private static AbilityExecutionResult coldResistance(AbilityExecutionContext context) {
        AbilityHost host = context.host();
        if (!host.isFeatureEnabled("frost")) {
            return AbilityExecutionResult.skipped("FEATURE_DISABLED");
        }
        double maxTemperature = context.doubleParam("max_biome_temperature", 0.15D);
        if (!host.isColdEnvironment(maxTemperature)) {
            return AbilityExecutionResult.skipped("NOT_COLD");
        }
        boolean applied = host.applyMobEffect(context.param("effect", "minecraft:resistance"),
                context.intParam("duration", 100), context.intParam("amplifier", 0));
        host.reduceFrozenTicks(context.intParam("freeze_reduction", 2));
        return applied ? AbilityExecutionResult.success("COLD_ADAPTATION") : AbilityExecutionResult.failed("EFFECT_FAILED");
    }

    private static AbilityExecutionResult luminous(AbilityExecutionContext context) {
        AbilityHost host = context.host();
        if (!host.isFeatureEnabled("luminous")) {
            return AbilityExecutionResult.skipped("FEATURE_DISABLED");
        }
        if (!host.isNightAndDark(context.intParam("max_block_light", 7))) {
            return AbilityExecutionResult.skipped("NOT_DARK_NIGHT");
        }
        boolean spawned = host.spawnParticles(context.param("particle", "minecraft:glow"),
                context.intParam("count", 1));
        return spawned ? AbilityExecutionResult.success("GLOW_EMITTED") : AbilityExecutionResult.failed("PARTICLE_FAILED");
    }

    private static AbilityExecutionResult productionPassive(AbilityExecutionContext context) {
        if (context.phenotype() == null || !context.phenotype().hasAbility(context.abilityId())) {
            return AbilityExecutionResult.skipped("NOT_EXPRESSED");
        }
        // Passive machine-context ability: the actual biomass / water saving settlement reads the
        // same ResolvedPhenotype ability set in ProductionSettlement. This executor records the
        // resolved passive as active on the entity and is intentionally side-effect free in-world.
        return AbilityExecutionResult.success("PASSIVE_PRODUCTION_ACTIVE");
    }

    private static AbilityExecutionResult wallClimb(AbilityExecutionContext context) {
        return context.host().climbWall(context.doubleParam("climb_velocity", 0.2D))
                ? AbilityExecutionResult.success("CLIMBED") : AbilityExecutionResult.skipped("NOT_AGAINST_WALL");
    }

    private static AbilityExecutionResult waterBreathing(AbilityExecutionContext context) {
        boolean applied = context.host().applyMobEffect(context.param("effect", "minecraft:water_breathing"),
                context.intParam("duration", 120), 0);
        return applied ? AbilityExecutionResult.success("WATER_BREATHING") : AbilityExecutionResult.failed("EFFECT_FAILED");
    }

    private static AbilityExecutionResult dimCamouflage(AbilityExecutionContext context) {
        AbilityHost host = context.host();
        if (context.booleanParam("require_crouch", true) && !host.isCrouching()) {
            return AbilityExecutionResult.skipped("NOT_CROUCHING");
        }
        boolean applied = host.applyMobEffect(context.param("effect", "minecraft:invisibility"),
                context.intParam("duration", 45), 0);
        return applied ? AbilityExecutionResult.success("CAMOUFLAGED") : AbilityExecutionResult.failed("EFFECT_FAILED");
    }

    private static AbilityExecutionResult growthRate(AbilityExecutionContext context) {
        return context.host().accelerateGrowth(context.intParam("extra_age_ticks", 1))
                ? AbilityExecutionResult.success("GROWTH_ACCELERATED") : AbilityExecutionResult.skipped("NOT_GROWING");
    }

    private static AbilityExecutionResult litterSize(AbilityExecutionContext context) {
        int count = Math.max(1, context.intParam("extra_offspring", 1));
        return context.host().requestExtraOffspring(count) ? AbilityExecutionResult.success("EXTRA_OFFSPRING")
                : AbilityExecutionResult.skipped("NO_OFFSPRING_EVENT");
    }

    private static AbilityExecutionResult heatResistance(AbilityExecutionContext context) {
        boolean applied = context.host().applyMobEffect(context.param("effect", "minecraft:fire_resistance"),
                context.intParam("duration", 120), 0);
        return applied ? AbilityExecutionResult.success("HEAT_RESISTANCE") : AbilityExecutionResult.failed("EFFECT_FAILED");
    }

    private static AbilityExecutionResult poisonImmunity(AbilityExecutionContext context) {
        boolean removed = context.host().removeMobEffect(context.param("effect", "minecraft:poison"));
        return removed ? AbilityExecutionResult.success("POISON_CLEARED") : AbilityExecutionResult.skipped("NO_POISON");
    }

    private static AbilityExecutionResult pheromoneCall(AbilityExecutionContext context) {
        int attracted = context.host().attractNearbySpecies(context.doubleParam("radius", 12.0D),
                context.doubleParam("speed", 1.0D));
        return attracted > 0 ? AbilityExecutionResult.success("PHEROMONE_CALL") : AbilityExecutionResult.skipped("NO_NEARBY_SPECIES");
    }

    private static AbilityExecutionResult oreSense(AbilityExecutionContext context) {
        int found = context.host().highlightNearbyOres(context.doubleParam("radius", 8.0D));
        return found > 0 ? AbilityExecutionResult.success("ORES_SENSED") : AbilityExecutionResult.skipped("NO_ORES_FOUND");
    }

    private static AbilityExecutionResult adrenalineRush(AbilityExecutionContext context) {
        AbilityHost host = context.host();
        double threshold = context.doubleParam("health_threshold", 0.5D);
        if (host.healthFraction() > threshold && !host.isLethalDamage()) {
            return AbilityExecutionResult.skipped("NOT_STRAINED");
        }
        int duration = context.intParam("duration", 100);
        int amplifier = context.intParam("amplifier", 0);
        boolean speed = host.applyMobEffect(context.param("effect", "minecraft:speed"), duration, amplifier);
        boolean strength = host.applyMobEffect(context.param("secondary_effect", "minecraft:strength"), duration, amplifier);
        return speed || strength ? AbilityExecutionResult.success("ADRENALINE_RUSH") : AbilityExecutionResult.failed("EFFECT_FAILED");
    }

    private static AbilityExecutionResult emergencyMolt(AbilityExecutionContext context) {
        AbilityHost host = context.host();
        if (!host.isLethalDamage()) {
            return AbilityExecutionResult.skipped("NOT_LETHAL");
        }
        if (!host.preventLethalDamage()) {
            return AbilityExecutionResult.failed("PREVENT_DAMAGE_FAILED");
        }
        host.heal(context.doubleParam("heal", 4.0D));
        int duration = context.intParam("duration", 100);
        host.applyMobEffect(context.param("effect", "minecraft:resistance"), duration, 0);
        host.applyMobEffect(context.param("secondary_effect", "minecraft:speed"), duration, 0);
        return AbilityExecutionResult.success("EMERGENCY_MOLT");
    }

    private static AbilityExecutionResult echolocation(AbilityExecutionContext context) {
        int found = context.host().echolocate(context.doubleParam("radius", 16.0D));
        return found > 0 ? AbilityExecutionResult.success("ECHOLOCATED") : AbilityExecutionResult.skipped("NO_TARGETS");
    }

    private static AbilityExecutionResult staticDischarge(AbilityExecutionContext context) {
        AbilityHost host = context.host();
        double chance = context.doubleParam("chance", 0.35D);
        if (host.randomDouble() >= chance) {
            return AbilityExecutionResult.skipped("CHANCE_NOT_ROLLED");
        }
        boolean shocked = host.damageAttacker(context.doubleParam("damage", 1.0D));
        return shocked ? AbilityExecutionResult.success("STATIC_DISCHARGE") : AbilityExecutionResult.skipped("NO_ATTACKER");
    }

    private static AbilityExecutionResult intimidate(AbilityExecutionContext context) {
        AbilityHost host = context.host();
        int duration = context.intParam("duration", 100);
        int amplifier = context.intParam("amplifier", 0);
        boolean primary = host.effectVictim(context.param("effect", "minecraft:weakness"), duration, amplifier);
        boolean secondary = host.effectVictim(context.param("secondary_effect", "minecraft:slowness"),
                Math.max(20, duration / 2), amplifier);
        return primary || secondary ? AbilityExecutionResult.success("INTIMIDATED") : AbilityExecutionResult.skipped("NO_VICTIM");
    }

    private static AbilityExecutionResult fallCushion(AbilityExecutionContext context) {
        AbilityHost host = context.host();
        if (!host.isFallDamage()) {
            return AbilityExecutionResult.skipped("NOT_FALL_DAMAGE");
        }
        return host.scaleIncomingDamage(context.doubleParam("damage_multiplier", 0.5D))
                ? AbilityExecutionResult.success("FALL_CUSHIONED") : AbilityExecutionResult.failed("DAMAGE_SCALE_FAILED");
    }

    private static AbilityExecutionResult venomBite(AbilityExecutionContext context) {
        boolean applied = context.host().effectVictim(context.param("effect", "minecraft:poison"),
                context.intParam("duration", 100), context.intParam("amplifier", 0));
        return applied ? AbilityExecutionResult.success("VENOM_BITE") : AbilityExecutionResult.skipped("NO_VICTIM");
    }

    private static AbilityExecutionResult hardy(AbilityExecutionContext context) {
        return context.host().scaleIncomingDamage(context.doubleParam("damage_multiplier", 0.9D))
                ? AbilityExecutionResult.success("HARDY_MITIGATION") : AbilityExecutionResult.skipped("NO_INCOMING_DAMAGE");
    }
}
