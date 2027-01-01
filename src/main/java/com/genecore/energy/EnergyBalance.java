package com.genecore.energy;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Pure configuration model for unified machine energy/speed multipliers. The Stage 14 Energy
 * Calibrator / Efficiency Module tier chain was removed in v1.0 P2; only global and per-machine
 * multipliers remain.
 */
public final class EnergyBalance {
    public static final double MIN_ENERGY_MULTIPLIER = 0.25D;
    public static final double MAX_ENERGY_MULTIPLIER = 4.0D;
    public static final double MIN_SPEED_MULTIPLIER = 0.25D;
    public static final double MAX_SPEED_MULTIPLIER = 4.0D;

    public record Override(double energyMultiplier, double speedMultiplier) {
        public static final Override DEFAULT = new Override(1.0D, 1.0D);
    }

    private final double globalEnergyMultiplier;
    private final double globalSpeedMultiplier;
    private final Map<String, Override> overrides;

    public EnergyBalance(double globalEnergyMultiplier, double globalSpeedMultiplier, Map<String, Override> overrides) {
        this.globalEnergyMultiplier = clamp(globalEnergyMultiplier, MIN_ENERGY_MULTIPLIER, MAX_ENERGY_MULTIPLIER, 1.0D);
        this.globalSpeedMultiplier = clamp(globalSpeedMultiplier, MIN_SPEED_MULTIPLIER, MAX_SPEED_MULTIPLIER, 1.0D);
        Map<String, Override> map = new LinkedHashMap<>();
        if (overrides != null) {
            for (Map.Entry<String, Override> entry : overrides.entrySet()) {
                if (entry.getKey() == null || entry.getKey().isBlank() || entry.getValue() == null) {
                    continue;
                }
                map.put(entry.getKey(), new Override(
                        clamp(entry.getValue().energyMultiplier(), MIN_ENERGY_MULTIPLIER, MAX_ENERGY_MULTIPLIER, 1.0D),
                        clamp(entry.getValue().speedMultiplier(), MIN_SPEED_MULTIPLIER, MAX_SPEED_MULTIPLIER, 1.0D)));
            }
        }
        this.overrides = Collections.unmodifiableMap(map);
    }

    public static EnergyBalance defaults() {
        return new EnergyBalance(1.0D, 1.0D, Map.of());
    }

    private static double clamp(double value, double min, double max, double fallback) {
        if (!Double.isFinite(value)) {
            return fallback;
        }
        return Math.max(min, Math.min(max, value));
    }

    public double globalEnergyMultiplier() {
        return this.globalEnergyMultiplier;
    }

    public double globalSpeedMultiplier() {
        return this.globalSpeedMultiplier;
    }

    public Override override(String machineId) {
        return this.overrides.getOrDefault(machineId, Override.DEFAULT);
    }

    public Map<String, Override> overrides() {
        return this.overrides;
    }
}
