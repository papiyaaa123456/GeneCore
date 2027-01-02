package com.genecore.extension;

import com.genecore.api.AddonContext;
import com.genecore.api.AddonDescriptor;
import com.genecore.api.AbilityOverrideBus;
import com.genecore.api.BehaviorSpec;
import com.genecore.api.ConfigQuery;
import com.genecore.api.ConfigSchemaSpec;
import com.genecore.api.ContentOrigin;
import com.genecore.api.ContentQuery;
import com.genecore.api.DataService;
import com.genecore.api.Diagnostic;
import com.genecore.api.ExtensionDescriptor;
import com.genecore.api.ExtensionDataType;
import com.genecore.api.ExtensionMode;
import com.genecore.api.ExtensionOverrides;
import com.genecore.api.ExtensionReplacementPolicy;
import com.genecore.api.GeneCategorySpec;
import com.genecore.api.GeneEffectContribution;
import com.genecore.api.GenePatch;
import com.genecore.api.GeneSpec;
import com.genecore.api.MechanicWrapper;
import com.genecore.foundation.ability.SpeciesAbilityAdapterSpec;
import com.genecore.foundation.adaptation.CreatureAdapterRegistry;
import com.genecore.foundation.adaptation.CreatureCapabilityRegistry;
import com.genecore.foundation.adaptation.CreatureSpeciesRegistry;
import com.genecore.foundation.adaptation.SpeciesAdapterRegistry;
import com.genecore.foundation.extension.ContributionRegistry;
import com.genecore.foundation.extension.ExtensionRegistry;
import com.genecore.foundation.gene.GeneRegistry;
import com.genecore.foundation.phenotype.SpeciesAppearanceAdapterSpec;
import com.genecore.api.GuideChapterSpec;
import com.genecore.api.GuidePageSpec;
import com.genecore.api.InheritanceRuleSpec;
import com.genecore.api.MachineSpec;
import com.genecore.api.MechanicHook;
import com.genecore.api.MechanicControlOptions;
import com.genecore.api.MechanicPoint;
import com.genecore.api.OrganSpec;
import com.genecore.api.ProcessingRecipeSpec;
import com.genecore.api.ScriptExtensionSpec;
import com.genecore.api.SpeciesSpec;
import com.genecore.api.TextureTarget;
import com.genecore.api.WorldgenSpec;
import com.genecore.extension.AddonJsonCodec;
import com.genecore.extension.ExtensionPlatform;
import com.genecore.extension.OverrideRegistry;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class AddonSession
implements AddonContext {
    private final ExtensionPlatform platform;
    private final AddonDescriptor descriptor;
    private final ContentOrigin origin;
    private boolean closed;
    private boolean handlerError;
    final Map<String, GeneCategorySpec> geneCategories = new LinkedHashMap<String, GeneCategorySpec>();
    final Map<String, GeneSpec> genes = new LinkedHashMap<String, GeneSpec>();
    final Map<String, GeneEffectContribution> contributions = new LinkedHashMap<String, GeneEffectContribution>();
    final Map<String, SpeciesSpec> species = new LinkedHashMap<String, SpeciesSpec>();
    final Map<String, OrganSpec> organs = new LinkedHashMap<String, OrganSpec>();
    final Map<String, ExtensionDataType<?>> dataTypes = new LinkedHashMap();
    final Map<String, BehaviorSpec> behaviors = new LinkedHashMap<String, BehaviorSpec>();
    final Map<String, InheritanceRuleSpec> inheritanceRules = new LinkedHashMap<String, InheritanceRuleSpec>();
    final Map<String, MachineSpec> machines = new LinkedHashMap<String, MachineSpec>();
    final Map<String, ProcessingRecipeSpec> recipes = new LinkedHashMap<String, ProcessingRecipeSpec>();
    final Map<String, GuideChapterSpec> guideChapters = new LinkedHashMap<String, GuideChapterSpec>();
    final Map<String, WorldgenSpec> worldgen = new LinkedHashMap<String, WorldgenSpec>();
    final Map<String, ScriptExtensionSpec> scripts = new LinkedHashMap<String, ScriptExtensionSpec>();
    final Map<String, ConfigSchemaSpec> configSchemas = new LinkedHashMap<String, ConfigSchemaSpec>();
    final Map<String, Set<String>> tags = new LinkedHashMap<String, Set<String>>();
    final List<StagedTexture> textureOverrides = new ArrayList<StagedTexture>();
    final List<StagedDescription> descriptionOverrides = new ArrayList<StagedDescription>();
    final List<StagedMechanic> mechanicOverrides = new ArrayList<StagedMechanic>();
    final Map<String, ExtensionDescriptor> extensionDescriptors = new LinkedHashMap<>();
    final List<StagedControl> mechanicControls = new ArrayList<>();
    final List<StagedWrapper> mechanicWrappers = new ArrayList<>();
    final List<StagedGeneReplacement> geneReplacements = new ArrayList<>();
    final List<StagedGenePatch> genePatches = new ArrayList<>();
    final List<StagedGeneDisable> geneDisables = new ArrayList<>();
    final List<StagedSpeciesAdapter> speciesAdapters = new ArrayList<>();
    final Map<String, StagedCreatureSpecies> creatureSpeciesStaged = new LinkedHashMap<>();
    final Map<String, StagedCreatureCapability> creatureCapabilitiesStaged = new LinkedHashMap<>();
    final Map<String, StagedCreatureAdapter> creatureAdaptersStaged = new LinkedHashMap<>();
    record StagedCreatureSpecies(ExtensionDescriptor descriptor,
            com.genecore.api.CreatureSpeciesSpec spec) {
    }
    record StagedCreatureCapability(ExtensionDescriptor descriptor,
            com.genecore.api.CreatureCapabilitySpec spec) {
    }
    record StagedCreatureAdapter(ExtensionDescriptor descriptor,
            com.genecore.api.CreatureAdapter adapter) {
    }
    final Map<String, com.genecore.foundation.phenotype.EffectTypeSpec> effectTypes = new LinkedHashMap<>();
    final Map<String, com.genecore.foundation.phenotype.EffectExecutor> effectExecutors = new LinkedHashMap<>();
    final Map<String, com.genecore.foundation.phenotype.EffectCombiner> effectCombiners = new LinkedHashMap<>();
    final Map<String, com.genecore.foundation.phenotype.AbilitySpec> abilities = new LinkedHashMap<>();
    final Map<String, com.genecore.foundation.ability.AbilityExecutor> abilityExecutors = new LinkedHashMap<>();
    final List<StagedAbilityBinding> abilityBindings = new ArrayList<>();
    final Map<String, com.genecore.foundation.ability.SpeciesAbilityAdapterSpec> abilityAdapters = new LinkedHashMap<>();
    final Map<String, ExtensionDescriptor> abilityAdapterDescriptors = new LinkedHashMap<>();
    final Map<String, com.genecore.foundation.phenotype.AppearanceTraitSpec> appearanceTraits = new LinkedHashMap<>();
    final Map<String, com.genecore.foundation.phenotype.SpeciesAppearanceAdapterSpec> appearanceAdapters = new LinkedHashMap<>();
    final Map<String, ExtensionDescriptor> appearanceAdapterDescriptors = new LinkedHashMap<>();
    final Map<String, Set<String>> appearanceCapabilityExtras = new LinkedHashMap<>();
    final Map<String, StagedContributor> phenotypeContributors = new LinkedHashMap<>();
    record StagedContributor(int priority, com.genecore.foundation.phenotype.PhenotypeContributor contributor) {
    }
    private final ExtensionOverrides overrides = new SessionOverrides();
    private final AbilityOverrideBus abilityOverrides = new SessionAbilityOverrides();
    private boolean descriptorsCommitted;

    private final class SessionAbilityOverrides implements AbilityOverrideBus {
        private String resolveAbilityId(String abilityId) {
            String trimmed = abilityId == null ? "" : abilityId.trim().toLowerCase(java.util.Locale.ROOT);
            String normalized = com.genecore.foundation.ability.AbilityExecutionRegistry
                    .normalizeAbilityId(trimmed);
            if (com.genecore.foundation.phenotype.AbilityRegistry.get(normalized) != null) {
                return normalized;
            }
            return trimmed.indexOf(':') >= 0 ? normalized
                    : com.genecore.foundation.ability.AbilityExecutionRegistry
                            .normalizeAbilityId(AddonSession.this.namespaced(trimmed));
        }

        @Override
        public String owner() {
            return AddonSession.this.descriptor.id();
        }

        @Override
        public void replace(String abilityId, String executorId, int priority,
                com.genecore.foundation.ability.AbilityExecutor executor) {
            if (!AddonSession.this.checkOpen("ability executor replacement")) {
                return;
            }
            if (abilityId == null || abilityId.isBlank() || executor == null) {
                AddonSession.this.reject("INVALID_ABILITY_BINDING",
                        "ability id and executor are required for replacement");
                return;
            }
            String normalizedAbility = this.resolveAbilityId(abilityId);
            String normalizedExecutor = executorId == null || executorId.isBlank()
                    ? "ability_" + normalizedAbility.replace(':', '_') + "_override"
                    : AddonSession.this.namespaced(executorId);
            AddonSession.this.abilityBindings.add(new StagedAbilityBinding(normalizedAbility,
                    com.genecore.foundation.ability.AbilityExecutionRegistry.BindingKind.REPLACE,
                    priority, normalizedExecutor, executor, "", AddonSession.this.extensionIdFor("ability")));
        }

        @Override
        public void cancel(String abilityId, int priority, String reason) {
            if (!AddonSession.this.checkOpen("ability executor cancellation")) {
                return;
            }
            if (abilityId == null || abilityId.isBlank()) {
                AddonSession.this.reject("INVALID_ABILITY_BINDING", "ability id is required for cancellation");
                return;
            }
            String normalizedAbility = this.resolveAbilityId(abilityId);
            AddonSession.this.abilityBindings.add(new StagedAbilityBinding(normalizedAbility,
                    com.genecore.foundation.ability.AbilityExecutionRegistry.BindingKind.CANCEL,
                    priority, "", null, reason == null || reason.isBlank() ? "ABILITY_CANCELLED" : reason,
                    AddonSession.this.extensionIdFor("ability")));
        }
    }

    record StagedTexture(ExtensionDescriptor descriptor, TextureTarget target, String targetKey,
            String replacementKey, int priority) {
        StagedTexture(TextureTarget target, String targetKey, String replacementKey, int priority) {
            this(null, target, targetKey, replacementKey, priority);
        }
    }

    record StagedDescription(ExtensionDescriptor descriptor, String translationKey, String text,
            int priority) {
        StagedDescription(String translationKey, String text, int priority) {
            this(null, translationKey, text, priority);
        }
    }

    record StagedMechanic(MechanicPoint point, String hookId, int priority, boolean replacesDefault,
            MechanicHook hook) {
    }

    record StagedControl(ExtensionDescriptor descriptor, MechanicPoint point, ExtensionMode mode,
            MechanicControlOptions options, MechanicHook hook, MechanicHook fallback) {
    }

    record StagedWrapper(ExtensionDescriptor descriptor, MechanicPoint point,
            MechanicControlOptions options, MechanicWrapper wrapper) {
    }

    record StagedGeneReplacement(ExtensionDescriptor descriptor, GeneSpec replacement) {
    }

    record StagedGenePatch(ExtensionDescriptor descriptor, GenePatch patch) {
    }

    record StagedGeneDisable(ExtensionDescriptor descriptor, String geneId) {
    }

    record StagedSpeciesAdapter(ExtensionDescriptor descriptor, com.genecore.api.SpeciesAdapterSpec spec) {
    }

    record StagedAbilityBinding(String abilityId, com.genecore.foundation.ability.AbilityExecutionRegistry.BindingKind kind,
            int priority, String executorId, com.genecore.foundation.ability.AbilityExecutor executor,
            String reason, String extensionId) {
    }

    /**
     * Resolves the extension that owns a legacy/addon contribution. An explicit descriptor whose
     * {@code targetSystem} matches the requested system wins; otherwise one deterministic synthetic
     * descriptor is created per addon/system so every resource is lifecycle-managed and can be
     * disabled, uninstalled and re-registered without touching GeneCore source.
     */
    String extensionIdFor(String targetSystem) {
        String system = targetSystem == null ? "content" : targetSystem.trim().toLowerCase(java.util.Locale.ROOT);
        for (ExtensionDescriptor descriptor : this.extensionDescriptors.values()) {
            if (descriptor.targetSystem().equalsIgnoreCase(system)) {
                return descriptor.extensionId();
            }
        }
        String suffix = system.replaceAll("[^a-z0-9_]", "_");
        String id = this.descriptor.id() + ":legacy_" + suffix;
        if (this.descriptorsCommitted) {
            // All staged systems are bound in prepareExtensionBindings() before descriptor
            // registration; reaching here after commit needs no new synthetic descriptor.
            return id;
        }
        ExtensionDescriptor synthetic = this.extensionDescriptors.computeIfAbsent(id, key -> {
            ExtensionDescriptor built = ExtensionDescriptor.builder(key, this.descriptor.id(), this.descriptor.version())
                    .targetSystem(system)
                    .priority(-1000)
                    .metadata("synthetic", "true")
                    .metadata("legacySystem", system)
                    .build();
            return built;
        });
        return synthetic.extensionId();
    }

    /** Ensures every legacy/old-API staged item has a stable owning descriptor before registration. */
    void prepareExtensionBindings() {
        if (!this.geneCategories.isEmpty() || !this.genes.isEmpty() || !this.contributions.isEmpty()) {
            this.extensionIdFor("gene");
        }
        if (!this.species.isEmpty()) this.extensionIdFor("species");
        if (!this.organs.isEmpty()) this.extensionIdFor("organ");
        if (!this.dataTypes.isEmpty()) this.extensionIdFor("data");
        if (!this.behaviors.isEmpty()) this.extensionIdFor("behavior");
        if (!this.inheritanceRules.isEmpty()) this.extensionIdFor("inheritance");
        if (!this.machines.isEmpty()) this.extensionIdFor("machine");
        if (!this.recipes.isEmpty()) this.extensionIdFor("recipe");
        if (!this.guideChapters.isEmpty()) this.extensionIdFor("guide");
        if (!this.worldgen.isEmpty()) this.extensionIdFor("worldgen");
        if (!this.scripts.isEmpty()) this.extensionIdFor("script");
        if (!this.tags.isEmpty()) this.extensionIdFor("tag");
        if (!this.configSchemas.isEmpty()) this.extensionIdFor("config");
        if (!this.textureOverrides.isEmpty()) this.extensionIdFor("texture");
        if (!this.descriptionOverrides.isEmpty()) this.extensionIdFor("description");
        if (!this.mechanicOverrides.isEmpty()) this.extensionIdFor("mechanic");
        if (!this.abilityExecutors.isEmpty() || !this.abilityBindings.isEmpty() || !this.abilities.isEmpty()) {
            this.extensionIdFor("ability");
        }
        if (!this.effectTypes.isEmpty() || !this.effectExecutors.isEmpty() || !this.effectCombiners.isEmpty()
                || !this.phenotypeContributors.isEmpty()) {
            this.extensionIdFor("phenotype");
        }
        if (!this.abilityAdapters.isEmpty()) {
            boolean unowned = false;
            for (String entity : this.abilityAdapters.keySet()) {
                if (!this.abilityAdapterDescriptors.containsKey(entity)) {
                    unowned = true;
                    break;
                }
            }
            if (unowned) this.extensionIdFor("species_ability");
        }
        if (!this.appearanceTraits.isEmpty() || !this.appearanceCapabilityExtras.isEmpty()
                || !this.appearanceAdapters.isEmpty()) {
            boolean unowned = !this.appearanceTraits.isEmpty() || !this.appearanceCapabilityExtras.isEmpty();
            if (!unowned) {
                for (String entity : this.appearanceAdapters.keySet()) {
                    if (!this.appearanceAdapterDescriptors.containsKey(entity)) {
                        unowned = true;
                        break;
                    }
                }
            }
            if (unowned) this.extensionIdFor("appearance");
        }
    }

    /** Registers staged descriptors before any content commit so contributions can resolve state. */
    void commitDescriptors() {
        if (!this.extensionDescriptors.isEmpty()
                && !ExtensionRegistry.registerAll(new ArrayList<>(this.extensionDescriptors.values()))) {
            throw new IllegalStateException("extension descriptor registration failed for " + this.descriptor.id());
        }
        this.descriptorsCommitted = true;
    }

    AddonSession(ExtensionPlatform platform, AddonDescriptor descriptor) {
        this.platform = platform;
        this.descriptor = descriptor;
        this.origin = ContentOrigin.addonOrigin(descriptor.id(), descriptor.name());
    }

    @Override
    public String namespace() {
        return this.descriptor.id();
    }

    @Override
    public AddonDescriptor descriptor() {
        return this.descriptor;
    }

    @Override
    public ContentOrigin origin() {
        return this.origin;
    }

    @Override
    public ContentQuery content() {
        return this.platform.content();
    }

    @Override
    public ConfigQuery config() {
        return this.platform.config();
    }

    @Override
    public DataService data() {
        return this.platform.data();
    }

    @Override
    public ExtensionOverrides extensions() {
        return this.overrides;
    }

    /** Commits staged overrides after this session passed validation; called by ExtensionPlatform.freeze. */
    void commitOverrides(int order) {
        String textureExtension = this.extensionIdFor("texture");
        for (StagedTexture entry : this.textureOverrides) {
            if (entry.descriptor() != null) {
                if (!OverrideRegistry.registerStructuredTexture(entry.descriptor(), order, entry.target(),
                        entry.targetKey(), entry.replacementKey(), entry.priority())) {
                    throw new IllegalStateException("texture override rejected: " + entry.targetKey());
                }
            } else {
                String cid = ContributionRegistry.register(textureExtension, this.descriptor.id(), "texture",
                        "texture_override", entry.target().name() + ":" + entry.targetKey(), entry.priority(),
                        ExtensionReplacementPolicy.ALLOW);
                OverrideRegistry.registerTrackedTexture(this.descriptor.id(), order, entry.target(),
                        entry.targetKey(), entry.replacementKey(), entry.priority(), textureExtension, cid,
                        false);
            }
        }
        String descriptionExtension = this.extensionIdFor("description");
        for (StagedDescription entry : this.descriptionOverrides) {
            if (entry.descriptor() != null) {
                if (!OverrideRegistry.registerStructuredDescription(entry.descriptor(), order,
                        entry.translationKey(), entry.text(), entry.priority())) {
                    throw new IllegalStateException("description override rejected: " + entry.translationKey());
                }
            } else {
                String cid = ContributionRegistry.register(descriptionExtension, this.descriptor.id(), "description",
                        "description_override", entry.translationKey(), entry.priority(),
                        ExtensionReplacementPolicy.ALLOW);
                OverrideRegistry.registerTrackedDescription(this.descriptor.id(), order, entry.translationKey(),
                        entry.text(), entry.priority(), descriptionExtension, cid, false);
            }
        }
        String mechanicExtension = this.extensionIdFor("mechanic");
        for (StagedMechanic entry : this.mechanicOverrides) {
            String cid = ContributionRegistry.register(mechanicExtension, this.descriptor.id(), "mechanic",
                    "mechanic_legacy", entry.point().id(), entry.priority(),
                    ExtensionReplacementPolicy.ALLOW);
            OverrideRegistry.registerTrackedMechanic(this.descriptor.id(), order, entry.point(), entry.hookId(),
                    entry.priority(), entry.replacesDefault(), entry.hook(), mechanicExtension, cid);
        }
        for (StagedControl entry : this.mechanicControls) {
            if (!OverrideRegistry.registerControl(entry.descriptor(), order, entry.point(), entry.mode(),
                    entry.options(), entry.hook(), entry.fallback())) {
                throw new IllegalStateException("controlled mechanism rejected: " + entry.point().id());
            }
        }
        for (StagedWrapper entry : this.mechanicWrappers) {
            if (!OverrideRegistry.registerWrapper(entry.descriptor(), order, entry.point(), entry.options(),
                    entry.wrapper())) {
                throw new IllegalStateException("mechanic wrapper rejected: " + entry.point().id());
            }
        }
        for (StagedGeneReplacement entry : this.geneReplacements) {
            String id = com.genecore.foundation.gene.GeneDefinition.normalize(entry.replacement().id());
            String cid = ContributionRegistry.register(entry.descriptor(), "gene", "gene_replace", id,
                    entry.descriptor().priority());
            if (!GeneRegistry.replaceDefinition(id, ExtensionPlatform.toGeneDefinition(entry.replacement()),
                    entry.descriptor().ownerModId(), true, entry.descriptor().extensionId(), cid,
                    entry.descriptor().priority())) {
                throw new IllegalStateException("gene replacement rejected: " + entry.replacement().id());
            }
        }
        for (StagedGenePatch entry : this.genePatches) {
            String id = com.genecore.foundation.gene.GeneDefinition.normalize(entry.patch().geneId());
            String cid = ContributionRegistry.register(entry.descriptor(), "gene", "gene_patch", id,
                    entry.descriptor().priority());
            if (!GeneRegistry.patchDefinition(entry.patch().geneId(), entry.patch(),
                    entry.descriptor().ownerModId(), true, entry.descriptor().extensionId(), cid,
                    entry.descriptor().priority())) {
                throw new IllegalStateException("gene patch rejected: " + entry.patch().geneId());
            }
        }
        for (StagedGeneDisable entry : this.geneDisables) {
            String id = com.genecore.foundation.gene.GeneDefinition.normalize(entry.geneId());
            String cid = ContributionRegistry.register(entry.descriptor(), "gene", "gene_disable", id,
                    entry.descriptor().priority());
            if (!GeneRegistry.disableGene(entry.geneId(), entry.descriptor().ownerModId(),
                    entry.descriptor().extensionId(), cid, entry.descriptor().priority())) {
                throw new IllegalStateException("gene disable rejected: " + entry.geneId());
            }
        }
        for (StagedSpeciesAdapter entry : this.speciesAdapters) {
            if (!SpeciesAdapterRegistry.register(entry.descriptor(), entry.spec())) {
                throw new IllegalStateException("species adapter rejected: " + entry.spec().entityTypeId());
            }
        }
        this.commitCreatureAdaptation();
    }

    /** Stage 06 commit phase: species/capabilities first, then creature adapters under same lifecycle. */
    void commitCreatureAdaptation() {
        for (StagedCreatureSpecies entry : this.creatureSpeciesStaged.values()) {
            if (!CreatureSpeciesRegistry.registerExtension(entry.descriptor(), entry.spec())) {
                throw new IllegalStateException("creature species rejected: " + entry.spec().id());
            }
        }
        for (StagedCreatureCapability entry : this.creatureCapabilitiesStaged.values()) {
            if (!CreatureCapabilityRegistry.registerExtension(entry.descriptor(), entry.spec())) {
                throw new IllegalStateException("creature capability rejected: " + entry.spec().id());
            }
        }
        for (StagedCreatureAdapter entry : this.creatureAdaptersStaged.values()) {
            if (CreatureAdapterRegistry.registerExtension(entry.descriptor(), entry.adapter()).isEmpty()) {
                throw new IllegalStateException("creature adapter rejected: " + entry.adapter().id());
            }
        }
    }

    private boolean stageCreatureDescriptor(ExtensionDescriptor descriptor, String what) {
        if (descriptor == null || !ExtensionPlatform.isNamespacedId(descriptor.extensionId())
                || !this.descriptor.id().equals(descriptor.ownerModId())
                || !descriptor.extensionId().startsWith(this.descriptor.id() + ":")) {
            return this.reject("EXTENSION_OWNER_MISMATCH",
                    what + " descriptor must belong to addon namespace " + this.descriptor.id());
        }
        ExtensionDescriptor existing = this.extensionDescriptors.get(descriptor.extensionId());
        if (existing != null && !existing.equals(descriptor)) {
            return this.reject("DUPLICATE_EXTENSION_ID",
                    "extension already declared in this addon: " + descriptor.extensionId());
        }
        this.extensionDescriptors.put(descriptor.extensionId(), descriptor);
        return true;
    }

    private final class SessionOverrides implements ExtensionOverrides {
        @Override
        public String owner() {
            return AddonSession.this.descriptor.id();
        }

        @Override
        public void texture(TextureTarget target, String targetKey, String replacementKey, int priority) {
            if (!AddonSession.this.checkOpen("texture override")) {
                return;
            }
            if (target == null || targetKey == null || !ExtensionPlatform.isNamespacedId(targetKey.trim())) {
                AddonSession.this.reject("INVALID_TEXTURE_OVERRIDE", "texture target key must be namespace:path: " + targetKey);
                return;
            }
            if (replacementKey == null || !ExtensionPlatform.isNamespacedId(replacementKey.trim())) {
                AddonSession.this.reject("INVALID_TEXTURE_OVERRIDE", "replacement texture must be namespace:path: " + replacementKey);
                return;
            }
            AddonSession.this.textureOverrides.add(new StagedTexture(target, targetKey.trim(),
                    replacementKey.trim(), priority));
        }

        @Override
        public void description(String translationKey, String text, int priority) {
            if (!AddonSession.this.checkOpen("description override")) {
                return;
            }
            if (translationKey == null || translationKey.isBlank() || text == null) {
                AddonSession.this.reject("INVALID_DESCRIPTION_OVERRIDE", "description key and literal text are required");
                return;
            }
            AddonSession.this.descriptionOverrides.add(new StagedDescription(translationKey.trim(), text, priority));
        }

        @Override
        public boolean description(ExtensionDescriptor descriptor, String translationKey, String text,
                int priority) {
            if (!AddonSession.this.checkOpen("description override")) {
                return false;
            }
            if (descriptor == null || translationKey == null || translationKey.isBlank() || text == null) {
                return AddonSession.this.reject("INVALID_DESCRIPTION_OVERRIDE",
                        "descriptor, description key and literal text are required");
            }
            if (!this.stageDescriptor(descriptor, "description override")) {
                return false;
            }
            AddonSession.this.descriptionOverrides.add(new StagedDescription(descriptor,
                    translationKey.trim(), text, priority));
            return true;
        }

        @Override
        public boolean texture(ExtensionDescriptor descriptor, TextureTarget target, String targetKey,
                String replacementKey, int priority) {
            if (!AddonSession.this.checkOpen("texture override")) {
                return false;
            }
            if (descriptor == null || target == null || targetKey == null
                    || !ExtensionPlatform.isNamespacedId(targetKey.trim())) {
                return AddonSession.this.reject("INVALID_TEXTURE_OVERRIDE",
                        "descriptor and texture target key namespace:path are required");
            }
            if (replacementKey == null || !ExtensionPlatform.isNamespacedId(replacementKey.trim())) {
                return AddonSession.this.reject("INVALID_TEXTURE_OVERRIDE",
                        "replacement texture must be namespace:path: " + replacementKey);
            }
            if (!this.stageDescriptor(descriptor, "texture override")) {
                return false;
            }
            AddonSession.this.textureOverrides.add(new StagedTexture(descriptor, target,
                    targetKey.trim(), replacementKey.trim(), priority));
            return true;
        }

        @Override
        public void mechanic(MechanicPoint point, String hookId, int priority, MechanicHook hook,
                boolean replacesDefault) {
            if (!AddonSession.this.checkOpen("mechanic hook")) {
                return;
            }
            if (point == null || hookId == null || hookId.isBlank() || hook == null) {
                AddonSession.this.reject("INVALID_MECHANIC_OVERRIDE", "mechanic point, hook id and handler are required");
                return;
            }
            AddonSession.this.mechanicOverrides.add(new StagedMechanic(point, hookId.trim(), priority,
                    replacesDefault, hook));
        }

        private boolean stageDescriptor(ExtensionDescriptor descriptor, String what) {
            if (descriptor == null) {
                return AddonSession.this.reject("INVALID_EXTENSION_DESCRIPTOR", what + " requires a descriptor");
            }
            if (!ExtensionPlatform.isNamespacedId(descriptor.extensionId())) {
                return AddonSession.this.reject("INVALID_EXTENSION_ID",
                        "extension id must be namespace:path: " + descriptor.extensionId());
            }
            if (!AddonSession.this.descriptor.id().equals(descriptor.ownerModId())) {
                return AddonSession.this.reject("EXTENSION_OWNER_MISMATCH",
                        "ownerModId must match addon id " + AddonSession.this.descriptor.id());
            }
            if (!descriptor.extensionId().startsWith(AddonSession.this.descriptor.id() + ":")) {
                return AddonSession.this.reject("EXTENSION_NAMESPACE_MISMATCH",
                        "extension id must be inside addon namespace: " + descriptor.extensionId());
            }
            ExtensionDescriptor existing = AddonSession.this.extensionDescriptors.get(descriptor.extensionId());
            if (existing != null && !existing.equals(descriptor)) {
                return AddonSession.this.reject("DUPLICATE_EXTENSION_ID",
                        "extension already declared in this addon: " + descriptor.extensionId());
            }
            AddonSession.this.extensionDescriptors.put(descriptor.extensionId(), descriptor);
            return true;
        }

        private boolean validMode(ExtensionDescriptor descriptor, ExtensionMode mode, MechanicHook hook,
                MechanicHook fallback) {
            if (mode == null) {
                return AddonSession.this.reject("INVALID_EXTENSION_MODE", "extension mode is required");
            }
            if (mode == ExtensionMode.WRAP) {
                return AddonSession.this.reject("INVALID_MECHANIC_CONTROL",
                        "mode wrap must be registered via wrap()");
            }
            if (descriptor.replacementPolicy() == ExtensionReplacementPolicy.ADDITIVE_ONLY
                    && !mode.isAdditiveOnly()) {
                return AddonSession.this.reject("EXTENSION_POLICY_DENIED",
                        "ADDITIVE_ONLY extension cannot use mode " + mode.id());
            }
            boolean needsHook = mode == ExtensionMode.APPEND || mode == ExtensionMode.MODIFY
                    || mode == ExtensionMode.REPLACE || mode == ExtensionMode.TAKEOVER
                    || mode == ExtensionMode.FALLBACK;
            if (needsHook && hook == null && !(mode == ExtensionMode.FALLBACK && fallback != null)) {
                return AddonSession.this.reject("INVALID_MECHANIC_OVERRIDE",
                        "mode " + mode.id() + " requires a hook");
            }
            return true;
        }

        @Override
        public boolean declare(ExtensionDescriptor descriptor) {
            if (!AddonSession.this.checkOpen("extension declaration")) {
                return false;
            }
            return this.stageDescriptor(descriptor, "extension declaration");
        }

        @Override
        public boolean control(ExtensionDescriptor descriptor, MechanicPoint point, ExtensionMode mode,
                MechanicHook hook, MechanicHook fallback) {
            return control(descriptor, point, mode, MechanicControlOptions.defaults(), hook, fallback);
        }

        @Override
        public boolean control(ExtensionDescriptor descriptor, MechanicPoint point, ExtensionMode mode,
                MechanicControlOptions options, MechanicHook hook, MechanicHook fallback) {
            if (!AddonSession.this.checkOpen("typed mechanic control")) {
                return false;
            }
            if (point == null) {
                return AddonSession.this.reject("INVALID_MECHANIC_OVERRIDE", "mechanic point is required");
            }
            if (!this.stageDescriptor(descriptor, "mechanic control")) {
                return false;
            }
            if (!this.validMode(descriptor, mode, hook, fallback)) {
                return false;
            }
            MechanicControlOptions effective = options == null ? MechanicControlOptions.defaults() : options;
            if (effective.replacesExtensionId().equals(descriptor.extensionId())
                    || effective.dependsOn().contains(descriptor.extensionId())
                    || effective.conflictsWith().contains(descriptor.extensionId())) {
                return AddonSession.this.reject("INVALID_MECHANIC_OPTIONS",
                        "mechanic options cannot reference the contribution's own extension id");
            }
            AddonSession.this.mechanicControls.add(new StagedControl(descriptor, point, mode, effective, hook, fallback));
            return true;
        }

        @Override
        public boolean wrap(ExtensionDescriptor descriptor, MechanicPoint point, MechanicWrapper wrapper) {
            return wrap(descriptor, point, MechanicControlOptions.defaults(), wrapper);
        }

        @Override
        public boolean wrap(ExtensionDescriptor descriptor, MechanicPoint point, MechanicControlOptions options,
                MechanicWrapper wrapper) {
            if (!AddonSession.this.checkOpen("mechanic wrapper")) {
                return false;
            }
            if (point == null || wrapper == null) {
                return AddonSession.this.reject("INVALID_MECHANIC_OVERRIDE",
                        "mechanic point and wrapper are required");
            }
            if (!this.stageDescriptor(descriptor, "mechanic wrapper")) {
                return false;
            }
            if (descriptor.replacementPolicy() == ExtensionReplacementPolicy.ADDITIVE_ONLY
                    && !ExtensionMode.WRAP.isAdditiveOnly()) {
                return AddonSession.this.reject("EXTENSION_POLICY_DENIED", "WRAP is not allowed by policy");
            }
            MechanicControlOptions effective = options == null ? MechanicControlOptions.defaults() : options;
            AddonSession.this.mechanicWrappers.add(new StagedWrapper(descriptor, point, effective, wrapper));
            return true;
        }

        @Override
        public boolean setEnabled(String extensionId, boolean enabled) {
            return false;
        }

        @Override
        public java.util.List<com.genecore.api.ExtensionStatus> extensionStatuses() {
            return ExtensionRegistry.all();
        }

        @Override
        public boolean replaceGene(ExtensionDescriptor descriptor, GeneSpec replacement) {
            if (!AddonSession.this.checkOpen("gene replacement")) {
                return false;
            }
            if (replacement == null || replacement.id().isBlank()) {
                return AddonSession.this.reject("INVALID_GENE_REPLACEMENT", "gene replacement is required");
            }
            if (!this.stageDescriptor(descriptor, "gene replacement")) {
                return false;
            }
            if (descriptor.replacementPolicy() == ExtensionReplacementPolicy.ADDITIVE_ONLY) {
                return AddonSession.this.reject("EXTENSION_POLICY_DENIED",
                        "ADDITIVE_ONLY extension cannot replace a gene");
            }
            AddonSession.this.geneReplacements.add(new StagedGeneReplacement(descriptor, replacement));
            return true;
        }

        @Override
        public boolean patchGene(ExtensionDescriptor descriptor, GenePatch patch) {
            if (!AddonSession.this.checkOpen("gene patch")) {
                return false;
            }
            if (patch == null || patch.geneId().isBlank()) {
                return AddonSession.this.reject("INVALID_GENE_PATCH", "gene patch target is required");
            }
            if (!this.stageDescriptor(descriptor, "gene patch")) {
                return false;
            }
            if (descriptor.replacementPolicy() == ExtensionReplacementPolicy.ADDITIVE_ONLY) {
                return AddonSession.this.reject("EXTENSION_POLICY_DENIED",
                        "ADDITIVE_ONLY extension cannot patch a gene");
            }
            AddonSession.this.genePatches.add(new StagedGenePatch(descriptor, patch));
            return true;
        }

        @Override
        public boolean disableGene(ExtensionDescriptor descriptor, String geneId) {
            if (!AddonSession.this.checkOpen("gene disable")) {
                return false;
            }
            if (geneId == null || geneId.isBlank()) {
                return AddonSession.this.reject("INVALID_GENE_DISABLE", "gene id is required");
            }
            if (!this.stageDescriptor(descriptor, "gene disable")) {
                return false;
            }
            if (descriptor.replacementPolicy() == ExtensionReplacementPolicy.ADDITIVE_ONLY) {
                return AddonSession.this.reject("EXTENSION_POLICY_DENIED",
                        "ADDITIVE_ONLY extension cannot disable a gene");
            }
            AddonSession.this.geneDisables.add(new StagedGeneDisable(descriptor, geneId));
            return true;
        }
    }

    private String namespaced(String id) {
        String trimmed = id == null ? "" : id.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        return trimmed.indexOf(':') >= 0 ? trimmed : this.descriptor.id() + ":" + trimmed;
    }

    @Override
    public boolean registerEffectType(com.genecore.foundation.phenotype.EffectTypeSpec spec) {
        if (spec == null) {
            return false;
        }
        String id = this.namespaced(spec.id());
        if (id.isEmpty() || !this.uniqueId(id, this.effectTypes, "effect type")) {
            return false;
        }
        String executorId = this.namespaced(spec.executorId());
        String combinerId = this.namespaced(spec.combinerId());
        if (!executorId.isEmpty() && !ExtensionPlatform.isNamespacedId(executorId)) {
            return this.reject("INVALID_EFFECT_EXECUTOR_ID", "effect executor id must be namespace:path: " + executorId);
        }
        if (!combinerId.isEmpty() && !ExtensionPlatform.isNamespacedId(combinerId)) {
            return this.reject("INVALID_EFFECT_COMBINER_ID", "effect combiner id must be namespace:path: " + combinerId);
        }
        this.effectTypes.put(id, new com.genecore.foundation.phenotype.EffectTypeSpec(id, spec.allowedRules(),
                spec.defaultRule(), executorId, combinerId));
        return true;
    }

    @Override
    public boolean registerEffectExecutor(String executorId, com.genecore.foundation.phenotype.EffectExecutor executor) {
        if (executor == null) {
            return false;
        }
        String id = this.namespaced(executorId);
        if (id.isEmpty() || !this.uniqueId(id, this.effectExecutors, "effect executor")) {
            return false;
        }
        this.effectExecutors.put(id, executor);
        return true;
    }

    @Override
    public boolean registerEffectCombiner(String combinerId, com.genecore.foundation.phenotype.EffectCombiner combiner) {
        if (combiner == null) {
            return false;
        }
        String id = this.namespaced(combinerId);
        if (id.isEmpty() || !this.uniqueId(id, this.effectCombiners, "effect combiner")) {
            return false;
        }
        this.effectCombiners.put(id, combiner);
        return true;
    }

    @Override
    public boolean registerAbility(com.genecore.foundation.phenotype.AbilitySpec spec) {
        if (spec == null) {
            return false;
        }
        String id = this.namespaced(spec.id());
        if (id.isEmpty() || !this.uniqueId(id, this.abilities, "ability")) {
            return false;
        }
        String executorId = this.namespaced(spec.executorId());
        String oldPrefix = "ability.genecore." + spec.id();
        String displayKey = spec.displayKey().equals(oldPrefix) ? "ability." + id.replace(':', '.') : spec.displayKey();
        String descKey = spec.descriptionKey().equals(oldPrefix + ".desc")
                ? displayKey + ".desc" : spec.descriptionKey();
        this.abilities.put(id, new com.genecore.foundation.phenotype.AbilitySpec(id, displayKey, descKey,
                spec.executable(), executorId, spec.trigger(), spec.cooldownTicks(), spec.priority(),
                spec.eventIds(), spec.parameters()));
        return true;
    }

    @Override
    public boolean registerAbilityExecutor(String executorId,
            com.genecore.foundation.ability.AbilityExecutor executor) {
        if (executor == null) {
            return false;
        }
        String id = this.namespaced(executorId);
        if (id.isEmpty() || !this.uniqueId(id, this.abilityExecutors, "ability executor")) {
            return false;
        }
        this.abilityExecutors.put(id, executor);
        return true;
    }

    @Override
    public AbilityOverrideBus abilityExecutors() {
        return this.abilityOverrides;
    }

    @Override
    public boolean registerSpeciesAbilityAdapter(
            com.genecore.foundation.ability.SpeciesAbilityAdapterSpec spec) {
        if (spec == null || !this.checkOpen("species ability adapter")) {
            return false;
        }
        String entityTypeId = spec.entityTypeId();
        if (!ExtensionPlatform.isNamespacedId(entityTypeId)) {
            return this.reject("INVALID_SPECIES_ABILITY_ADAPTER",
                    "species ability adapter entity type must be namespace:path: " + entityTypeId);
        }
        if (this.abilityAdapters.containsKey(entityTypeId)) {
            return this.reject("DUPLICATE_ID",
                    "species ability adapter already registered in this addon: " + entityTypeId);
        }
        this.abilityAdapters.put(entityTypeId, spec);
        return true;
    }

    @Override
    public boolean registerSpeciesAdapter(ExtensionDescriptor descriptor,
            com.genecore.api.SpeciesAdapterSpec spec) {
        if (!this.checkOpen("species adapter")) {
            return false;
        }
        if (descriptor == null || spec == null
                || !ExtensionPlatform.isNamespacedId(spec.entityTypeId())
                || spec.entityTypeId().equals(com.genecore.foundation.phenotype.SpeciesAppearanceAdapterSpec.FALLBACK_ID)) {
            return this.reject("INVALID_SPECIES_ADAPTER",
                    "species adapter requires descriptor and namespaced entity type");
        }
        if (!this.descriptor.id().equals(descriptor.ownerModId())
                || !descriptor.extensionId().startsWith(this.descriptor.id() + ":")
                || !ExtensionPlatform.isNamespacedId(descriptor.extensionId())) {
            return this.reject("EXTENSION_OWNER_MISMATCH",
                    "species adapter descriptor must belong to addon namespace " + this.descriptor.id());
        }
        ExtensionDescriptor existing = this.extensionDescriptors.get(descriptor.extensionId());
        if (existing != null && !existing.equals(descriptor)) {
            return this.reject("DUPLICATE_EXTENSION_ID",
                    "extension already declared in this addon: " + descriptor.extensionId());
        }
        this.extensionDescriptors.put(descriptor.extensionId(), descriptor);
        SpeciesAbilityAdapterSpec ability = spec.abilityAdapter();
        if (ability != null) {
            if (!spec.entityTypeId().equals(ability.entityTypeId())) {
                return this.reject("INVALID_SPECIES_ADAPTER",
                        "ability adapter entity type must match unified adapter: " + spec.entityTypeId());
            }
            if (!this.registerSpeciesAbilityAdapter(ability)) {
                return false;
            }
            this.abilityAdapterDescriptors.put(ability.entityTypeId(), descriptor);
        }
        SpeciesAppearanceAdapterSpec appearance = spec.appearanceAdapter();
        if (appearance != null) {
            if (!spec.entityTypeId().equals(appearance.entityTypeId())) {
                return this.reject("INVALID_SPECIES_ADAPTER",
                        "appearance adapter entity type must match unified adapter: " + spec.entityTypeId());
            }
            if (!this.registerSpeciesAppearanceAdapter(appearance)) {
                return false;
            }
            this.appearanceAdapterDescriptors.put(appearance.entityTypeId(), descriptor);
        }
        if (spec.species() != null) {
            com.genecore.api.SpeciesSpec species = spec.species();
            if (!spec.entityTypeId().equals(species.entityTypeId())) {
                return this.reject("INVALID_SPECIES_ADAPTER",
                        "species entityTypeId must match unified adapter: " + spec.entityTypeId());
            }
            if (!this.species.containsKey(species.id()) && !this.registerSpecies(species)) {
                return false;
            }
        }
        this.speciesAdapters.add(new StagedSpeciesAdapter(descriptor, spec));
        return true;
    }

    @Override
    public boolean registerCreatureAdapter(ExtensionDescriptor descriptor,
            com.genecore.api.CreatureAdapter adapter) {
        if (!this.checkOpen("creature adapter")) {
            return false;
        }
        if (adapter == null || !this.stageCreatureDescriptor(descriptor, "creature adapter")) {
            return false;
        }
        String adapterId = adapter.id();
        if (adapterId == null || !this.uniqueId(adapterId, this.creatureAdaptersStaged, "creature adapter")) {
            return false;
        }
        if (!ExtensionPlatform.isNamespacedId(adapter.speciesId())) {
            return this.reject("INVALID_CREATURE_ADAPTER",
                    "creature adapter species id must be namespaced: " + adapter.speciesId());
        }
        for (String entityTypeId : adapter.entityTypeIds()) {
            if (!ExtensionPlatform.isNamespacedId(entityTypeId)) {
                return this.reject("INVALID_CREATURE_ADAPTER",
                        "creature adapter entity type must be namespaced: " + entityTypeId);
            }
        }
        if (adapter.abilityAdapter() != null && adapter.abilityAdapter().entityTypeId() != null
                && !ExtensionPlatform.isNamespacedId(adapter.abilityAdapter().entityTypeId())) {
            return this.reject("INVALID_CREATURE_ADAPTER", "ability contract requires a namespaced entity type");
        }
        if (adapter.appearanceAdapter() != null) {
            String appearanceTarget = adapter.appearanceAdapter().entityTypeId();
            if (!ExtensionPlatform.isNamespacedId(appearanceTarget)
                    || com.genecore.foundation.phenotype.SpeciesAppearanceAdapterSpec.FALLBACK_ID
                            .equals(appearanceTarget)) {
                return this.reject("INVALID_CREATURE_ADAPTER",
                        "appearance contract requires a namespaced non-fallback entity type");
            }
        }
        this.creatureAdaptersStaged.put(adapterId, new StagedCreatureAdapter(descriptor, adapter));
        return true;
    }

    @Override
    public boolean registerCreatureSpecies(ExtensionDescriptor descriptor,
            com.genecore.api.CreatureSpeciesSpec spec) {
        if (!this.checkOpen("creature species")) {
            return false;
        }
        if (spec == null || !this.stageCreatureDescriptor(descriptor, "creature species")) {
            return false;
        }
        if (!this.uniqueId(spec.id(), this.creatureSpeciesStaged, "creature species")) {
            return false;
        }
        for (String parent : spec.parentSpecies()) {
            if (!ExtensionPlatform.isNamespacedId(parent)) {
                return this.reject("INVALID_CREATURE_SPECIES",
                        "parent species id must be namespaced: " + parent);
            }
        }
        for (String entityTypeId : spec.entityTypeIds()) {
            if (!ExtensionPlatform.isNamespacedId(entityTypeId)) {
                return this.reject("INVALID_CREATURE_SPECIES",
                        "species entity type must be namespaced: " + entityTypeId);
            }
        }
        this.creatureSpeciesStaged.put(spec.id(), new StagedCreatureSpecies(descriptor, spec));
        return true;
    }

    @Override
    public boolean registerCreatureCapability(ExtensionDescriptor descriptor,
            com.genecore.api.CreatureCapabilitySpec spec) {
        if (!this.checkOpen("creature capability")) {
            return false;
        }
        if (spec == null || !this.stageCreatureDescriptor(descriptor, "creature capability")) {
            return false;
        }
        if (!this.uniqueId(spec.id(), this.creatureCapabilitiesStaged, "creature capability")) {
            return false;
        }
        for (String parent : spec.parents()) {
            if (!ExtensionPlatform.isNamespacedId(parent)) {
                return this.reject("INVALID_CREATURE_CAPABILITY",
                        "parent capability id must be namespaced: " + parent);
            }
        }
        for (String conflict : spec.conflictsWith()) {
            if (!ExtensionPlatform.isNamespacedId(conflict)) {
                return this.reject("INVALID_CREATURE_CAPABILITY",
                        "conflicting capability id must be namespaced: " + conflict);
            }
        }
        this.creatureCapabilitiesStaged.put(spec.id(), new StagedCreatureCapability(descriptor, spec));
        return true;
    }

    @Override
    public boolean registerAppearanceTrait(com.genecore.foundation.phenotype.AppearanceTraitSpec spec) {
        if (spec == null) {
            return false;
        }
        String id = this.namespaced(spec.id());
        if (id.isEmpty() || !this.uniqueId(id, this.appearanceTraits, "appearance trait")) {
            return false;
        }
        String oldDesc = "trait.genecore." + spec.id();
        String desc = spec.descriptionKey().equals(oldDesc)
                ? "trait." + id.replace(':', '.') : spec.descriptionKey();
        java.util.Set<String> normalizedExcludes = new java.util.LinkedHashSet<>();
        for (String exclude : spec.excludes()) {
            if (exclude != null && !exclude.isBlank()) {
                normalizedExcludes.add(this.namespaced(exclude));
            }
        }
        this.appearanceTraits.put(id, new com.genecore.foundation.phenotype.AppearanceTraitSpec(id, spec.priority(),
                spec.paletteOrder(), spec.capabilities(), normalizedExcludes, spec.layers(), spec.flags(),
                spec.primaryColor(), spec.accentColor(), spec.glowColor(), spec.auraColor(), spec.auraEmissive(),
                spec.scaleRule(), desc));
        return true;
    }

    @Override
    public boolean registerSpeciesAppearanceAdapter(
            com.genecore.foundation.phenotype.SpeciesAppearanceAdapterSpec spec) {
        if (spec == null || !this.checkOpen("species appearance adapter")) {
            return false;
        }
        String entityTypeId = spec.entityTypeId();
        if (!ExtensionPlatform.isNamespacedId(entityTypeId)
                || com.genecore.foundation.phenotype.SpeciesAppearanceAdapterSpec.FALLBACK_ID.equals(entityTypeId)) {
            return this.reject("INVALID_SPECIES_ADAPTER", "species adapter entity type must be namespace:path and not fallback: " + entityTypeId);
        }
        if (this.appearanceAdapters.containsKey(entityTypeId)) {
            return this.reject("DUPLICATE_ID", "species appearance adapter already registered in this addon: " + entityTypeId);
        }
        this.appearanceAdapters.put(entityTypeId, spec);
        return true;
    }

    @Override
    public boolean extendSpeciesAppearanceCapabilities(String entityTypeId, Set<String> extraCapabilities) {
        if (!this.checkOpen("species appearance capability extension")) {
            return false;
        }
        String id = entityTypeId == null ? "" : entityTypeId.trim();
        if (!ExtensionPlatform.isNamespacedId(id) || extraCapabilities == null || extraCapabilities.isEmpty()
                || com.genecore.foundation.phenotype.SpeciesAppearanceAdapterSpec.FALLBACK_ID.equals(id)) {
            return this.reject("INVALID_SPECIES_ADAPTER", "capability extension requires a namespaced entity type and capabilities");
        }
        this.appearanceCapabilityExtras.computeIfAbsent(id, ignored -> new LinkedHashSet<>()).addAll(extraCapabilities);
        return true;
    }

    /** Commit phase 1: custom executors and combiners must exist before effect type definitions. */
    void commitPhenotypeExecutorsAndCombiners() {
        String abilityExtension = this.extensionIdFor("ability");
        for (Map.Entry<String, com.genecore.foundation.ability.AbilityExecutor> entry : this.abilityExecutors.entrySet()) {
            String cid = ContributionRegistry.register(abilityExtension, this.descriptor.id(), "ability",
                    "ability_executor", entry.getKey(), 0, ExtensionReplacementPolicy.ALLOW);
            com.genecore.foundation.ability.AbilityExecutionRegistry.registerExtensionExecutor(
                    this.descriptor.id(), abilityExtension, cid, entry.getKey(), entry.getValue());
        }
        for (StagedAbilityBinding binding : this.abilityBindings) {
            String ext = binding.extensionId() == null || binding.extensionId().isBlank()
                    ? abilityExtension : binding.extensionId();
            String cid = ContributionRegistry.register(ext, this.descriptor.id(), "ability",
                    "ability_binding", binding.abilityId(), binding.priority(),
                    ExtensionReplacementPolicy.ALLOW);
            com.genecore.foundation.ability.AbilityExecutionRegistry.registerExtensionBinding(
                    this.descriptor.id(), binding.abilityId(), binding.kind(), binding.priority(),
                    binding.executorId(), binding.executor(), binding.reason(), ext, cid);
        }
        String phenotypeExtension = this.extensionIdFor("phenotype");
        for (Map.Entry<String, com.genecore.foundation.phenotype.EffectExecutor> entry : this.effectExecutors.entrySet()) {
            String cid = ContributionRegistry.register(phenotypeExtension, this.descriptor.id(), "phenotype",
                    "effect_executor", entry.getKey(), 0, ExtensionReplacementPolicy.ALLOW);
            com.genecore.foundation.phenotype.EffectExecutorRegistry.registerExtension(
                    this.descriptor.id(), phenotypeExtension, cid, entry.getKey(), entry.getValue());
        }
        for (Map.Entry<String, com.genecore.foundation.phenotype.EffectCombiner> entry : this.effectCombiners.entrySet()) {
            String cid = ContributionRegistry.register(phenotypeExtension, this.descriptor.id(), "phenotype",
                    "effect_combiner", entry.getKey(), 0, ExtensionReplacementPolicy.ALLOW);
            com.genecore.foundation.phenotype.EffectCombinerRegistry.registerExtension(
                    this.descriptor.id(), phenotypeExtension, cid, entry.getKey(), entry.getValue());
        }
    }

    @Override
    public boolean registerPhenotypeContributor(String id, int priority,
            com.genecore.foundation.phenotype.PhenotypeContributor contributor) {
        if (contributor == null) {
            return false;
        }
        String normalized = this.namespaced(id);
        if (normalized.isEmpty() || !this.checkOpen("phenotype contributor")) {
            return false;
        }
        if (!this.uniqueId(normalized, this.phenotypeContributors, "phenotype contributor")) {
            return false;
        }
        this.phenotypeContributors.put(normalized, new StagedContributor(priority, contributor));
        return true;
    }

    /** Commit phase 2: registries are still mutable until {@code PhenotypeRegistries.freeze()}. */
    void commitPhenotypeDefinitions() {
        String phenotypeExtension = this.extensionIdFor("phenotype");
        for (Map.Entry<String, StagedContributor> entry : this.phenotypeContributors.entrySet()) {
            String cid = ContributionRegistry.register(phenotypeExtension, this.descriptor.id(), "phenotype",
                    "phenotype_contributor", entry.getKey(), entry.getValue().priority(),
                    ExtensionReplacementPolicy.ALLOW);
            com.genecore.foundation.phenotype.PhenotypeContributors.registerExtension(entry.getKey(),
                    entry.getValue().priority(), entry.getValue().contributor(), phenotypeExtension, cid);
        }
        for (com.genecore.foundation.phenotype.EffectTypeSpec spec : this.effectTypes.values()) {
            String cid = ContributionRegistry.register(phenotypeExtension, this.descriptor.id(), "phenotype",
                    "effect_type", spec.id(), 0, ExtensionReplacementPolicy.ALLOW);
            com.genecore.foundation.phenotype.EffectTypeRegistry.registerExtension(this.descriptor.id(),
                    phenotypeExtension, cid, spec);
        }
        String abilityExtension = this.extensionIdFor("ability");
        for (com.genecore.foundation.phenotype.AbilitySpec spec : this.abilities.values()) {
            String cid = ContributionRegistry.register(abilityExtension, this.descriptor.id(), "ability",
                    "ability_definition", spec.id(), spec.priority(), ExtensionReplacementPolicy.ALLOW);
            com.genecore.foundation.phenotype.AbilityRegistry.registerExtension(this.descriptor.id(),
                    abilityExtension, cid, spec);
        }
        String speciesAbilityExtension = this.extensionIdFor("species_ability");
        for (com.genecore.foundation.ability.SpeciesAbilityAdapterSpec spec : this.abilityAdapters.values()) {
            ExtensionDescriptor ownerDescriptor = this.abilityAdapterDescriptors.get(spec.entityTypeId());
            String cid;
            String extensionId;
            String ownerModId;
            if (ownerDescriptor != null) {
                extensionId = ownerDescriptor.extensionId();
                ownerModId = ownerDescriptor.ownerModId();
                cid = ContributionRegistry.register(ownerDescriptor, "species_ability",
                        "species_ability_adapter", spec.entityTypeId(), ownerDescriptor.priority());
            } else {
                extensionId = speciesAbilityExtension;
                ownerModId = this.descriptor.id();
                cid = ContributionRegistry.register(extensionId, ownerModId,
                        "species_ability", "species_ability_adapter", spec.entityTypeId(), 0,
                        ExtensionReplacementPolicy.ALLOW);
            }
            com.genecore.foundation.ability.SpeciesAbilityAdapterRegistry.registerExtension(
                    ownerModId, extensionId, cid, spec);
        }
        String appearanceExtension = this.extensionIdFor("appearance");
        for (com.genecore.foundation.phenotype.AppearanceTraitSpec spec : this.appearanceTraits.values()) {
            String cid = ContributionRegistry.register(appearanceExtension, this.descriptor.id(), "appearance",
                    "appearance_trait", spec.id(), spec.priority(), ExtensionReplacementPolicy.ALLOW);
            com.genecore.foundation.phenotype.AppearanceTraitRegistry.registerExtension(this.descriptor.id(),
                    appearanceExtension, cid, spec);
        }
        for (com.genecore.foundation.phenotype.SpeciesAppearanceAdapterSpec spec : this.appearanceAdapters.values()) {
            ExtensionDescriptor ownerDescriptor = this.appearanceAdapterDescriptors.get(spec.entityTypeId());
            String cid;
            String extensionId;
            String ownerModId;
            if (ownerDescriptor != null) {
                extensionId = ownerDescriptor.extensionId();
                ownerModId = ownerDescriptor.ownerModId();
                cid = ContributionRegistry.register(ownerDescriptor, "appearance",
                        "appearance_adapter", spec.entityTypeId(), ownerDescriptor.priority());
            } else {
                extensionId = appearanceExtension;
                ownerModId = this.descriptor.id();
                cid = ContributionRegistry.register(extensionId, ownerModId, "appearance",
                        "appearance_adapter", spec.entityTypeId(), 0, ExtensionReplacementPolicy.ALLOW);
            }
            com.genecore.foundation.phenotype.AppearanceAdapterRegistry.registerExtension(
                    ownerModId, extensionId, cid, spec);
        }
        for (Map.Entry<String, Set<String>> entry : this.appearanceCapabilityExtras.entrySet()) {
            String cid = ContributionRegistry.register(appearanceExtension, this.descriptor.id(), "appearance",
                    "appearance_adapter_extend", entry.getKey(), 0, ExtensionReplacementPolicy.ALLOW);
            com.genecore.foundation.phenotype.AppearanceAdapterRegistry.extendCapabilities(
                    this.descriptor.id(), appearanceExtension, cid, entry.getKey(), entry.getValue());
        }
    }

    void close() {
        this.closed = true;
    }

    boolean handlerError() {
        return this.handlerError;
    }

    private boolean reject(String code, String message) {
        this.platform.diagnosticLog().error(code, this.descriptor.id(), message);
        return false;
    }

    private boolean uniqueId(String id, Map<String, ?> stageMap, String what) {
        if (this.closed) {
            return this.reject("ADDON_SESSION_CLOSED", "late registration of " + what + " after freeze/ready: " + id);
        }
        if (!ExtensionPlatform.isNamespacedId(id)) {
            return this.reject("INVALID_ID", what + " id must be namespace:path: " + id);
        }
        String namespace = id.substring(0, id.indexOf(58));
        if (!namespace.equals(this.descriptor.id())) {
            if (namespace.equals("genecore") || namespace.equals("minecraft")) {
                return this.reject("CORE_NAMESPACE_PROTECTED", what + " cannot use reserved namespace: " + id);
            }
            return this.reject("FOREIGN_NAMESPACE", what + " must live in addon namespace " + this.descriptor.id() + ": " + id);
        }
        if (stageMap.containsKey(id)) {
            return this.reject("DUPLICATE_ID", what + " already registered in this addon: " + id);
        }
        return true;
    }

    private boolean checkOpen(String what) {
        if (this.closed) {
            return this.reject("ADDON_SESSION_CLOSED", "late registration of " + what + " after freeze/ready");
        }
        return true;
    }

    @Override
    public boolean registerGeneCategory(GeneCategorySpec spec) {
        if (spec == null || !this.uniqueId(spec.id(), this.geneCategories, "gene category")) {
            return false;
        }
        if (spec.displayNameKey().isBlank()) {
            return this.reject("INVALID_GENE_CATEGORY", "gene category displayNameKey is blank: " + spec.id());
        }
        this.geneCategories.put(spec.id(), spec);
        return true;
    }

    @Override
    public boolean registerGene(GeneSpec spec) {
        if (spec == null || !this.uniqueId(spec.id(), this.genes, "gene")) {
            return false;
        }
        if (spec.category().isBlank()) {
            return this.reject("INVALID_GENE", "gene category is blank: " + spec.id());
        }
        if (spec.bandSize() < 1 || spec.bandSize() > 100) {
            return this.reject("INVALID_GENE", "bandSize must be in [1,100]: " + spec.id());
        }
        for (GeneSpec.EffectSpec effect : spec.effects()) {
            if (!ExtensionPlatform.isValidGeneEffectKind(effect.kind())) {
                return this.reject("INVALID_GENE_EFFECT", "unknown effect kind " + effect.kind() + " in " + spec.id());
            }
            if (Float.isFinite(effect.amount())) continue;
            return this.reject("INVALID_GENE_EFFECT", "non-finite amount in " + spec.id());
        }
        for (GeneSpec.ProductionSpec production : spec.production()) {
            if (!production.id().isBlank() && !production.proteinId().isBlank() && !production.outputItemId().isBlank() && production.outputCount() >= 1 && production.cycleTicks() >= 1 && production.nutrientCost() >= 0) continue;
            return this.reject("INVALID_PRODUCTION", "invalid production capability in gene " + spec.id());
        }
        this.genes.put(spec.id(), spec);
        return true;
    }

    @Override
    public boolean addGeneEffect(GeneEffectContribution contribution) {
        if (contribution == null || !this.uniqueId(contribution.id(), this.contributions, "gene effect")) {
            return false;
        }
        if (contribution.targetGeneId().isBlank()) {
            return this.reject("INVALID_GENE_EFFECT", "target gene is blank: " + contribution.id());
        }
        if (!ExtensionPlatform.isValidGeneEffectKind(contribution.kind())) {
            return this.reject("INVALID_GENE_EFFECT", "unknown effect kind " + contribution.kind());
        }
        if (!Float.isFinite(contribution.amount())) {
            return this.reject("INVALID_GENE_EFFECT", "non-finite amount: " + contribution.id());
        }
        this.contributions.put(contribution.id(), contribution);
        return true;
    }

    @Override
    public boolean registerSpecies(SpeciesSpec spec) {
        if (spec == null || !this.uniqueId(spec.id(), this.species, "species")) {
            return false;
        }
        if (!ExtensionPlatform.isNamespacedId(spec.entityTypeId())) {
            return this.reject("INVALID_SPECIES", "entityTypeId must be namespace:path: " + spec.id());
        }
        if (spec.defaultGenes().isEmpty()) {
            return this.reject("INVALID_SPECIES", "species needs at least one default gene: " + spec.id());
        }
        this.species.put(spec.id(), spec);
        return true;
    }

    @Override
    public boolean registerOrgan(OrganSpec spec) {
        if (spec == null || !this.uniqueId(spec.id(), this.organs, "organ")) {
            return false;
        }
        if (spec.slot().isBlank()) {
            return this.reject("INVALID_ORGAN", "organ slot is blank: " + spec.id());
        }
        this.organs.put(spec.id(), spec);
        return true;
    }

    @Override
    public boolean registerDataType(ExtensionDataType<?> dataType) {
        if (dataType == null || !this.uniqueId(dataType.id(), this.dataTypes, "data type")) {
            return false;
        }
        if (dataType.currentVersion() < 1) {
            return this.reject("INVALID_DATA_VERSION", "data type version must be >= 1: " + dataType.id());
        }
        this.dataTypes.put(dataType.id(), dataType);
        return true;
    }

    @Override
    public boolean registerBehavior(BehaviorSpec spec) {
        if (spec == null || !this.uniqueId(spec.id(), this.behaviors, "behavior")) {
            return false;
        }
        if (spec.handler() == null) {
            return this.reject("INVALID_BEHAVIOR", "behavior handler is null: " + spec.id());
        }
        this.behaviors.put(spec.id(), spec);
        return true;
    }

    @Override
    public boolean registerInheritanceRule(InheritanceRuleSpec spec) {
        if (spec == null || !this.uniqueId(spec.id(), this.inheritanceRules, "inheritance rule")) {
            return false;
        }
        if (spec.speciesIds().isEmpty()) {
            return this.reject("INVALID_INHERITANCE_RULE", "inheritance rule must name explicit species: " + spec.id());
        }
        if (!Float.isFinite(spec.chanceDelta())) {
            return this.reject("INVALID_INHERITANCE_RULE", "non-finite chanceDelta: " + spec.id());
        }
        this.inheritanceRules.put(spec.id(), spec);
        return true;
    }

    @Override
    public boolean registerMachine(MachineSpec spec) {
        if (spec == null || !this.uniqueId(spec.id(), this.machines, "machine")) {
            return false;
        }
        if (spec.energyCapacity() <= 0 || spec.maxReceivePerTick() <= 0 || spec.idleEnergyPerTick() < 0 || spec.inputSlots() < 0 || spec.outputSlots() < 0) {
            return this.reject("INVALID_MACHINE", "invalid energy/slot values on machine " + spec.id());
        }
        this.machines.put(spec.id(), spec);
        return true;
    }

    @Override
    public boolean registerProcessingRecipe(ProcessingRecipeSpec spec) {
        if (spec == null || !this.uniqueId(spec.id(), this.recipes, "processing recipe")) {
            return false;
        }
        if (spec.machineId().isBlank() || spec.inputs().isEmpty() || spec.outputs().isEmpty() || spec.energyTotal() < 0 || spec.durationTicks() < 1) {
            return this.reject("INVALID_RECIPE", "recipe needs machine, inputs, outputs, non-negative FE and duration >= 1: " + spec.id());
        }
        for (Map.Entry<String, Integer> entry : spec.inputs().entrySet()) {
            if (ExtensionPlatform.isNamespacedId(entry.getKey()) && entry.getValue() != null && entry.getValue() >= 1) continue;
            return this.reject("INVALID_RECIPE", "invalid input entry in " + spec.id());
        }
        for (Map.Entry<String, Integer> entry : spec.outputs().entrySet()) {
            if (ExtensionPlatform.isNamespacedId(entry.getKey()) && entry.getValue() != null && entry.getValue() >= 1) continue;
            return this.reject("INVALID_RECIPE", "invalid output entry in " + spec.id());
        }
        this.recipes.put(spec.id(), spec);
        return true;
    }

    @Override
    public boolean registerGuideChapter(GuideChapterSpec spec) {
        if (spec == null || !this.uniqueId(spec.id(), this.guideChapters, "guide chapter")) {
            return false;
        }
        if (spec.pages().isEmpty()) {
            return this.reject("INVALID_GUIDE_CHAPTER", "guide chapter needs at least one page: " + spec.id());
        }
        LinkedHashSet<String> pageIds = new LinkedHashSet<String>();
        for (GuidePageSpec page : spec.pages()) {
            if (page == null || !this.uniqueId(page.id(), AddonSession.mapView(pageIds), "guide page")) {
                return false;
            }
            if (page.titleKey().isBlank() || page.bodyKey().isBlank()) {
                return this.reject("INVALID_GUIDE_CHAPTER", "guide page title/body keys must not be blank: " + page.id());
            }
            pageIds.add(page.id());
        }
        for (String prerequisite : spec.prerequisiteChapterIds()) {
            if (prerequisite != null && !prerequisite.isBlank() && !prerequisite.startsWith("genecore:")) continue;
            return this.reject("INVALID_GUIDE_CHAPTER", "guide chapter prerequisite must be an addon chapter id: " + prerequisite);
        }
        this.guideChapters.put(spec.id(), spec);
        return true;
    }

    private static Map<String, Object> mapView(Set<String> ids) {
        LinkedHashMap<String, Object> map = new LinkedHashMap<String, Object>();
        for (String id : ids) {
            map.put(id, Boolean.TRUE);
        }
        return map;
    }

    @Override
    public boolean registerWorldgen(WorldgenSpec spec) {
        if (spec == null || !this.uniqueId(spec.id(), this.worldgen, "worldgen")) {
            return false;
        }
        if (spec.weight() <= 0) {
            return this.reject("INVALID_WORLDGEN", "worldgen weight must be positive: " + spec.id());
        }
        switch (spec.kind()) {
            case "STRUCTURE": 
            case "BIOME": 
            case "FEATURE": 
            case "SPAWN_RULE": {
                break;
            }
            default: {
                return this.reject("INVALID_WORLDGEN", "unknown worldgen kind " + spec.kind() + " for " + spec.id());
            }
        }
        this.worldgen.put(spec.id(), spec);
        return true;
    }

    @Override
    public boolean registerConfig(ConfigSchemaSpec spec) {
        if (spec == null || !this.checkOpen("config schema")) {
            return false;
        }
        if (!ExtensionPlatform.isNamespacedId(spec.schemaId())) {
            return this.reject("INVALID_CONFIG_SCHEMA_ID", "config schema must be namespace:path: " + spec.schemaId());
        }
        String ns = spec.schemaId().substring(0, spec.schemaId().indexOf(58));
        if (!ns.equals(this.descriptor.id())) {
            return this.reject("FOREIGN_NAMESPACE", "config schema must live in addon namespace: " + spec.schemaId());
        }
        if (this.configSchemas.containsKey(spec.schemaId())) {
            return this.reject("DUPLICATE_CONFIG_SCHEMA", "duplicate config schema: " + spec.schemaId());
        }
        this.configSchemas.put(spec.schemaId(), spec);
        return true;
    }

    @Override
    public boolean registerScript(ScriptExtensionSpec spec) {
        if (spec == null || !this.uniqueId(spec.id(), this.scripts, "script")) {
            return false;
        }
        if (spec.entrypoint().isBlank()) {
            return this.reject("INVALID_SCRIPT", "script entrypoint is blank: " + spec.id());
        }
        this.scripts.put(spec.id(), spec);
        this.platform.diagnosticLog().warn("SCRIPT_ENGINE_UNAVAILABLE", this.descriptor.id(), "script descriptor " + spec.id() + " indexed only; no script engine is bundled in API 1.x");
        return true;
    }

    @Override
    public boolean registerTag(String tag, Set<String> contentIds) {
        if (tag == null || !this.checkOpen("tag")) {
            return false;
        }
        if (!ExtensionPlatform.isNamespacedId(tag)) {
            return this.reject("INVALID_TAG", "tag must be namespace:path: " + tag);
        }
        if (!tag.substring(0, tag.indexOf(58)).equals(this.descriptor.id())) {
            return this.reject("FOREIGN_NAMESPACE", "tag must live in addon namespace: " + tag);
        }
        if (this.tags.containsKey(tag)) {
            return this.reject("DUPLICATE_TAG", "duplicate tag: " + tag);
        }
        this.tags.put(tag, contentIds == null ? Set.of() : Set.copyOf(contentIds));
        return true;
    }

    @Override
    public boolean registerJsonData(String fileName, JsonObject data) {
        if (!this.checkOpen("JSON data")) {
            return false;
        }
        try {
            return AddonJsonCodec.decode(this, fileName, data);
        }
        catch (RuntimeException ex) {
            return this.reject("JSON_INVALID", (fileName == null ? "<json>" : fileName) + ": " + ex.getClass().getSimpleName() + ": " + ex.getMessage());
        }
    }

    @Override
    public boolean registerJson(String fileName, String json) {
        if (!this.checkOpen("JSON data")) {
            return false;
        }
        try {
            JsonObject object = JsonParser.parseString(json == null ? "" : json).getAsJsonObject();
            return this.registerJsonData(fileName, object);
        }
        catch (RuntimeException ex) {
            return this.reject("JSON_PARSE_ERROR", (fileName == null ? "<json>" : fileName) + ": " + ex.getMessage());
        }
    }

    @Override
    public void report(Diagnostic diagnostic) {
        if (diagnostic != null) {
            this.platform.diagnostics().add(diagnostic.source().isBlank() ? new Diagnostic(diagnostic.severity(), diagnostic.code(), this.descriptor.id(), diagnostic.message()) : diagnostic);
        }
    }

    void markHandlerError() {
        this.handlerError = true;
    }
}

