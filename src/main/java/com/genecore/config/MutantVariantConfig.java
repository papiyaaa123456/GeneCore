package com.genecore.config;

import com.genecore.genecore.MutantVariantSettings;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Stage 13 common config for variant ability tunables. Does not alter the Stage 7 natural mutation
 * config: variant genes reuse those existing chance, source, biome and per-chunk limits unchanged.
 */
public final class MutantVariantConfig {
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.BooleanValue LUMINOUS_ENABLED;
    public static final ModConfigSpec.IntValue LUMINOUS_INTERVAL_TICKS;
    public static final ModConfigSpec.IntValue LUMINOUS_PARTICLE_COUNT;
    public static final ModConfigSpec.IntValue LUMINOUS_MAX_BLOCK_LIGHT;
    public static final ModConfigSpec.BooleanValue THORN_REFLECT_ENABLED;
    public static final ModConfigSpec.DoubleValue THORN_REFLECT_DAMAGE;
    public static final ModConfigSpec.BooleanValue FROST_ADAPTATION_ENABLED;
    public static final ModConfigSpec.IntValue FROST_PULSE_INTERVAL_TICKS;
    public static final ModConfigSpec.IntValue FROST_RESISTANCE_DURATION_TICKS;
    public static final ModConfigSpec.IntValue FROST_RESISTANCE_AMPLIFIER;
    public static final ModConfigSpec.IntValue FROST_FREEZE_REDUCTION;
    public static final ModConfigSpec.DoubleValue FROST_MAX_BIOME_TEMPERATURE;
    public static final ModConfigSpec.IntValue MUTANT_EGG_COOLDOWN_TICKS;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("mutantVariants");

        builder.push("luminousChicken");
        LUMINOUS_ENABLED = builder
                .comment("Enable night-time server-side glow particles for luminous chickens.")
                .define("luminousEnabled", MutantVariantSettings.DEFAULTS.luminousEnabled());
        LUMINOUS_INTERVAL_TICKS = builder
                .comment("Ticks between glow particle pulses (20 ticks = 1 second).")
                .defineInRange("luminousIntervalTicks", MutantVariantSettings.DEFAULTS.luminousIntervalTicks(), 10, 1200);
        LUMINOUS_PARTICLE_COUNT = builder
                .comment("Glow particles per pulse; kept low for a limited visual effect.")
                .defineInRange("luminousParticleCount", MutantVariantSettings.DEFAULTS.luminousParticleCount(), 1, 8);
        LUMINOUS_MAX_BLOCK_LIGHT = builder
                .comment("Only emit glow particles at night when local block light is at or below this level.")
                .defineInRange("luminousMaxBlockLight", MutantVariantSettings.DEFAULTS.luminousMaxBlockLight(), 0, 15);
        builder.pop();

        builder.push("thornCow");
        THORN_REFLECT_ENABLED = builder
                .comment("Enable small melee reflection damage when a thorn cow is hit by a melee attacker.")
                .define("thornReflectEnabled", MutantVariantSettings.DEFAULTS.thornReflectEnabled());
        THORN_REFLECT_DAMAGE = builder
                .comment("Maximum reflected damage per melee hit (health points, before incoming-damage cap).")
                .defineInRange("thornReflectDamage", MutantVariantSettings.DEFAULTS.thornReflectDamage(), 0.0D, 4.0D);
        builder.pop();

        builder.push("frostCrystalSheep");
        FROST_ADAPTATION_ENABLED = builder
                .comment("Enable small cold-biome adaptation for frost crystal sheep.")
                .define("frostAdaptationEnabled", MutantVariantSettings.DEFAULTS.frostAdaptationEnabled());
        FROST_PULSE_INTERVAL_TICKS = builder
                .comment("Ticks between cold adaptation pulses while in a cold biome.")
                .defineInRange("frostPulseIntervalTicks", MutantVariantSettings.DEFAULTS.frostPulseIntervalTicks(), 10, 1200);
        FROST_RESISTANCE_DURATION_TICKS = builder
                .comment("Duration of the small Resistance effect applied in cold biomes.")
                .defineInRange("frostResistanceDurationTicks", MutantVariantSettings.DEFAULTS.frostResistanceDurationTicks(), 20, 600);
        FROST_RESISTANCE_AMPLIFIER = builder
                .comment("Resistance amplifier in cold biomes: 0 = Resistance I, 1 = Resistance II (never higher).")
                .defineInRange("frostResistanceAmplifier", MutantVariantSettings.DEFAULTS.frostResistanceAmplifier(), 0, 1);
        FROST_FREEZE_REDUCTION = builder
                .comment("Frozen ticks removed per pulse while in a cold biome.")
                .defineInRange("frostFreezeReduction", MutantVariantSettings.DEFAULTS.frostFreezeReduction(), 0, 10);
        FROST_MAX_BIOME_TEMPERATURE = builder
                .comment("Biomes with base temperature at or below this value count as cold.")
                .defineInRange("frostMaxBiomeTemperature", MutantVariantSettings.DEFAULTS.frostMaxBiomeTemperature(), -0.5D, 1.0D);
        builder.pop();

        builder.push("items");
        MUTANT_EGG_COOLDOWN_TICKS = builder
                .comment("Cooldown after using a mutant creature egg.")
                .defineInRange("mutantEggCooldownTicks", MutantVariantSettings.DEFAULTS.mutantEggCooldownTicks(), 0, 200);
        builder.pop();

        builder.pop();
        SPEC = builder.build();
    }

    private MutantVariantConfig() {
    }

    /** Current config values, or safe defaults when the config spec has not been loaded yet. */
    public static MutantVariantSettings settings() {
        if (!SPEC.isLoaded()) {
            return MutantVariantSettings.DEFAULTS;
        }
        return new MutantVariantSettings(
                LUMINOUS_ENABLED.get(),
                LUMINOUS_INTERVAL_TICKS.get(),
                LUMINOUS_PARTICLE_COUNT.get(),
                LUMINOUS_MAX_BLOCK_LIGHT.get(),
                THORN_REFLECT_ENABLED.get(),
                THORN_REFLECT_DAMAGE.get(),
                FROST_ADAPTATION_ENABLED.get(),
                FROST_PULSE_INTERVAL_TICKS.get(),
                FROST_RESISTANCE_DURATION_TICKS.get(),
                FROST_RESISTANCE_AMPLIFIER.get(),
                FROST_FREEZE_REDUCTION.get(),
                FROST_MAX_BIOME_TEMPERATURE.get(),
                MUTANT_EGG_COOLDOWN_TICKS.get());
    }
}
