package com.genecore.api;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Stage 03: declarative patch for an existing gene definition. Patches modify the single
 * authoritative {@code GeneRegistry} entry instead of creating a second competing definition.
 * Unset (null) scalar fields leave the existing value untouched.
 */
public record GenePatch(
        String geneId,
        String category,
        String sourceSpecies,
        String mutationOnly,
        Integer bandSize,
        Integer bandColor,
        Set<String> addCompatibleSpecies,
        Set<String> removeCompatibleSpecies,
        Set<String> addConflicts,
        Set<String> removeConflicts,
        List<GeneSpec.EffectSpec> addEffects,
        List<String> addAppearanceTraits,
        List<String> removeAppearanceTraits,
        List<GeneSpec.ProductionSpec> addProduction) {

    public GenePatch {
        geneId = geneId == null ? "" : geneId.trim();
        category = category == null || category.isBlank() ? null : category.trim().toLowerCase(java.util.Locale.ROOT);
        sourceSpecies = sourceSpecies == null || sourceSpecies.isBlank() ? null : sourceSpecies.trim();
        mutationOnly = mutationOnly == null || mutationOnly.isBlank() ? null : mutationOnly.trim();
        addCompatibleSpecies = addCompatibleSpecies == null ? Set.of() : Set.copyOf(addCompatibleSpecies);
        removeCompatibleSpecies = removeCompatibleSpecies == null ? Set.of() : Set.copyOf(removeCompatibleSpecies);
        addConflicts = addConflicts == null ? Set.of() : Set.copyOf(addConflicts);
        removeConflicts = removeConflicts == null ? Set.of() : Set.copyOf(removeConflicts);
        addEffects = addEffects == null ? List.of() : List.copyOf(addEffects);
        addAppearanceTraits = addAppearanceTraits == null ? List.of() : List.copyOf(addAppearanceTraits);
        removeAppearanceTraits = removeAppearanceTraits == null ? List.of() : List.copyOf(removeAppearanceTraits);
        addProduction = addProduction == null ? List.of() : List.copyOf(addProduction);
    }

    public static Builder builder(String geneId) {
        return new Builder(geneId);
    }

    public static final class Builder {
        private final String geneId;
        private String category;
        private String sourceSpecies;
        private String mutationOnly;
        private Integer bandSize;
        private Integer bandColor;
        private final Set<String> addCompatibleSpecies = new LinkedHashSet<>();
        private final Set<String> removeCompatibleSpecies = new LinkedHashSet<>();
        private final Set<String> addConflicts = new LinkedHashSet<>();
        private final Set<String> removeConflicts = new LinkedHashSet<>();
        private final List<GeneSpec.EffectSpec> addEffects = new ArrayList<>();
        private final List<String> addAppearanceTraits = new ArrayList<>();
        private final List<String> removeAppearanceTraits = new ArrayList<>();
        private final List<GeneSpec.ProductionSpec> addProduction = new ArrayList<>();

        private Builder(String geneId) {
            this.geneId = geneId;
        }

        public Builder category(String value) {
            this.category = value;
            return this;
        }

        public Builder sourceSpecies(String value) {
            this.sourceSpecies = value;
            return this;
        }

        public Builder mutationOnly(boolean value) {
            this.mutationOnly = Boolean.toString(value);
            return this;
        }

        public Builder band(int size, int color) {
            this.bandSize = size;
            this.bandColor = color;
            return this;
        }

        public Builder addCompatibleSpecies(String speciesId) {
            this.addCompatibleSpecies.add(speciesId);
            return this;
        }

        public Builder removeCompatibleSpecies(String speciesId) {
            this.removeCompatibleSpecies.add(speciesId);
            return this;
        }

        public Builder addConflict(String geneId) {
            this.addConflicts.add(geneId);
            return this;
        }

        public Builder removeConflict(String geneId) {
            this.removeConflicts.add(geneId);
            return this;
        }

        public Builder addEffect(String kind, String target, float amount, String note) {
            this.addEffects.add(new GeneSpec.EffectSpec(kind, target, amount, note));
            return this;
        }

        public Builder addAppearanceTrait(String traitId) {
            this.addAppearanceTraits.add(traitId);
            return this;
        }

        public Builder removeAppearanceTrait(String traitId) {
            this.removeAppearanceTraits.add(traitId);
            return this;
        }

        public Builder addProduction(String id, String proteinId, String outputItemId, int outputCount,
                int cycleTicks, int nutrientCost, String environmentRequirementId) {
            this.addProduction.add(new GeneSpec.ProductionSpec(id, proteinId, outputItemId, outputCount,
                    cycleTicks, nutrientCost, environmentRequirementId));
            return this;
        }

        public GenePatch build() {
            return new GenePatch(this.geneId, this.category, this.sourceSpecies, this.mutationOnly,
                    this.bandSize, this.bandColor, this.addCompatibleSpecies, this.removeCompatibleSpecies,
                    this.addConflicts, this.removeConflicts, this.addEffects, this.addAppearanceTraits,
                    this.removeAppearanceTraits, this.addProduction);
        }
    }
}
