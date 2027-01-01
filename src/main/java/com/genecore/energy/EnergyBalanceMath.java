package com.genecore.energy;

/** Pure energy formulas shared by every FE-consuming machine. Rounding is ceiling so a positive cost is never 0 FE. */
public final class EnergyBalanceMath {
    private static final double EPSILON = 1.0E-9D;

    private EnergyBalanceMath() {
    }

    private static int ceilToInt(double value) {
        if (!Double.isFinite(value) || value <= 0.0D) {
            return 0;
        }
        return Math.max(1, (int) Math.ceil(value - EPSILON));
    }

    private static double globalEnergyScale(String machineId, EnergyBalance settings) {
        EnergyBalance safe = settings == null ? EnergyBalance.defaults() : settings;
        return safe.globalEnergyMultiplier() * safe.override(machineId).energyMultiplier();
    }

    private static double speedScale(String machineId, EnergyBalance settings) {
        EnergyBalance safe = settings == null ? EnergyBalance.defaults() : settings;
        return safe.globalSpeedMultiplier() * safe.override(machineId).speedMultiplier();
    }

    /** Total FE for one full cycle after global/per-machine config; minimum 1 FE when base > 0. */
    public static int scaledCycleEnergy(String machineId, int baseTotalEnergy, EnergyBalance settings) {
        if (baseTotalEnergy <= 0) {
            return 0;
        }
        return Math.max(1, ceilToInt(baseTotalEnergy * globalEnergyScale(machineId, settings)));
    }

    /** Effective runtime in ticks after the speed multiplier; never less than 1 tick. */
    public static int effectiveTime(String machineId, int baseTime, EnergyBalance settings) {
        if (baseTime <= 0) {
            return 0;
        }
        return Math.max(1, ceilToInt(baseTime / speedScale(machineId, settings)));
    }

    /** Running FE/tick spread across an already-scaled effective window so the cycle total matches. */
    public static int runningTickCostForWindow(String machineId, int baseTotalEnergy, int effectiveTime,
            EnergyBalance settings) {
        if (baseTotalEnergy <= 0) {
            return 0;
        }
        int total = scaledCycleEnergy(machineId, baseTotalEnergy, settings);
        int ticks = Math.max(1, effectiveTime);
        return Math.max(1, ceilToInt(total / (double) ticks));
    }

    public static int runningTickCost(String machineId, int baseTotalEnergy, int baseTime, EnergyBalance settings) {
        return runningTickCostForWindow(machineId, baseTotalEnergy, effectiveTime(machineId, baseTime, settings), settings);
    }

    public static int effectiveTickCost(String machineId, int baseTickCost, EnergyBalance settings) {
        if (baseTickCost <= 0) {
            return 0;
        }
        return Math.max(1, ceilToInt(baseTickCost * globalEnergyScale(machineId, settings)));
    }

    public static int startupCost(MachineEnergyProfile profile, EnergyBalance settings) {
        if (profile == null || profile.baseStartupCost() <= 0) {
            return 0;
        }
        EnergyBalance safe = settings == null ? EnergyBalance.defaults() : settings;
        int cost = ceilToInt(profile.baseStartupCost() * globalEnergyScale(profile.id(), safe));
        return cost <= 0 ? 1 : cost;
    }

    /** FE per burning tick after global/per-machine energy multipliers (never 0 FE). */
    public static int generatorFePerTick(String machineId, int baseFePerTick, EnergyBalance settings) {
        if (baseFePerTick <= 0) {
            return 0;
        }
        return Math.max(1, ceilToInt(baseFePerTick * globalEnergyScale(machineId, settings)));
    }

    /** Effective burn duration after the speed multiplier (>1 burns faster). */
    public static int generatorBurnTicks(String machineId, int baseBurnTicks, EnergyBalance settings) {
        if (baseBurnTicks <= 0) {
            return 0;
        }
        return Math.max(1, ceilToInt(baseBurnTicks / speedScale(machineId, settings)));
    }
}
