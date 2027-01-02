package com.genecore.foundation.phenotype;

import com.genecore.foundation.ability.AbilityExecutionRegistry;
import com.genecore.foundation.ability.SpeciesAbilityAdapterRegistry;

/** Small lifecycle facade that freezes/resets/snapshots all phenotype-side extension registries together. */
public final class PhenotypeRegistries {
    private PhenotypeRegistries() {
    }

    public static void freeze() {
        EffectTypeRegistry.freeze();
        EffectCombinerRegistry.freeze();
        AbilityRegistry.freeze();
        PhenotypeContributors.freeze();
        AppearanceTraitRegistry.freeze();
        AppearanceAdapterRegistry.freeze();
        EffectExecutorRegistry.freeze();
        AbilityExecutionRegistry.freeze();
        SpeciesAbilityAdapterRegistry.freeze();
    }

    public static void resetExtensionsForTesting() {
        EffectTypeRegistry.resetExtensions();
        EffectCombinerRegistry.resetExtensions();
        AbilityRegistry.resetExtensions();
        PhenotypeContributors.resetExtensions();
        AppearanceTraitRegistry.resetExtensions();
        AppearanceAdapterRegistry.resetExtensions();
        EffectExecutorRegistry.resetExtensions();
        AbilityExecutionRegistry.resetExtensionsForTesting();
        SpeciesAbilityAdapterRegistry.resetExtensionsForTesting();
        com.genecore.foundation.adaptation.CreatureSpeciesRegistry.resetExtensionsForTesting();
        com.genecore.foundation.adaptation.CreatureCapabilityRegistry.resetExtensionsForTesting();
        com.genecore.foundation.adaptation.CreatureAdapterRegistry.resetExtensionsForTesting();
    }

    /**
     * Captures every phenotype extension registry (definitions, extension ownership, frozen flag and
     * version counters) so a failed multi-addon commit can restore the exact previous state instead
     * of merely stripping extensions.
     */
    public static Snapshot snapshotState() {
        return new Snapshot(
                EffectTypeRegistry.snapshotState(),
                EffectCombinerRegistry.snapshotState(),
                AbilityRegistry.snapshotState(),
                PhenotypeContributors.snapshotState(),
                AppearanceTraitRegistry.snapshotState(),
                AppearanceAdapterRegistry.snapshotState(),
                EffectExecutorRegistry.snapshotState(),
                AbilityExecutionRegistry.snapshotState(),
                SpeciesAbilityAdapterRegistry.snapshotState());
    }

    public static void restoreState(Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        EffectTypeRegistry.restoreState(snapshot.effectTypes);
        EffectCombinerRegistry.restoreState(snapshot.combiners);
        AbilityRegistry.restoreState(snapshot.abilities);
        PhenotypeContributors.restoreState(snapshot.contributors);
        AppearanceTraitRegistry.restoreState(snapshot.traits);
        AppearanceAdapterRegistry.restoreState(snapshot.adapters);
        EffectExecutorRegistry.restoreState(snapshot.executors);
        AbilityExecutionRegistry.restoreState(snapshot.abilityExecutors);
        SpeciesAbilityAdapterRegistry.restoreState(snapshot.speciesAbilityAdapters);
    }

    public static long version() {
        return EffectTypeRegistry.version() * 31L + EffectCombinerRegistry.version() * 17L
                + AbilityRegistry.version() * 13L + PhenotypeContributors.version()
                + AppearanceTraitRegistry.version() * 7L + AppearanceAdapterRegistry.version()
                + EffectExecutorRegistry.version() * 3L + AbilityExecutionRegistry.version() * 5L
                + SpeciesAbilityAdapterRegistry.version() * 11L
                + com.genecore.foundation.adaptation.CreatureSpeciesRegistry.version() * 19L
                + com.genecore.foundation.adaptation.CreatureCapabilityRegistry.version() * 23L
                + com.genecore.foundation.adaptation.CreatureAdapterRegistry.version() * 29L;
    }

    public static final class Snapshot {
        private final EffectTypeRegistry.Snapshot effectTypes;
        private final EffectCombinerRegistry.Snapshot combiners;
        private final AbilityRegistry.Snapshot abilities;
        private final PhenotypeContributors.Snapshot contributors;
        private final AppearanceTraitRegistry.Snapshot traits;
        private final AppearanceAdapterRegistry.Snapshot adapters;
        private final EffectExecutorRegistry.Snapshot executors;
        private final AbilityExecutionRegistry.Snapshot abilityExecutors;
        private final SpeciesAbilityAdapterRegistry.Snapshot speciesAbilityAdapters;

        private Snapshot(EffectTypeRegistry.Snapshot effectTypes, EffectCombinerRegistry.Snapshot combiners,
                AbilityRegistry.Snapshot abilities, PhenotypeContributors.Snapshot contributors,
                AppearanceTraitRegistry.Snapshot traits, AppearanceAdapterRegistry.Snapshot adapters,
                EffectExecutorRegistry.Snapshot executors, AbilityExecutionRegistry.Snapshot abilityExecutors,
                SpeciesAbilityAdapterRegistry.Snapshot speciesAbilityAdapters) {
            this.effectTypes = effectTypes;
            this.combiners = combiners;
            this.abilities = abilities;
            this.contributors = contributors;
            this.traits = traits;
            this.adapters = adapters;
            this.executors = executors;
            this.abilityExecutors = abilityExecutors;
            this.speciesAbilityAdapters = speciesAbilityAdapters;
        }
    }
}
