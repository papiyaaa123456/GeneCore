package com.genecore.api;

import com.genecore.foundation.ability.SpeciesAbilityAdapterSpec;
import com.genecore.foundation.phenotype.SpeciesAppearanceAdapterSpec;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Stage 03 unified species adapter declaration. One registration can describe a vanilla or
 * third-party entity's supported capabilities plus optional species/ability/appearance adapters.
 * Multiple addons may contribute adapters for the same entity; capabilities are merged and the
 * highest-priority adapter wins for each optional sub-contract.
 */
public record SpeciesAdapterSpec(
        String entityTypeId,
        Set<String> capabilities,
        SpeciesSpec species,
        SpeciesAbilityAdapterSpec abilityAdapter,
        SpeciesAppearanceAdapterSpec appearanceAdapter,
        Map<String, String> metadata) {

    public static final String CAP_SAMPLING = "genecore:sampling";
    public static final String CAP_BREEDING = "genecore:breeding";
    public static final String CAP_GROWTH = "genecore:growth";
    public static final String CAP_PHENOTYPE = "genecore:phenotype";
    public static final String CAP_APPEARANCE = "genecore:appearance";
    public static final String CAP_ABILITY = "genecore:ability";
    public static final String CAP_PRODUCTION = "genecore:production";
    public static final String CAP_INTERACTION = "genecore:interaction";

    public SpeciesAdapterSpec {
        entityTypeId = entityTypeId == null ? "" : entityTypeId.trim();
        capabilities = capabilities == null ? Set.of() : Set.copyOf(capabilities);
        metadata = metadata == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(metadata));
    }

    public boolean supports(String capability) {
        return this.capabilities.contains(capability);
    }

    public static Builder builder(String entityTypeId) {
        return new Builder(entityTypeId);
    }

    public static final class Builder {
        private final String entityTypeId;
        private final Set<String> capabilities = new LinkedHashSet<>();
        private SpeciesSpec species;
        private SpeciesAbilityAdapterSpec abilityAdapter;
        private SpeciesAppearanceAdapterSpec appearanceAdapter;
        private final Map<String, String> metadata = new LinkedHashMap<>();

        private Builder(String entityTypeId) {
            this.entityTypeId = entityTypeId;
        }

        public Builder capability(String capability) {
            if (capability != null && !capability.isBlank()) {
                this.capabilities.add(capability.trim());
            }
            return this;
        }

        public Builder capabilities(Set<String> values) {
            if (values != null) {
                for (String value : values) {
                    this.capability(value);
                }
            }
            return this;
        }

        public Builder species(SpeciesSpec value) {
            this.species = value;
            return this;
        }

        public Builder abilityAdapter(SpeciesAbilityAdapterSpec value) {
            this.abilityAdapter = value;
            return this;
        }

        public Builder appearanceAdapter(SpeciesAppearanceAdapterSpec value) {
            this.appearanceAdapter = value;
            return this;
        }

        public Builder metadata(String key, String value) {
            if (key != null && !key.isBlank() && value != null) {
                this.metadata.put(key, value);
            }
            return this;
        }

        public SpeciesAdapterSpec build() {
            return new SpeciesAdapterSpec(this.entityTypeId, this.capabilities, this.species,
                    this.abilityAdapter, this.appearanceAdapter, this.metadata);
        }
    }
}
