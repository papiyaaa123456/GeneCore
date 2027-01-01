package com.genecore.config;

import com.genecore.energy.EnergyBalance;
import com.genecore.energy.MachineEnergyProfile;
import com.genecore.energy.MachineEnergyRegistry;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Common config for unified machine energy and speed multipliers. The Stage 14 Energy Calibrator
 * tier/catalyst settings were removed in v1.0 P2.
 */
public final class MachineEnergyConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.DoubleValue GLOBAL_ENERGY_MULTIPLIER;
    public static final ModConfigSpec.DoubleValue GLOBAL_SPEED_MULTIPLIER;
    public static final Map<String, MachineValues> MACHINE_VALUES;

    public record MachineValues(ModConfigSpec.DoubleValue energyMultiplier, ModConfigSpec.DoubleValue speedMultiplier) {
    }

    private static volatile EnergyBalance cached;
    private static volatile long cachedFingerprint;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.push("general");
        GLOBAL_ENERGY_MULTIPLIER = builder
                .comment("Global multiplier applied to every machine's FE cost.",
                        "Default 1.0, range 0.25-4.0. Lower saves energy; values can never disable FE costs entirely.")
                .defineInRange("globalEnergyCostMultiplier", 1.0D, EnergyBalance.MIN_ENERGY_MULTIPLIER, EnergyBalance.MAX_ENERGY_MULTIPLIER);
        GLOBAL_SPEED_MULTIPLIER = builder
                .comment("Global multiplier applied to every machine's processing time (higher is faster).",
                        "Default 1.0, range 0.25-4.0.")
                .defineInRange("globalMachineSpeedMultiplier", 1.0D, EnergyBalance.MIN_SPEED_MULTIPLIER, EnergyBalance.MAX_SPEED_MULTIPLIER);
        builder.pop();

        builder.push("machines");
        Map<String, MachineValues> machines = new LinkedHashMap<>();
        for (MachineEnergyProfile profile : MachineEnergyRegistry.all()) {
            builder.push(profile.id());
            ModConfigSpec.DoubleValue energy = builder
                    .comment("Per-machine FE cost multiplier for " + profile.id() + " (" + profile.kind() + ").",
                            "Default 1.0, range 0.25-4.0. Applies to running and startup cost (for bio_generator it scales output FE/t).")
                    .defineInRange("energyCostMultiplier", 1.0D, EnergyBalance.MIN_ENERGY_MULTIPLIER, EnergyBalance.MAX_ENERGY_MULTIPLIER);
            ModConfigSpec.DoubleValue speed = builder
                    .comment("Per-machine processing speed multiplier for " + profile.id() + " (" + profile.kind() + ").",
                            "Default 1.0, range 0.25-4.0. Higher runs cycles faster; the FE per cycle is unchanged but is spread over fewer ticks.")
                    .defineInRange("speedMultiplier", 1.0D, EnergyBalance.MIN_SPEED_MULTIPLIER, EnergyBalance.MAX_SPEED_MULTIPLIER);
            builder.pop();
            machines.put(profile.id(), new MachineValues(energy, speed));
        }
        builder.pop();

        SPEC = builder.build();
        MACHINE_VALUES = Collections.unmodifiableMap(machines);
    }

    private MachineEnergyConfig() {
    }

    public static EnergyBalance settings() {
        if (!SPEC.isLoaded()) {
            return EnergyBalance.defaults();
        }
        long fingerprint = fingerprint();
        EnergyBalance current = cached;
        if (current != null && cachedFingerprint == fingerprint) {
            return current;
        }
        synchronized (MachineEnergyConfig.class) {
            if (cached == null || cachedFingerprint != fingerprint) {
                cached = buildFromConfig();
                cachedFingerprint = fingerprint;
            }
            return cached;
        }
    }

    private static EnergyBalance buildFromConfig() {
        Map<String, EnergyBalance.Override> overrides = new LinkedHashMap<>();
        for (Map.Entry<String, MachineValues> entry : MACHINE_VALUES.entrySet()) {
            overrides.put(entry.getKey(), new EnergyBalance.Override(
                    entry.getValue().energyMultiplier().get(), entry.getValue().speedMultiplier().get()));
        }
        return new EnergyBalance(GLOBAL_ENERGY_MULTIPLIER.get(), GLOBAL_SPEED_MULTIPLIER.get(), overrides);
    }

    private static long fingerprint() {
        long hash = Double.hashCode(GLOBAL_ENERGY_MULTIPLIER.get());
        hash = 31L * hash + Double.hashCode(GLOBAL_SPEED_MULTIPLIER.get());
        for (MachineValues values : MACHINE_VALUES.values()) {
            hash = 31L * hash + Double.hashCode(values.energyMultiplier().get());
            hash = 31L * hash + Double.hashCode(values.speedMultiplier().get());
        }
        return hash;
    }
}
