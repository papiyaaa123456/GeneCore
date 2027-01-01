package com.genecore.api;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public record GeneSpec(String id, String category, String sourceSpecies, Set<String> compatibleSpecies, Set<String> conflicts, boolean mutationOnly, int bandSize, int bandColor, List<EffectSpec> effects, List<OrganBindingSpec> organs, List<String> appearanceTraits, List<ProductionSpec> production) {
    public GeneSpec {
        id = id == null ? "" : id.trim();
        category = category == null || category.isBlank() ? "physical" : category.trim().toLowerCase(Locale.ROOT);
        sourceSpecies = sourceSpecies == null ? "" : sourceSpecies.trim();
        compatibleSpecies = compatibleSpecies == null ? Set.of() : Set.copyOf(compatibleSpecies);
        conflicts = conflicts == null ? Set.of() : Set.copyOf(conflicts);
        effects = effects == null ? List.of() : List.copyOf(effects);
        organs = organs == null ? List.of() : List.copyOf(organs);
        appearanceTraits = appearanceTraits == null ? List.of() : List.copyOf(appearanceTraits);
        production = production == null ? List.of() : List.copyOf(production);
    }

    public static Builder builder(String id, String category) {
        return new Builder(id, category);
    }

    public static final class Builder {
        private final String id;
        private final String category;
        private String sourceSpecies = "";
        private final Set<String> compatibleSpecies = new LinkedHashSet<String>();
        private final Set<String> conflicts = new LinkedHashSet<String>();
        private boolean mutationOnly = false;
        private int bandSize = 50;
        private int bandColor = 9234687;
        private final List<EffectSpec> effects = new ArrayList<EffectSpec>();
        private final List<OrganBindingSpec> organs = new ArrayList<OrganBindingSpec>();
        private final List<String> appearanceTraits = new ArrayList<String>();
        private final List<ProductionSpec> production = new ArrayList<ProductionSpec>();

        private Builder(String id, String category) {
            this.id = id;
            this.category = category;
        }

        public Builder sourceSpecies(String value) {
            this.sourceSpecies = value;
            return this;
        }

        public Builder compatibleWith(String speciesId) {
            this.compatibleSpecies.add(speciesId);
            return this;
        }

        public Builder conflictsWith(String geneId) {
            this.conflicts.add(geneId);
            return this;
        }

        public Builder mutationOnly(boolean value) {
            this.mutationOnly = value;
            return this;
        }

        public Builder band(int size, int color) {
            this.bandSize = size;
            this.bandColor = color;
            return this;
        }

        public Builder effect(String kind, String target, float amount, String note) {
            this.effects.add(new EffectSpec(kind, target, amount, note));
            return this;
        }

        public Builder organ(String organId, String slot, String appearanceKey) {
            this.organs.add(new OrganBindingSpec(organId, slot, appearanceKey));
            return this;
        }

        public Builder trait(String trait) {
            this.appearanceTraits.add(trait);
            return this;
        }

        public Builder production(String id, String proteinId, String outputItemId, int outputCount, int cycleTicks, int nutrientCost, String environmentRequirementId) {
            this.production.add(new ProductionSpec(id, proteinId, outputItemId, outputCount, cycleTicks, nutrientCost, environmentRequirementId));
            return this;
        }

        public GeneSpec build() {
            return new GeneSpec(this.id, this.category, this.sourceSpecies, this.compatibleSpecies, this.conflicts, this.mutationOnly, this.bandSize, this.bandColor, this.effects, this.organs, this.appearanceTraits, this.production);
        }
    }

    public record ProductionSpec(String id, String proteinId, String outputItemId, int outputCount, int cycleTicks, int nutrientCost, String environmentRequirementId) {
        public ProductionSpec {
            id = id == null ? "" : id.trim();
            proteinId = proteinId == null ? "" : proteinId.trim();
            outputItemId = outputItemId == null ? "" : outputItemId.trim();
            environmentRequirementId = environmentRequirementId == null || environmentRequirementId.isBlank() ? "any" : environmentRequirementId.trim();
        }
    }

    public record OrganBindingSpec(String organId, String slot, String appearanceKey) {
        public OrganBindingSpec {
            organId = organId == null ? "" : organId.trim();
            slot = slot == null || slot.isBlank() ? "body" : slot.trim();
            appearanceKey = appearanceKey == null ? "" : appearanceKey.trim();
        }
    }

    public record EffectSpec(String kind, String target, float amount, String note) {
        public EffectSpec {
            kind = kind == null ? "ABILITY" : kind.trim().toUpperCase(Locale.ROOT);
            target = target == null ? "" : target.trim();
            note = note == null ? "" : note;
        }
    }
}
