package com.genecore.foundation.ability;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Formal species ability adapter. Declares which abilities a species supports, which are blocked,
 * and species-specific parameter overrides (for example {@code cold_resistance.max_biome_temperature}).
 * An empty {@code supportedAbilities} set follows the open default: every gene-compatible ability
 * is allowed unless explicitly blocked. Appearance adaptation stays in the separate appearance
 * adapter registry.
 */
public record SpeciesAbilityAdapterSpec(String entityTypeId, Set<String> supportedAbilities,
        Set<String> blockedAbilities, Map<String, String> parameters) {

    public SpeciesAbilityAdapterSpec {
        entityTypeId = entityTypeId == null ? "" : entityTypeId.trim().toLowerCase(Locale.ROOT);
        if (entityTypeId.isEmpty() || entityTypeId.indexOf(':') <= 0) {
            throw new IllegalArgumentException("species ability adapter requires a namespaced entity type id");
        }
        Set<String> supported = new LinkedHashSet<>();
        if (supportedAbilities != null) {
            for (String id : supportedAbilities) {
                if (id != null && !id.isBlank()) {
                    supported.add(id.trim().toLowerCase(Locale.ROOT));
                }
            }
        }
        supportedAbilities = Collections.unmodifiableSet(supported);
        Set<String> blocked = new LinkedHashSet<>();
        if (blockedAbilities != null) {
            for (String id : blockedAbilities) {
                if (id != null && !id.isBlank()) {
                    blocked.add(id.trim().toLowerCase(Locale.ROOT));
                }
            }
        }
        blockedAbilities = Collections.unmodifiableSet(blocked);
        Map<String, String> params = new LinkedHashMap<>();
        if (parameters != null) {
            for (Map.Entry<String, String> entry : parameters.entrySet()) {
                if (entry.getKey() != null && !entry.getKey().isBlank() && entry.getValue() != null) {
                    params.put(entry.getKey().trim().toLowerCase(Locale.ROOT), entry.getValue().trim());
                }
            }
        }
        parameters = Collections.unmodifiableMap(params);
    }

    public static SpeciesAbilityAdapterSpec allAbilities(String entityTypeId) {
        return new SpeciesAbilityAdapterSpec(entityTypeId, Set.of(), Set.of(), Map.of());
    }

    public static Builder builder(String entityTypeId) {
        return new Builder(entityTypeId);
    }

    public boolean allows(String abilityId) {
        String id = abilityId == null ? "" : abilityId.trim().toLowerCase(Locale.ROOT);
        if (this.blockedAbilities.contains(id)) {
            return false;
        }
        return this.supportedAbilities.isEmpty() || this.supportedAbilities.contains(id);
    }

    public String overrideFor(String abilityId, String key) {
        String ability = abilityId == null ? "" : abilityId.trim().toLowerCase(Locale.ROOT);
        String param = key == null ? "" : key.trim().toLowerCase(Locale.ROOT);
        String scoped = this.parameters.get(ability + "." + param);
        if (scoped != null) {
            return scoped;
        }
        return this.parameters.get(param);
    }

    public static final class Builder {
        private final String entityTypeId;
        private final Set<String> supported = new LinkedHashSet<>();
        private final Set<String> blocked = new LinkedHashSet<>();
        private final Map<String, String> parameters = new LinkedHashMap<>();

        private Builder(String entityTypeId) {
            this.entityTypeId = entityTypeId;
        }

        public Builder support(String... abilityIds) {
            if (abilityIds != null) {
                for (String id : abilityIds) {
                    if (id != null && !id.isBlank()) {
                        this.supported.add(id);
                    }
                }
            }
            return this;
        }

        public Builder block(String... abilityIds) {
            if (abilityIds != null) {
                for (String id : abilityIds) {
                    if (id != null && !id.isBlank()) {
                        this.blocked.add(id);
                    }
                }
            }
            return this;
        }

        public Builder parameter(String key, Object value) {
            if (key != null && !key.isBlank() && value != null) {
                this.parameters.put(key, String.valueOf(value));
            }
            return this;
        }

        public SpeciesAbilityAdapterSpec build() {
            return new SpeciesAbilityAdapterSpec(this.entityTypeId, this.supported, this.blocked, this.parameters);
        }
    }
}
