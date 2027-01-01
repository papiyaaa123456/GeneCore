package com.genecore.foundation.core;

/**
 * Environmental condition a gene-dependent process (production capability) needs to run.
 *
 * <p>All conditions are pure data so the production settlement logic can evaluate them without
 * touching the world; the runtime layer samples the chamber's block light / biome temperature /
 * night flag and feeds them into {@link #test(float, float, boolean)}.</p>
 */
public record EnvironmentRequirement(String id, Kind kind, float minInclusive, float maxInclusive) {

    public enum Kind {
        /** Block light level 0..15 at the chamber. */
        LIGHT,
        /** Biome base temperature (0.0 snowy .. 2.0 desert). */
        TEMPERATURE,
        /** Only satisfied during in-game night. */
        NIGHT,
        /** No restriction. */
        ANY
    }

    public EnvironmentRequirement {
        id = id == null ? "" : id.trim();
        kind = kind == null ? Kind.ANY : kind;
        if (maxInclusive < minInclusive) {
            float swap = minInclusive;
            minInclusive = maxInclusive;
            maxInclusive = swap;
        }
    }

    public static EnvironmentRequirement any() {
        return new EnvironmentRequirement("any", Kind.ANY, 0.0f, 15.0f);
    }

    public static EnvironmentRequirement light(String id, float min, float max) {
        return new EnvironmentRequirement(id, Kind.LIGHT, min, max);
    }

    public static EnvironmentRequirement temperature(String id, float min, float max) {
        return new EnvironmentRequirement(id, Kind.TEMPERATURE, min, max);
    }

    public static EnvironmentRequirement night(String id) {
        return new EnvironmentRequirement(id, Kind.NIGHT, 0.0f, 1.0f);
    }

    /** Evaluates the condition against sampled environment values. */
    public boolean test(float blockLight, float biomeTemperature, boolean isNight) {
        return switch (this.kind) {
            case LIGHT -> blockLight >= this.minInclusive && blockLight <= this.maxInclusive;
            case TEMPERATURE -> biomeTemperature >= this.minInclusive && biomeTemperature <= this.maxInclusive;
            case NIGHT -> isNight;
            case ANY -> true;
        };
    }
}
