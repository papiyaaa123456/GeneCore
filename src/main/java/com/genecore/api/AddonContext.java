package com.genecore.api;

import com.genecore.api.AddonDescriptor;
import com.genecore.api.BehaviorSpec;
import com.genecore.api.ConfigQuery;
import com.genecore.api.ConfigSchemaSpec;
import com.genecore.api.ContentOrigin;
import com.genecore.api.ContentQuery;
import com.genecore.api.DataService;
import com.genecore.api.Diagnostic;
import com.genecore.api.ExtensionDataType;
import com.genecore.api.GeneCategorySpec;
import com.genecore.api.GeneEffectContribution;
import com.genecore.api.GeneSpec;
import com.genecore.api.InheritanceRuleSpec;
import com.genecore.api.MachineSpec;
import com.genecore.api.GuideChapterSpec;
import com.genecore.api.OrganSpec;
import com.genecore.api.ProcessingRecipeSpec;
import com.genecore.api.ScriptExtensionSpec;
import com.genecore.api.SpeciesSpec;
import com.genecore.api.WorldgenSpec;
import com.google.gson.JsonObject;
import java.util.Set;

public interface AddonContext {
    public String namespace();

    public AddonDescriptor descriptor();

    public ContentOrigin origin();

    public ContentQuery content();

    public ConfigQuery config();

    public DataService data();

    /**
     * Open override bus for this addon: replace runtime textures/descriptions and hook or replace
     * gameplay mechanics. Overrides registered during {@code register} are committed only after
     * the addon passes platform validation.
     */
    public default ExtensionOverrides extensions() {
        return ExtensionOverrides.NONE;
    }

    public boolean registerGeneCategory(GeneCategorySpec var1);

    public boolean registerGene(GeneSpec var1);

    public boolean addGeneEffect(GeneEffectContribution var1);

    /**
     * Registers a custom effect type for the unified phenotype resolver. The type id is namespaced
     * with this addon's namespace when omitted; its executor/combiner ids must be registered through
     * {@link #registerEffectExecutor} / {@link #registerEffectCombiner} (or reference core ids).
     */
    public default boolean registerEffectType(com.genecore.foundation.phenotype.EffectTypeSpec spec) {
        return false;
    }

    /** Registers a custom effect executor invoked for resolved effects of types using this id. */
    public default boolean registerEffectExecutor(String executorId,
            com.genecore.foundation.phenotype.EffectExecutor executor) {
        return false;
    }

    /** Registers a custom combination strategy referenced by {@link EffectTypeSpec#combinerId()}. */
    public default boolean registerEffectCombiner(String combinerId,
            com.genecore.foundation.phenotype.EffectCombiner combiner) {
        return false;
    }

    /** Registers an ability definition (declared-only unless executable + executor id are supplied). */
    public default boolean registerAbility(com.genecore.foundation.phenotype.AbilitySpec spec) {
        return false;
    }

    /**
     * Registers a Stage 02 ability executor keyed by a namespaced executor id. The executor is
     * called by the unified {@code AbilityExecutionSystem} with the authoritative resolved
     * phenotype and merged parameters; it never receives raw genes.
     */
    public default boolean registerAbilityExecutor(String executorId,
            com.genecore.foundation.ability.AbilityExecutor executor) {
        return false;
    }

    /**
     * Returns the staged ability override bus for this addon. Use {@link AbilityOverrideBus#replace}
     * to replace a default ability executor or {@link AbilityOverrideBus#cancel} to disable one.
     */
    public default AbilityOverrideBus abilityExecutors() {
        return AbilityOverrideBus.NONE;
    }

    /**
     * Registers a species ability adapter declaring supported/blocked abilities and species
     * parameter overrides. Third-party species should register an adapter instead of modifying
     * GeneCore core code.
     */
    public default boolean registerSpeciesAbilityAdapter(
            com.genecore.foundation.ability.SpeciesAbilityAdapterSpec spec) {
        return false;
    }

    /**
     * Stage 03: unified species adapter registration for vanilla or third-party entities. It
     * records capability declarations in the unified registry and stages any provided species /
     * ability / appearance adapters through their existing authoritative registries.
     */
    public default boolean registerSpeciesAdapter(ExtensionDescriptor descriptor, SpeciesAdapterSpec spec) {
        return false;
    }

    /**
     * Stage 06: registers a unified creature adapter (identity, capability profile, optional
     * ability/appearance contracts, phenotype parameters and data hooks) under the given extension.
     * Legacy Stage 02/03 contracts remain valid and are used as optional fallbacks.
     */
    public default boolean registerCreatureAdapter(ExtensionDescriptor descriptor,
            com.genecore.api.CreatureAdapter adapter) {
        return false;
    }

    /** Stage 06: registers a species identity (entity types, parent categories, default genes/attributes). */
    public default boolean registerCreatureSpecies(ExtensionDescriptor descriptor,
            com.genecore.api.CreatureSpeciesSpec spec) {
        return false;
    }

    /** Stage 06: registers a custom creature capability with parent inheritance and conflict metadata. */
    public default boolean registerCreatureCapability(ExtensionDescriptor descriptor,
            com.genecore.api.CreatureCapabilitySpec spec) {
        return false;
    }

    /** Registers a new appearance trait with its layers, palette, flags and scaling rule. */
    public default boolean registerAppearanceTrait(com.genecore.foundation.phenotype.AppearanceTraitSpec spec) {
        return false;
    }

    /** Registers a third-party or replacement species appearance adapter. */
    public default boolean registerSpeciesAppearanceAdapter(
            com.genecore.foundation.phenotype.SpeciesAppearanceAdapterSpec spec) {
        return false;
    }

    /** Adds visual capabilities to an existing (or previously unregistered) entity type adapter. */
    public default boolean extendSpeciesAppearanceCapabilities(String entityTypeId, Set<String> extraCapabilities) {
        return false;
    }

    /**
     * Registers a synthetic phenotype contributor (for example to attach a custom effect type to
     * genes or species-specific combinations). Higher priority contributors run first; equal
     * priorities follow registration order.
     */
    public default boolean registerPhenotypeContributor(String id, int priority,
            com.genecore.foundation.phenotype.PhenotypeContributor contributor) {
        return false;
    }

    public boolean registerSpecies(SpeciesSpec var1);

    public boolean registerOrgan(OrganSpec var1);

    public boolean registerDataType(ExtensionDataType<?> var1);

    public boolean registerBehavior(BehaviorSpec var1);

    public boolean registerInheritanceRule(InheritanceRuleSpec var1);

    public boolean registerMachine(MachineSpec var1);

    public boolean registerProcessingRecipe(ProcessingRecipeSpec var1);

    public boolean registerGuideChapter(GuideChapterSpec var1);

    public boolean registerWorldgen(WorldgenSpec var1);

    public boolean registerConfig(ConfigSchemaSpec var1);

    public boolean registerScript(ScriptExtensionSpec var1);

    public boolean registerTag(String var1, Set<String> var2);

    public boolean registerJsonData(String var1, JsonObject var2);

    public boolean registerJson(String var1, String var2);

    public void report(Diagnostic var1);
}

