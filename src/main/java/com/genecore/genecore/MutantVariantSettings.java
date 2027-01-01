package com.genecore.genecore;

/**
 * Pure-Java tunables for Stage 13 variant abilities. Mirrors the NeoForge common config
 * {@code com.genecore.config.MutantVariantConfig} and is safe to construct in offline logic tests.
 * Every value is clamped so datapack/config mistakes cannot create runaway reflection or effects.
 */
public record MutantVariantSettings(
        boolean luminousEnabled,
        int luminousIntervalTicks,
        int luminousParticleCount,
        int luminousMaxBlockLight,
        boolean thornReflectEnabled,
        double thornReflectDamage,
        boolean frostAdaptationEnabled,
        int frostPulseIntervalTicks,
        int frostResistanceDurationTicks,
        int frostResistanceAmplifier,
        int frostFreezeReduction,
        double frostMaxBiomeTemperature,
        int mutantEggCooldownTicks) {

    public static final MutantVariantSettings DEFAULTS = new MutantVariantSettings(
            true, 60, 1, 7,
            true, 1.0D,
            true, 40, 100, 0, 2, 0.15D,
            60);

    public MutantVariantSettings {
        luminousIntervalTicks = clamp(luminousIntervalTicks, 10, 1200);
        luminousParticleCount = clamp(luminousParticleCount, 1, 8);
        luminousMaxBlockLight = clamp(luminousMaxBlockLight, 0, 15);
        thornReflectDamage = clamp(thornReflectDamage, 0.0D, 4.0D);
        frostPulseIntervalTicks = clamp(frostPulseIntervalTicks, 10, 1200);
        frostResistanceDurationTicks = clamp(frostResistanceDurationTicks, 20, 600);
        frostResistanceAmplifier = clamp(frostResistanceAmplifier, 0, 1);
        frostFreezeReduction = clamp(frostFreezeReduction, 0, 10);
        frostMaxBiomeTemperature = clamp(frostMaxBiomeTemperature, -0.5D, 1.0D);
        mutantEggCooldownTicks = clamp(mutantEggCooldownTicks, 0, 200);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    public boolean reflectsThorns() {
        return this.thornReflectEnabled && this.thornReflectDamage > 0.0D;
    }

    public boolean coldAdaptationActive() {
        return this.frostAdaptationEnabled;
    }
}
