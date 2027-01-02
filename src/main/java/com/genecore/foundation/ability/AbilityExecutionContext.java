package com.genecore.foundation.ability;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import com.genecore.foundation.phenotype.AbilitySpec;
import com.genecore.foundation.phenotype.ResolvedAbility;
import com.genecore.foundation.phenotype.ResolvedPhenotype;

/**
 * Immutable execution context handed to an {@link AbilityExecutor}: the authoritative resolved
 * phenotype, the resolved ability entry, the ability definition, merged parameters and the
 * platform host. Executors never receive the raw genome.
 */
public final class AbilityExecutionContext {
    private final AbilityHost host;
    private final ResolvedPhenotype phenotype;
    private final ResolvedAbility ability;
    private final AbilitySpec spec;
    private final AbilityTrigger trigger;
    private final String eventId;
    private final Map<String, String> parameters;
    private final long gameTime;
    private final String speciesId;

    public AbilityExecutionContext(AbilityHost host, ResolvedPhenotype phenotype, ResolvedAbility ability,
            AbilitySpec spec, AbilityTrigger trigger, String eventId, Map<String, String> parameters, long gameTime) {
        this.host = host;
        this.phenotype = phenotype;
        this.ability = ability;
        this.spec = spec;
        this.trigger = trigger == null ? AbilityTrigger.ACTIVE : trigger;
        this.eventId = eventId == null ? "" : eventId;
        Map<String, String> copied = new LinkedHashMap<>();
        if (parameters != null) {
            copied.putAll(parameters);
        }
        this.parameters = Collections.unmodifiableMap(copied);
        this.gameTime = gameTime;
        this.speciesId = phenotype == null ? "" : phenotype.speciesId();
    }

    public AbilityHost host() {
        return this.host;
    }

    public ResolvedPhenotype phenotype() {
        return this.phenotype;
    }

    public ResolvedAbility ability() {
        return this.ability;
    }

    public AbilitySpec spec() {
        return this.spec;
    }

    public String abilityId() {
        return this.spec == null ? "" : this.spec.id();
    }

    public AbilityTrigger trigger() {
        return this.trigger;
    }

    public String eventId() {
        return this.eventId;
    }

    public Map<String, String> parameters() {
        return this.parameters;
    }

    public long gameTime() {
        return this.gameTime;
    }

    public String speciesId() {
        return this.speciesId;
    }

    public String param(String key, String fallback) {
        if (key == null) {
            return fallback;
        }
        String value = this.parameters.get(key.trim().toLowerCase(java.util.Locale.ROOT));
        return value == null ? fallback : value;
    }

    public int intParam(String key, int fallback) {
        String value = param(key, null);
        if (value == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    public double doubleParam(String key, double fallback) {
        String value = param(key, null);
        if (value == null) {
            return fallback;
        }
        try {
            double parsed = Double.parseDouble(value.trim());
            return Double.isFinite(parsed) ? parsed : fallback;
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    public boolean booleanParam(String key, boolean fallback) {
        String value = param(key, null);
        if (value == null) {
            return fallback;
        }
        return switch (value.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "true", "1", "yes", "on" -> true;
            case "false", "0", "no", "off" -> false;
            default -> fallback;
        };
    }
}
