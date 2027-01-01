package com.genecore.foundation.production;

/**
 * Snapshot of everything the production settlement needs from the chamber's surroundings and
 * inputs. Sampled by the runtime layer when the chamber settles (never every tick).
 *
 * @param powered          whether the chamber has enough energy for a cycle
 * @param nutrientUnits    available nutrient units in the chamber's input buffer
 * @param blockLight       block light level (0..15) at the chamber
 * @param biomeTemperature biome base temperature at the chamber (0.0 snowy .. 2.0 desert)
 * @param night            whether it is night in the chamber's dimension
 * @param waterUnits       available water units in the chamber's water buffer
 */
public record ProductionEnvironment(boolean powered, int nutrientUnits, float blockLight, float biomeTemperature,
        boolean night, int waterUnits) {

    /** Legacy constructor kept for callers/tests that only model power and nutrients: assumes water is supplied. */
    public ProductionEnvironment(boolean powered, int nutrientUnits, float blockLight, float biomeTemperature,
            boolean night) {
        this(powered, nutrientUnits, blockLight, biomeTemperature, night, 64);
    }

    public ProductionEnvironment {
        nutrientUnits = Math.max(0, nutrientUnits);
        blockLight = Math.max(0.0f, Math.min(15.0f, blockLight));
        waterUnits = Math.max(0, waterUnits);
    }

    public static ProductionEnvironment basic(boolean powered, int nutrientUnits) {
        return new ProductionEnvironment(powered, nutrientUnits, 15.0f, 0.8f, false, 64);
    }
}
