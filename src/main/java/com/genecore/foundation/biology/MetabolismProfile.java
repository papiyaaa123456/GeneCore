package com.genecore.foundation.biology;

/**
 * Metabolism summary derived from expressed genes: relative metabolic rate, nutrient demand and
 * energy demand (1.0 = baseline animal). The production settlement uses these factors to scale
 * nutrient consumption; no per-tick metabolism simulation is performed.
 */
public record MetabolismProfile(float rate, float nutrientDemand, float energyDemand) {
    public static final MetabolismProfile BASE = new MetabolismProfile(1.0f, 1.0f, 1.0f);

    public MetabolismProfile {
        rate = clamp(rate);
        nutrientDemand = clamp(nutrientDemand);
        energyDemand = clamp(energyDemand);
    }

    private static float clamp(float value) {
        return Math.max(0.1f, Math.min(8.0f, value));
    }

    public MetabolismProfile plusRate(float delta) {
        return new MetabolismProfile(this.rate + delta, this.nutrientDemand, this.energyDemand);
    }

    public MetabolismProfile plusNutrientDemand(float delta) {
        return new MetabolismProfile(this.rate, this.nutrientDemand + delta, this.energyDemand);
    }

    public MetabolismProfile plusEnergyDemand(float delta) {
        return new MetabolismProfile(this.rate, this.nutrientDemand, this.energyDemand + delta);
    }
}
