package com.genecore.extension;

import com.genecore.api.AddonDescriptor;
import com.genecore.api.AddonInfo;
import com.genecore.api.BehaviorSpec;
import com.genecore.api.ConfigEntryView;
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
import com.genecore.api.GeneCoreAddon;
import com.genecore.api.GeneCoreApi;
import com.genecore.api.GuideChapterSpec;
import com.genecore.api.InheritanceRuleSpec;
import com.genecore.api.MachineSpec;
import com.genecore.api.OrganSpec;
import com.genecore.api.ProcessingRecipeSpec;
import com.genecore.api.ScriptExtensionSpec;
import com.genecore.api.SpeciesSpec;
import com.genecore.api.ValidationResult;
import com.genecore.api.WorldgenSpec;
import com.genecore.extension.AddonSession;
import com.genecore.extension.ConfigRegistry;
import com.genecore.extension.ContentIndex;
import com.genecore.extension.DataTypeRuntime;
import com.genecore.extension.DependencyResolver;
import com.genecore.extension.ExtensionDiagnostics;
import com.genecore.extension.ExtensionRegistries;
import com.genecore.extension.Sourced;
import com.genecore.foundation.core.GeneCategory;
import com.genecore.foundation.core.GeneEffect;
import com.genecore.foundation.core.ProductionCapability;
import com.genecore.foundation.extension.ContributionRegistry;
import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.gene.GeneMetadata;
import com.genecore.foundation.gene.GeneRegistry;
import com.genecore.foundation.phenotype.PhenotypeRegistries;
import com.genecore.foundation.phenotype.PhenotypeResolver;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class ExtensionPlatform {
    public static final String CORE_NAMESPACE = "genecore";
    private static final Set<String> CORE_SPECIES = Set.of("minecraft:chicken", "minecraft:cow", "minecraft:sheep");
    private static final Set<String> RESERVED_NAMESPACES = Set.of("genecore", "minecraft", "neoforge", "forge");
    private static final Set<String> CORE_CATEGORIES = Set.of("physical", "production", "behavior", "metabolic", "mutation");
    private static final Set<String> EFFECT_KINDS = Set.of("ABILITY", "ATTRIBUTE", "MOB_EFFECT", "METABOLISM");
    private static final ExtensionPlatform INSTANCE = new ExtensionPlatform();
    private final ExtensionDiagnostics diagnostics = new ExtensionDiagnostics();
    private final ExtensionRegistries registries = new ExtensionRegistries();
    private final ConfigRegistry configRegistry = new ConfigRegistry();
    private final DataTypeRuntime dataRuntime = new DataTypeRuntime();
    private final ContentIndex contentIndex = new ContentIndex(this);
    private final Map<String, DependencyResolver.Node> pending = new LinkedHashMap<String, DependencyResolver.Node>();
    private final Map<String, AddonSession> sessions = new LinkedHashMap<String, AddonSession>();
    private final Map<String, AddonInfo> addonInfos = new LinkedHashMap<String, AddonInfo>();
    private final Map<String, Integer> loadOrder = new LinkedHashMap<String, Integer>();
    private boolean frozen;
    private boolean coreBootstrapped;

    private ExtensionPlatform() {
        ContributionRegistry.registerCleanupHook(extensionId -> {
            this.registries.removeExtension(extensionId);
            this.dataRuntime.removeExtension(extensionId);
            this.configRegistry.removeExtension(extensionId);
        });
        ContributionRegistry.registerContributionCleanupHook(contributionId -> {
            this.registries.removeContribution(contributionId);
            this.dataRuntime.removeContribution(contributionId);
            this.configRegistry.removeContribution(contributionId);
        });
        com.genecore.foundation.extension.ExtensionRegistry.registerUninstallListener((extensionId, ownerModId) -> {
            if (com.genecore.foundation.extension.ExtensionRegistry.byOwner(ownerModId).isEmpty()) {
                this.retireAddon(ownerModId);
            }
        });
    }

    private synchronized void retireAddon(String ownerModId) {
        if (ownerModId == null || ownerModId.isEmpty()) {
            return;
        }
        this.sessions.remove(ownerModId);
        this.pending.remove(ownerModId);
        this.loadOrder.remove(ownerModId);
        this.addonInfos.remove(ownerModId);
    }

    /** Addon-level enable/disable across all descriptors owned by one addon. */
    public com.genecore.foundation.extension.ExtensionRegistry.DependencyChangeResult setAddonEnabled(
            String addonId, boolean enabled,
            com.genecore.foundation.extension.ExtensionRegistry.DependencyPolicy policy) {
        if (addonId == null || addonId.isBlank()) {
            return new com.genecore.foundation.extension.ExtensionRegistry.DependencyChangeResult(
                    false, "ADDON_ID_INVALID", "addon id is blank", List.of());
        }
        boolean known;
        synchronized (this) {
            known = this.sessions.containsKey(addonId) || this.addonInfos.containsKey(addonId);
        }
        if (!known && com.genecore.foundation.extension.ExtensionRegistry.byOwner(addonId).isEmpty()) {
            return new com.genecore.foundation.extension.ExtensionRegistry.DependencyChangeResult(
                    false, "ADDON_NOT_FOUND", "addon not loaded: " + addonId, List.of());
        }
        return com.genecore.foundation.extension.ExtensionRegistry.setOwnerEnabled(addonId, enabled, policy);
    }

    /** Addon-level uninstall: removes all extensions, resources, session staging and AddonInfo. */
    public synchronized boolean uninstallAddon(String addonId, boolean cascade) {
        if (addonId == null || addonId.isBlank()) {
            return false;
        }
        boolean hadSession = this.sessions.containsKey(addonId) || this.addonInfos.containsKey(addonId);
        boolean hadExtensions = !com.genecore.foundation.extension.ExtensionRegistry.byOwner(addonId).isEmpty();
        if (!hadSession && !hadExtensions) {
            return false;
        }
        boolean removed = com.genecore.foundation.extension.ExtensionRegistry.uninstallOwner(addonId, cascade);
        if (removed || (!hadExtensions && hadSession)) {
            this.retireAddon(addonId);
            return true;
        }
        return false;
    }

    public static ExtensionPlatform getInstance() {
        return INSTANCE;
    }

    public static boolean isNamespacedId(String id) {
        if (id == null) {
            return false;
        }
        String trimmed = id.trim();
        int idx = trimmed.indexOf(58);
        if (idx <= 0 || idx >= trimmed.length() - 1) {
            return false;
        }
        String ns = trimmed.substring(0, idx);
        String path = trimmed.substring(idx + 1);
        return ns.matches("[a-z0-9_.-]+") && path.matches("[a-z0-9_./-]+");
    }

    public static boolean isValidAddonId(String id) {
        if (id == null || !id.matches("[a-z][a-z0-9_]{1,31}")) {
            return false;
        }
        return !RESERVED_NAMESPACES.contains(id);
    }

    public static boolean isValidGeneEffectKind(String kind) {
        return kind != null && EFFECT_KINDS.contains(kind.trim().toUpperCase(Locale.ROOT));
    }

    /** Stage 03: finds an addon-registered species by its species id or entity type id. */
    public java.util.Optional<SpeciesSpec> speciesSpecForEntity(String entityTypeId) {
        if (entityTypeId == null || entityTypeId.isBlank()) {
            return java.util.Optional.empty();
        }
        String id = entityTypeId.trim();
        Sourced<SpeciesSpec> direct = this.registries.species().get(id);
        if (direct != null) {
            return java.util.Optional.of(direct.value());
        }
        for (Sourced<SpeciesSpec> sourced : this.registries.species().values()) {
            if (id.equals(sourced.value().entityTypeId())) {
                return java.util.Optional.of(sourced.value());
            }
        }
        return java.util.Optional.empty();
    }

    public static boolean isSpeciesSupported(String speciesId) {
        if (speciesId == null || speciesId.isBlank()) {
            return false;
        }
        String id = speciesId.trim();
        if (CORE_SPECIES.contains(id) || ExtensionPlatform.INSTANCE.registries.hasSpecies(id)
                || com.genecore.foundation.adaptation.SpeciesAdapterRegistry.isSupported(id)) {
            return true;
        }
        for (Sourced<SpeciesSpec> sourced : ExtensionPlatform.INSTANCE.registries.species().values()) {
            if (id.equals(sourced.value().entityTypeId())) {
                return true;
            }
        }
        return false;
    }

    public ExtensionDiagnostics diagnosticLog() {
        return this.diagnostics;
    }

    public List<Diagnostic> diagnostics() {
        return this.diagnostics.all();
    }

    public ExtensionRegistries registries() {
        return this.registries;
    }

    public ConfigRegistry configRegistry() {
        return this.configRegistry;
    }

    public DataTypeRuntime dataRuntime() {
        return this.dataRuntime;
    }

    public ContentQuery content() {
        return this.contentIndex;
    }

    public ConfigQuery config() {
        return this.configRegistry;
    }

    public DataService data() {
        return this.dataRuntime;
    }

    public boolean isFrozen() {
        return this.frozen;
    }

    public synchronized void bootstrapCore() {
        if (this.coreBootstrapped) {
            return;
        }
        ExtensionPlatform.ensureCoreGeneCatalogLoaded();
        this.coreBootstrapped = true;
        ArrayList<Diagnostic> sink = new ArrayList<Diagnostic>();
        ContentOrigin core = ContentOrigin.coreOrigin();
        ConfigSchemaSpec coreSchema = ConfigSchemaSpec.builder("genecore:core", 1).bool("genecore_system_enabled", true, "Core GeneCore genetic system switch; protected and cannot be disabled.", true).bool("additive_only", true, "Enforces the addon additive-only contract; protected and cannot be disabled.", true).integer("max_extension_gene_effects", 64, 1, 512, "Upper bound on extension effects attached to one gene.").build();
        ConfigSchemaSpec energySchema = ConfigSchemaSpec.builder("genecore:energy", 1).decimal("global_energy_cost_multiplier", 1.0, 0.25, 4.0, "Global multiplier for machine FE costs.").decimal("global_machine_speed_multiplier", 1.0, 0.25, 4.0, "Global multiplier for machine processing speed.").build();
        this.configRegistry.register(coreSchema, core, false, sink);
        this.configRegistry.register(energySchema, core, false, sink);
        for (Diagnostic diagnostic : sink) {
            this.diagnostics.add(diagnostic);
        }
    }

    private static void ensureCoreGeneCatalogLoaded() {
        try {
            Class.forName("com.genecore.genecore.GeneCatalog");
            GeneRegistry.coreSnapshot();
        }
        catch (ClassNotFoundException classNotFoundException) {
            // empty catch block
        }
    }

    public synchronized boolean registerAddon(AddonDescriptor descriptor, GeneCoreAddon addon) {
        this.bootstrapCore();
        if (this.frozen) {
            this.diagnostics.error("PLATFORM_FROZEN", descriptor == null ? "addon" : descriptor.id(), "cannot register an addon after the platform has frozen");
            return false;
        }
        if (descriptor == null || addon == null) {
            this.diagnostics.error("INVALID_ADDON", "addon", "descriptor and addon instance are required");
            return false;
        }
        if (!ExtensionPlatform.isValidAddonId(descriptor.id())) {
            this.diagnostics.error("INVALID_ADDON_ID", descriptor.id(), "invalid or reserved addon id: " + descriptor.id());
            return false;
        }
        if (this.pending.containsKey(descriptor.id())) {
            this.diagnostics.error("DUPLICATE_ADDON", descriptor.id(), "addon id already registered: " + descriptor.id());
            return false;
        }
        this.pending.put(descriptor.id(), new DependencyResolver.Node(descriptor, addon));
        return true;
    }

    public synchronized void freeze() {
        if (this.frozen) {
            return;
        }
        this.bootstrapCore();
        DependencyResolver.Resolution resolution = DependencyResolver.resolve(this.pending, GeneCoreApi.API_VERSION);
        for (List<Diagnostic> list : resolution.diagnostics().values()) {
            for (Diagnostic diagnostic : list) {
                this.diagnostics.add(diagnostic);
            }
        }
        LinkedHashSet<String> rejected = new LinkedHashSet<String>(resolution.rejected());
        for (String string : resolution.order()) {
            DependencyResolver.Node node = this.pending.get(string);
            AddonSession session = new AddonSession(this, node.descriptor());
            boolean ok = true;
            try {
                node.addon().register(session);
            }
            catch (Throwable throwable) {
                session.markHandlerError();
                ok = false;
                this.diagnostics.error("ADDON_REGISTER_EXCEPTION", string, throwable.getClass().getSimpleName() + ": " + throwable.getMessage());
            }
            session.close();
            if (!ok || session.handlerError() || !this.diagnostics.forSource(string).isEmpty() && this.diagnostics.forSource(string).stream().anyMatch(Diagnostic::isError)) {
                rejected.add(string);
                continue;
            }
            this.sessions.put(string, session);
        }
        LinkedHashMap<String, AddonSession> linkedHashMap = new LinkedHashMap<String, AddonSession>();
        for (String id : resolution.order()) {
            if (!this.sessions.containsKey(id) || rejected.contains(id)) continue;
            linkedHashMap.put(id, this.sessions.get(id));
        }
        boolean changed = true;
        int guard = 0;
        while (changed && guard++ < 16) {
            changed = false;
            for (String id : new ArrayList<String>(linkedHashMap.keySet())) {
                AddonSession session = linkedHashMap.get(id);
                if (this.validateSessionContent(session, linkedHashMap)) continue;
                linkedHashMap.remove(id);
                rejected.add(id);
                changed = true;
            }
        }
        LinkedHashMap<String, AddonSession> candidate = new LinkedHashMap<String, AddonSession>(linkedHashMap);
        // Snapshot every global registry touched by a commit so a failing addon can never leave
        // partially written genes, contributions, content, configs, phenotype registries or
        // mechanic/texture overrides behind.
        GeneRegistry.Snapshot geneBaseline = GeneRegistry.snapshotState();
        ExtensionRegistries.Snapshot registriesBaseline = this.registries.snapshotState();
        DataTypeRuntime.Snapshot dataBaseline = this.dataRuntime.snapshotState();
        ConfigRegistry.Snapshot configBaseline = this.configRegistry.snapshotState();
        OverrideRegistry.Snapshot overrideBaseline = OverrideRegistry.snapshotState();
        com.genecore.foundation.extension.ExtensionRegistry.Snapshot extensionBaseline =
                com.genecore.foundation.extension.ExtensionRegistry.snapshotState();
        com.genecore.foundation.adaptation.SpeciesAdapterRegistry.Snapshot speciesAdapterBaseline =
                com.genecore.foundation.adaptation.SpeciesAdapterRegistry.snapshotState();
        com.genecore.foundation.adaptation.CreatureSpeciesRegistry.Snapshot creatureSpeciesBaseline =
                com.genecore.foundation.adaptation.CreatureSpeciesRegistry.snapshotState();
        com.genecore.foundation.adaptation.CreatureCapabilityRegistry.Snapshot creatureCapabilityBaseline =
                com.genecore.foundation.adaptation.CreatureCapabilityRegistry.snapshotState();
        com.genecore.foundation.adaptation.CreatureAdapterRegistry.Snapshot creatureAdapterBaseline =
                com.genecore.foundation.adaptation.CreatureAdapterRegistry.snapshotState();
        PhenotypeRegistries.Snapshot phenotypeBaseline = PhenotypeRegistries.snapshotState();
        ContributionRegistry.Snapshot contributionBaseline = ContributionRegistry.snapshotState();
        boolean committed = false;
        int commitRounds = 0;
        try {
            while (!committed && commitRounds++ < 64) {
                ArrayList<String> roundFailed = new ArrayList<String>();
                for (AddonSession session : new ArrayList<AddonSession>(candidate.values())) {
                    try {
                        session.prepareExtensionBindings();
                        session.commitDescriptors();
                    }
                    catch (Throwable throwable) {
                        this.diagnostics.error("EXTENSION_DESCRIPTOR_COMMIT_EXCEPTION",
                                session.namespace(), throwable.toString());
                        markCommitFailed(roundFailed, session.namespace());
                    }
                }
                for (AddonSession session : new ArrayList<AddonSession>(candidate.values())) {
                    if (roundFailed.contains(session.namespace())) continue;
                    this.commitSessionGenes(session, roundFailed);
                }
                for (AddonSession session : new ArrayList<AddonSession>(candidate.values())) {
                    if (roundFailed.contains(session.namespace())) continue;
                    this.commitSessionContributions(session, roundFailed);
                }
                for (AddonSession session : new ArrayList<AddonSession>(candidate.values())) {
                    if (roundFailed.contains(session.namespace())) continue;
                    this.commitSessionContent(session, roundFailed);
                }
                for (AddonSession session : new ArrayList<AddonSession>(candidate.values())) {
                    if (roundFailed.contains(session.namespace())) continue;
                    try {
                        session.commitPhenotypeExecutorsAndCombiners();
                    }
                    catch (Throwable throwable) {
                        this.diagnostics.error("PHENOTYPE_EXECUTOR_COMMIT_EXCEPTION", session.namespace(), throwable.toString());
                        markCommitFailed(roundFailed, session.namespace());
                    }
                }
                for (AddonSession session : new ArrayList<AddonSession>(candidate.values())) {
                    if (roundFailed.contains(session.namespace())) continue;
                    try {
                        session.commitPhenotypeDefinitions();
                    }
                    catch (Throwable throwable) {
                        this.diagnostics.error("PHENOTYPE_COMMIT_EXCEPTION", session.namespace(), throwable.toString());
                        markCommitFailed(roundFailed, session.namespace());
                    }
                }
                // Overrides commit in the same transaction as every other registry so a failure here
                // is rolled back together with genes, content and phenotype definitions.
                int overrideOrder = 0;
                for (String id : resolution.order()) {
                    AddonSession session = candidate.get(id);
                    if (session == null || roundFailed.contains(id)) continue;
                    try {
                        session.commitOverrides(overrideOrder);
                        overrideOrder++;
                    }
                    catch (Throwable throwable) {
                        this.diagnostics.error("OVERRIDE_COMMIT_EXCEPTION", session.namespace(), throwable.toString());
                        markCommitFailed(roundFailed, session.namespace());
                    }
                }
                if (roundFailed.isEmpty()) {
                    committed = true;
                    break;
                }
                // Full rollback to the pre-commit baseline, reject only the failing session(s), then
                // retry the remaining addons from a clean state so earlier commits never leak.
                this.rollbackCommit(geneBaseline, registriesBaseline, dataBaseline, configBaseline,
                        overrideBaseline, extensionBaseline, speciesAdapterBaseline, phenotypeBaseline, contributionBaseline,
                        creatureSpeciesBaseline, creatureCapabilityBaseline, creatureAdapterBaseline);
                for (String failedId : roundFailed) {
                    rejected.add(failedId);
                    candidate.remove(failedId);
                    this.sessions.remove(failedId);
                }
            }
        }
        catch (Throwable throwable) {
            this.diagnostics.error("COMMIT_ABORTED", "platform", throwable.getClass().getSimpleName() + ": " + throwable.getMessage());
            committed = false;
            try {
                this.rollbackCommit(geneBaseline, registriesBaseline, dataBaseline, configBaseline,
                        overrideBaseline, extensionBaseline, speciesAdapterBaseline, phenotypeBaseline, contributionBaseline,
                        creatureSpeciesBaseline, creatureCapabilityBaseline, creatureAdapterBaseline);
            }
            catch (Throwable rollbackError) {
                this.diagnostics.error("ROLLBACK_FAILED", "platform", rollbackError.getClass().getSimpleName() + ": " + rollbackError.getMessage());
            }
            for (String remaining : new ArrayList<String>(candidate.keySet())) {
                rejected.add(remaining);
                this.sessions.remove(remaining);
            }
            candidate.clear();
        }
        if (!committed) {
            try {
                this.rollbackCommit(geneBaseline, registriesBaseline, dataBaseline, configBaseline,
                        overrideBaseline, extensionBaseline, speciesAdapterBaseline, phenotypeBaseline, contributionBaseline,
                        creatureSpeciesBaseline, creatureCapabilityBaseline, creatureAdapterBaseline);
            }
            catch (Throwable rollbackError) {
                this.diagnostics.error("ROLLBACK_FAILED", "platform", rollbackError.getClass().getSimpleName() + ": " + rollbackError.getMessage());
            }
            for (String remaining : new ArrayList<String>(candidate.keySet())) {
                rejected.add(remaining);
                this.sessions.remove(remaining);
            }
            candidate.clear();
        }
        linkedHashMap = candidate;
        this.sessions.keySet().removeIf(id -> !candidate.containsKey(id));
        ArrayList<AddonSession> loaded = new ArrayList<AddonSession>(linkedHashMap.values());
        GeneRegistry.freeze();
        PhenotypeRegistries.freeze();
        PhenotypeResolver.clearCache();
        int order = 0;
        for (String string : resolution.order()) {
            if (!linkedHashMap.containsKey(string)) continue;
            this.loadOrder.put(string, order);
            AddonSession session = (AddonSession)linkedHashMap.get(string);
            order++;
            DependencyResolver.Node node = this.pending.get(string);
            try {
                node.addon().ready(session);
            }
            catch (Throwable throwable) {
                this.diagnostics.error("ADDON_READY_EXCEPTION", string, throwable.getClass().getSimpleName() + ": " + throwable.getMessage());
            }
        }
        for (Map.Entry entry : this.pending.entrySet()) {
            String id = (String)entry.getKey();
            AddonDescriptor descriptor = ((DependencyResolver.Node)entry.getValue()).descriptor();
            boolean loadedOk = linkedHashMap.containsKey(id);
            AddonSession session = (AddonSession)linkedHashMap.get(id);
            LinkedHashMap<String, Integer> counts = new LinkedHashMap<String, Integer>();
            if (loadedOk && session != null) {
                ExtensionPlatform.putCount(counts, "gene", session.genes.size());
                ExtensionPlatform.putCount(counts, "gene_category", session.geneCategories.size());
                ExtensionPlatform.putCount(counts, "gene_effect", session.contributions.size());
                ExtensionPlatform.putCount(counts, "species", session.species.size());
                ExtensionPlatform.putCount(counts, "organ", session.organs.size());
                ExtensionPlatform.putCount(counts, "data_type", session.dataTypes.size());
                ExtensionPlatform.putCount(counts, "behavior", session.behaviors.size());
                ExtensionPlatform.putCount(counts, "inheritance_rule", session.inheritanceRules.size());
                ExtensionPlatform.putCount(counts, "machine", session.machines.size());
                ExtensionPlatform.putCount(counts, "processing_recipe", session.recipes.size());
                ExtensionPlatform.putCount(counts, "guide_chapter", session.guideChapters.size());
                ExtensionPlatform.putCount(counts, "worldgen", session.worldgen.size());
                ExtensionPlatform.putCount(counts, "config_schema", session.configSchemas.size());
                ExtensionPlatform.putCount(counts, "script", session.scripts.size());
                ExtensionPlatform.putCount(counts, "tag", session.tags.size());
                ExtensionPlatform.putCount(counts, "texture_override", session.textureOverrides.size());
                ExtensionPlatform.putCount(counts, "description_override", session.descriptionOverrides.size());
                ExtensionPlatform.putCount(counts, "mechanic_hook", session.mechanicOverrides.size());
                ExtensionPlatform.putCount(counts, "effect_type", session.effectTypes.size());
                ExtensionPlatform.putCount(counts, "effect_executor", session.effectExecutors.size());
                ExtensionPlatform.putCount(counts, "effect_combiner", session.effectCombiners.size());
                ExtensionPlatform.putCount(counts, "ability", session.abilities.size());
                ExtensionPlatform.putCount(counts, "ability_executor", session.abilityExecutors.size());
                ExtensionPlatform.putCount(counts, "ability_override", session.abilityBindings.size());
                ExtensionPlatform.putCount(counts, "species_ability_adapter", session.abilityAdapters.size());
                ExtensionPlatform.putCount(counts, "appearance_trait", session.appearanceTraits.size());
                ExtensionPlatform.putCount(counts, "species_adapter", session.appearanceAdapters.size());
                ExtensionPlatform.putCount(counts, "creature_species", session.creatureSpeciesStaged.size());
                ExtensionPlatform.putCount(counts, "creature_capability", session.creatureCapabilitiesStaged.size());
                ExtensionPlatform.putCount(counts, "creature_adapter", session.creatureAdaptersStaged.size());
                ExtensionPlatform.putCount(counts, "phenotype_contributor", session.phenotypeContributors.size());
            }
            ArrayList<String> codes = new ArrayList<String>();
            for (Diagnostic diagnostic : this.diagnostics.forSource(id)) {
                if (codes.contains(diagnostic.code())) continue;
                codes.add(diagnostic.code());
            }
            if (!loadedOk && codes.isEmpty()) {
                this.diagnostics.error("ADDON_REJECTED", id, "addon was rejected during platform freeze");
                codes.add("ADDON_REJECTED");
            }
            this.addonInfos.put(id, new AddonInfo(descriptor.id(), descriptor.version(), descriptor.name(), descriptor.authors(), descriptor.description(), loadedOk ? AddonInfo.Status.LOADED : AddonInfo.Status.REJECTED, descriptor.dependencyIds(), counts, codes));
        }
        this.frozen = true;
    }


    private static void markCommitFailed(java.util.List<String> failed, String addonId) {
        if (!failed.contains(addonId)) {
            failed.add(addonId);
        }
    }

    private void rollbackCommit(GeneRegistry.Snapshot geneBaseline,
            ExtensionRegistries.Snapshot registriesBaseline, DataTypeRuntime.Snapshot dataBaseline,
            ConfigRegistry.Snapshot configBaseline, OverrideRegistry.Snapshot overrideBaseline,
            com.genecore.foundation.extension.ExtensionRegistry.Snapshot extensionBaseline,
            com.genecore.foundation.adaptation.SpeciesAdapterRegistry.Snapshot speciesAdapterBaseline,
            PhenotypeRegistries.Snapshot phenotypeBaseline,
            ContributionRegistry.Snapshot contributionBaseline,
            com.genecore.foundation.adaptation.CreatureSpeciesRegistry.Snapshot creatureSpeciesBaseline,
            com.genecore.foundation.adaptation.CreatureCapabilityRegistry.Snapshot creatureCapabilityBaseline,
            com.genecore.foundation.adaptation.CreatureAdapterRegistry.Snapshot creatureAdapterBaseline) {
        GeneRegistry.restoreState(geneBaseline);
        this.registries.restoreState(registriesBaseline);
        this.dataRuntime.restoreState(dataBaseline);
        this.configRegistry.restoreState(configBaseline);
        OverrideRegistry.restoreState(overrideBaseline);
        com.genecore.foundation.extension.ExtensionRegistry.restoreState(extensionBaseline);
        com.genecore.foundation.adaptation.SpeciesAdapterRegistry.restoreState(speciesAdapterBaseline);
        PhenotypeRegistries.restoreState(phenotypeBaseline);
        ContributionRegistry.restoreState(contributionBaseline);
        com.genecore.foundation.adaptation.CreatureSpeciesRegistry.restoreState(creatureSpeciesBaseline);
        com.genecore.foundation.adaptation.CreatureCapabilityRegistry.restoreState(creatureCapabilityBaseline);
        com.genecore.foundation.adaptation.CreatureAdapterRegistry.restoreState(creatureAdapterBaseline);
        PhenotypeResolver.clearCache();
    }

    /** Phase 1 of a commit: gene categories and authoritative gene definitions. */
    private void commitSessionGenes(AddonSession session, java.util.List<String> failed) {
        try {
            String extensionId = session.extensionIdFor("gene");
            for (GeneCategorySpec category : session.geneCategories.values()) {
                String cid = ContributionRegistry.register(extensionId, session.namespace(), "gene",
                        "gene_category", category.id(), 0,
                        com.genecore.api.ExtensionReplacementPolicy.ALLOW);
                if (!this.registries.putGeneCategory(category, session.origin(), null, extensionId, cid)) {
                    this.diagnostics.error("DUPLICATE_ID", session.namespace(), "gene category id already registered: " + category.id());
                    markCommitFailed(failed, session.namespace());
                }
            }
            for (Map.Entry<String, GeneSpec> entry : session.genes.entrySet()) {
                GeneDefinition definition = ExtensionPlatform.toGeneDefinition(entry.getValue());
                String cid = ContributionRegistry.register(extensionId, session.namespace(), "gene",
                        "gene_definition", entry.getKey(), 0,
                        com.genecore.api.ExtensionReplacementPolicy.ALLOW);
                if (!GeneRegistry.registerExternalContribution(definition, session.origin().id(),
                        extensionId, cid, 0)) {
                    ContributionRegistry.uninstallContribution(cid);
                    this.diagnostics.error("GENE_CONFLICT", session.namespace(), "gene id conflicts with an existing definition: " + entry.getKey());
                    markCommitFailed(failed, session.namespace());
                } else if (!this.registries.putGene(entry.getValue(), session.origin(), null, extensionId, cid)) {
                    this.diagnostics.error("DUPLICATE_ID", session.namespace(), "gene content id already registered: " + entry.getKey());
                    markCommitFailed(failed, session.namespace());
                }
            }
        }
        catch (Throwable throwable) {
            this.diagnostics.error("GENE_COMMIT_EXCEPTION", session.namespace(), throwable.toString());
            markCommitFailed(failed, session.namespace());
        }
    }

    /** Phase 2: additive gene-effect contributions. */
    private void commitSessionContributions(AddonSession session, java.util.List<String> failed) {
        try {
            String extensionId = session.extensionIdFor("gene");
            ArrayList<GeneEffectContribution> contributions = new ArrayList<GeneEffectContribution>(session.contributions.values());
            contributions.sort(Comparator.comparing(GeneEffectContribution::id));
            for (GeneEffectContribution contribution : contributions) {
                GeneEffect effect = GeneEffect.of(contribution.kind(), contribution.target(), contribution.amount(), contribution.note());
                String cid = ContributionRegistry.register(extensionId, session.namespace(), "gene",
                        "gene_effect", contribution.id(), 0,
                        com.genecore.api.ExtensionReplacementPolicy.ALLOW);
                if (!GeneRegistry.addEffectsContribution(contribution.targetGeneId(), List.of(effect),
                        session.origin().id(), extensionId, cid, 0)) {
                    ContributionRegistry.uninstallContribution(cid);
                    this.diagnostics.error("GENE_EFFECT_TARGET_MISSING", session.namespace(), "contribution " + contribution.id() + " targets unknown gene " + contribution.targetGeneId());
                    markCommitFailed(failed, session.namespace());
                }
                if (!this.registries.putContribution(contribution, session.origin(), null, extensionId, cid)) {
                    this.diagnostics.error("DUPLICATE_ID", session.namespace(), "gene effect id already registered: " + contribution.id());
                    markCommitFailed(failed, session.namespace());
                }
            }
        }
        catch (Throwable throwable) {
            this.diagnostics.error("EFFECT_COMMIT_EXCEPTION", session.namespace(), throwable.toString());
            markCommitFailed(failed, session.namespace());
        }
    }

    /** Phase 3: additive content registries, config schemas and data types. */
    private void commitSessionContent(AddonSession session, java.util.List<String> failed) {
        try {
            String speciesExt = session.extensionIdFor("species");
            for (SpeciesSpec value : session.species.values()) {
                String cid = ContributionRegistry.register(speciesExt, session.namespace(), "species",
                        "species_definition", value.id(), 0,
                        com.genecore.api.ExtensionReplacementPolicy.ALLOW);
                if (!this.registries.putSpecies(value, session.origin(), null, speciesExt, cid)) {
                    ContributionRegistry.uninstallContribution(cid);
                    this.diagnostics.error("DUPLICATE_ID", session.namespace(), "species id already registered: " + value.id());
                    markCommitFailed(failed, session.namespace());
                }
            }
            String organExt = session.extensionIdFor("organ");
            for (OrganSpec value : session.organs.values()) {
                String cid = ContributionRegistry.register(organExt, session.namespace(), "organ",
                        "organ_definition", value.id(), 0,
                        com.genecore.api.ExtensionReplacementPolicy.ALLOW);
                if (!this.registries.putOrgan(value, session.origin(), null, organExt, cid)) {
                    ContributionRegistry.uninstallContribution(cid);
                    this.diagnostics.error("DUPLICATE_ID", session.namespace(), "organ id already registered: " + value.id());
                    markCommitFailed(failed, session.namespace());
                }
            }
            String dataExt = session.extensionIdFor("data");
            for (ExtensionDataType<?> dataType : session.dataTypes.values()) {
                String cid = ContributionRegistry.register(dataExt, session.namespace(), "data",
                        "data_type", dataType.id(), 0,
                        com.genecore.api.ExtensionReplacementPolicy.ALLOW);
                if (!this.dataRuntime.register(dataType, session.origin(), null, dataExt, cid)) {
                    ContributionRegistry.uninstallContribution(cid);
                    this.diagnostics.error("DATA_TYPE_COMMIT_FAILED", session.namespace(), dataType.id());
                    markCommitFailed(failed, session.namespace());
                } else if (!this.registries.putDataType(dataType, session.origin(), null, dataExt, cid)) {
                    this.diagnostics.error("DUPLICATE_ID", session.namespace(), "data type id already registered: " + dataType.id());
                    markCommitFailed(failed, session.namespace());
                }
            }
            String behaviorExt = session.extensionIdFor("behavior");
            for (BehaviorSpec value : session.behaviors.values()) {
                String cid = ContributionRegistry.register(behaviorExt, session.namespace(), "behavior",
                        "behavior_definition", value.id(), 0,
                        com.genecore.api.ExtensionReplacementPolicy.ALLOW);
                if (!this.registries.putBehavior(value, session.origin(), null, behaviorExt, cid)) {
                    ContributionRegistry.uninstallContribution(cid);
                    this.diagnostics.error("DUPLICATE_ID", session.namespace(), "behavior id already registered: " + value.id());
                    markCommitFailed(failed, session.namespace());
                }
            }
            String inheritanceExt = session.extensionIdFor("inheritance");
            for (InheritanceRuleSpec value : session.inheritanceRules.values()) {
                String cid = ContributionRegistry.register(inheritanceExt, session.namespace(), "inheritance",
                        "inheritance_rule", value.id(), 0,
                        com.genecore.api.ExtensionReplacementPolicy.ALLOW);
                if (!this.registries.putInheritanceRule(value, session.origin(), null, inheritanceExt, cid)) {
                    ContributionRegistry.uninstallContribution(cid);
                    this.diagnostics.error("DUPLICATE_ID", session.namespace(), "inheritance rule id already registered: " + value.id());
                    markCommitFailed(failed, session.namespace());
                }
            }
            String machineExt = session.extensionIdFor("machine");
            for (MachineSpec value : session.machines.values()) {
                String cid = ContributionRegistry.register(machineExt, session.namespace(), "machine",
                        "machine_definition", value.id(), 0,
                        com.genecore.api.ExtensionReplacementPolicy.ALLOW);
                if (!this.registries.putMachine(value, session.origin(), null, machineExt, cid)) {
                    ContributionRegistry.uninstallContribution(cid);
                    this.diagnostics.error("DUPLICATE_ID", session.namespace(), "machine id already registered: " + value.id());
                    markCommitFailed(failed, session.namespace());
                }
            }
            String recipeExt = session.extensionIdFor("recipe");
            for (ProcessingRecipeSpec value : session.recipes.values()) {
                String cid = ContributionRegistry.register(recipeExt, session.namespace(), "recipe",
                        "processing_recipe", value.id(), 0,
                        com.genecore.api.ExtensionReplacementPolicy.ALLOW);
                if (!this.registries.putRecipe(value, session.origin(), null, recipeExt, cid)) {
                    ContributionRegistry.uninstallContribution(cid);
                    this.diagnostics.error("DUPLICATE_ID", session.namespace(), "recipe id already registered: " + value.id());
                    markCommitFailed(failed, session.namespace());
                }
            }
            String guideExt = session.extensionIdFor("guide");
            for (GuideChapterSpec value : session.guideChapters.values()) {
                String cid = ContributionRegistry.register(guideExt, session.namespace(), "guide",
                        "guide_chapter", value.id(), 0,
                        com.genecore.api.ExtensionReplacementPolicy.ALLOW);
                if (!this.registries.putGuideChapter(value, session.origin(), null, guideExt, cid)) {
                    ContributionRegistry.uninstallContribution(cid);
                    this.diagnostics.error("DUPLICATE_ID", session.namespace(), "guide chapter id already registered: " + value.id());
                    markCommitFailed(failed, session.namespace());
                }
            }
            String worldgenExt = session.extensionIdFor("worldgen");
            for (WorldgenSpec value : session.worldgen.values()) {
                String cid = ContributionRegistry.register(worldgenExt, session.namespace(), "worldgen",
                        "worldgen_definition", value.id(), 0,
                        com.genecore.api.ExtensionReplacementPolicy.ALLOW);
                if (!this.registries.putWorldgen(value, session.origin(), null, worldgenExt, cid)) {
                    ContributionRegistry.uninstallContribution(cid);
                    this.diagnostics.error("DUPLICATE_ID", session.namespace(), "worldgen id already registered: " + value.id());
                    markCommitFailed(failed, session.namespace());
                }
            }
            String scriptExt = session.extensionIdFor("script");
            for (ScriptExtensionSpec value : session.scripts.values()) {
                String cid = ContributionRegistry.register(scriptExt, session.namespace(), "script",
                        "script_extension", value.id(), 0,
                        com.genecore.api.ExtensionReplacementPolicy.ALLOW);
                if (!this.registries.putScript(value, session.origin(), null, scriptExt, cid)) {
                    ContributionRegistry.uninstallContribution(cid);
                    this.diagnostics.error("DUPLICATE_ID", session.namespace(), "script id already registered: " + value.id());
                    markCommitFailed(failed, session.namespace());
                }
            }
            String tagExt = session.extensionIdFor("tag");
            for (Map.Entry<String, Set<String>> entry : session.tags.entrySet()) {
                String cid = ContributionRegistry.register(tagExt, session.namespace(), "tag",
                        "content_tag", entry.getKey(), 0,
                        com.genecore.api.ExtensionReplacementPolicy.ALLOW);
                if (!this.registries.putTag(entry.getKey(), entry.getValue(), session.origin(), null, tagExt, cid)) {
                    ContributionRegistry.uninstallContribution(cid);
                    this.diagnostics.error("DUPLICATE_ID", session.namespace(), "tag already registered: " + entry.getKey());
                    markCommitFailed(failed, session.namespace());
                }
            }
            String configExt = session.extensionIdFor("config");
            for (ConfigSchemaSpec schema : session.configSchemas.values()) {
                String cid = ContributionRegistry.register(configExt, session.namespace(), "config",
                        "config_schema", schema.schemaId(), 0,
                        com.genecore.api.ExtensionReplacementPolicy.ALLOW);
                if (!this.configRegistry.register(schema, session.origin(), true, null, configExt, cid)) {
                    ContributionRegistry.uninstallContribution(cid);
                    Diagnostic validation = this.diagnostics.forSource(session.namespace()).stream()
                            .filter(Diagnostic::isError).reduce((a, b) -> b).orElse(null);
                    if (validation == null) {
                        this.diagnostics.error("CONFIG_COMMIT_FAILED", session.namespace(), schema.schemaId());
                    }
                    markCommitFailed(failed, session.namespace());
                }
            }
        }
        catch (Throwable throwable) {
            this.diagnostics.error("COMMIT_EXCEPTION", session.namespace(), throwable.toString());
            markCommitFailed(failed, session.namespace());
        }
    }

    private static void putCount(Map<String, Integer> counts, String key, int value) {
        if (value > 0) {
            counts.put(key, value);
        }
    }

    private boolean validateSessionContent(AddonSession session, Map<String, AddonSession> candidate) {
        boolean ok = true;
        ArrayList<Diagnostic> errors = new ArrayList<Diagnostic>();
        ContentOrigin origin = session.origin();
        String source = session.namespace();
        LinkedHashSet<String> knownGenes = new LinkedHashSet<String>(GeneRegistry.ids());
        LinkedHashSet<String> knownCategories = new LinkedHashSet<String>(CORE_CATEGORIES);
        LinkedHashSet<String> knownSpecies = new LinkedHashSet<String>(CORE_SPECIES);
        LinkedHashSet<String> knownOrgans = new LinkedHashSet<String>();
        LinkedHashSet<String> knownBehaviors = new LinkedHashSet<String>();
        LinkedHashSet<String> knownRules = new LinkedHashSet<String>();
        LinkedHashSet<String> knownMachines = new LinkedHashSet<String>();
        LinkedHashSet<String> knownRecipes = new LinkedHashSet<String>();
        LinkedHashSet<String> knownGuideChapters = new LinkedHashSet<String>();
        for (AddonSession other : candidate.values()) {
            knownGenes.addAll(other.genes.keySet());
            knownCategories.addAll(other.geneCategories.keySet());
            knownSpecies.addAll(other.species.keySet());
            knownOrgans.addAll(other.organs.keySet());
            for (GeneSpec gene : other.genes.values()) {
                for (GeneSpec.OrganBindingSpec organBindingSpec : gene.organs()) {
                    knownOrgans.add(organBindingSpec.organId());
                }
            }
            knownBehaviors.addAll(other.behaviors.keySet());
            knownRules.addAll(other.inheritanceRules.keySet());
            knownMachines.addAll(other.machines.keySet());
            knownRecipes.addAll(other.recipes.keySet());
            for (String chapterId : other.guideChapters.keySet()) {
                knownGuideChapters.add(chapterId);
            }
        }
        LinkedHashSet<String> seenGuidePages = new LinkedHashSet<String>();
        for (AddonSession other : candidate.values()) {
            for (GuideChapterSpec chapter : other.guideChapters.values()) {
                for (com.genecore.api.GuidePageSpec page : chapter.pages()) {
                    if (seenGuidePages.add(page.id()) || other != session) continue;
                    errors.add(Diagnostic.error("DUPLICATE_ID", source, "duplicate guide page id: " + page.id()));
                }
            }
        }
        for (GeneSpec gene : session.genes.values()) {
            if (!knownCategories.contains(gene.category())) {
                errors.add(Diagnostic.error("INVALID_GENE_CATEGORY", source, "gene " + gene.id() + " uses unknown category " + gene.category()));
            }
            for (String string : gene.conflicts()) {
                if (ExtensionPlatform.geneKnown(string, knownGenes)) continue;
                errors.add(Diagnostic.error("UNKNOWN_GENE_REFERENCE", source, "gene " + gene.id() + " conflicts with unknown gene " + string));
            }
            for (String string : gene.compatibleSpecies()) {
                if (knownSpecies.contains(string) || string.startsWith("minecraft:")) continue;
                errors.add(Diagnostic.error("UNKNOWN_SPECIES", source, "gene " + gene.id() + " lists unknown compatible species " + string));
            }
        }
        for (GeneEffectContribution contribution : session.contributions.values()) {
            if (ExtensionPlatform.geneKnown(contribution.targetGeneId(), knownGenes)) continue;
            errors.add(Diagnostic.error("UNKNOWN_GENE_REFERENCE", source, "contribution " + contribution.id() + " targets unknown gene " + contribution.targetGeneId()));
        }
        for (SpeciesSpec species : session.species.values()) {
            for (String string : species.defaultGenes()) {
                if (ExtensionPlatform.geneKnown(string, knownGenes)) continue;
                errors.add(Diagnostic.error("UNKNOWN_GENE_REFERENCE", source, "species " + species.id() + " default gene is unknown: " + string));
            }
            for (String string : species.organs()) {
                if (knownOrgans.contains(string)) continue;
                errors.add(Diagnostic.error("UNKNOWN_ORGAN_REFERENCE", source, "species " + species.id() + " references unknown organ " + string));
            }
            for (String string : species.behaviors()) {
                if (knownBehaviors.contains(string) || string.startsWith("genecore:")) continue;
                errors.add(Diagnostic.error("UNKNOWN_BEHAVIOR_REFERENCE", source, "species " + species.id() + " references unknown behavior " + string));
            }
            if (species.inheritanceRuleId().isEmpty() || knownRules.contains(species.inheritanceRuleId()) || species.inheritanceRuleId().startsWith("genecore:")) continue;
            errors.add(Diagnostic.error("UNKNOWN_INHERITANCE_RULE", source, "species " + species.id() + " references unknown inheritance rule " + species.inheritanceRuleId()));
        }
        for (InheritanceRuleSpec rule : session.inheritanceRules.values()) {
            for (String string : rule.speciesIds()) {
                if (CORE_SPECIES.contains(string) || string.startsWith("genecore:")) {
                    errors.add(Diagnostic.error("CORE_SPECIES_PROTECTED", source, "inheritance rule " + rule.id() + " cannot override core species " + string));
                    continue;
                }
                if (knownSpecies.contains(string)) continue;
                errors.add(Diagnostic.error("UNKNOWN_SPECIES", source, "inheritance rule " + rule.id() + " references unknown species " + string));
            }
            for (String string : rule.geneIds()) {
                if (ExtensionPlatform.geneKnown(string, knownGenes)) continue;
                errors.add(Diagnostic.error("UNKNOWN_GENE_REFERENCE", source, "inheritance rule " + rule.id() + " references unknown gene " + string));
            }
            if (rule.requiredGuideChapterId().isEmpty() || rule.requiredGuideChapterId().startsWith("genecore:") || knownGuideChapters.contains(rule.requiredGuideChapterId())) continue;
            errors.add(Diagnostic.error("UNKNOWN_GUIDE_CHAPTER_REFERENCE", source, "inheritance rule " + rule.id() + " requires unknown guide chapter " + rule.requiredGuideChapterId()));
        }
        for (MachineSpec machine : session.machines.values()) {
            for (String string : machine.recipeIds()) {
                if (knownRecipes.contains(string) || string.startsWith("genecore:")) continue;
                errors.add(Diagnostic.error("UNKNOWN_RECIPE_REFERENCE", source, "machine " + machine.id() + " references unknown recipe " + string));
            }
            if (machine.requiredGuideChapterId().isEmpty() || machine.requiredGuideChapterId().startsWith("genecore:") || knownGuideChapters.contains(machine.requiredGuideChapterId())) continue;
            errors.add(Diagnostic.error("UNKNOWN_GUIDE_CHAPTER_REFERENCE", source, "machine " + machine.id() + " requires unknown guide chapter " + machine.requiredGuideChapterId()));
        }
        for (ProcessingRecipeSpec recipe : session.recipes.values()) {
            if (!recipe.machineId().startsWith("genecore:") && !knownMachines.contains(recipe.machineId())) {
                errors.add(Diagnostic.error("UNKNOWN_MACHINE_REFERENCE", source, "recipe " + recipe.id() + " references unknown machine " + recipe.machineId()));
            }
            if (recipe.requiredGuideChapterId().isEmpty() || recipe.requiredGuideChapterId().startsWith("genecore:") || knownGuideChapters.contains(recipe.requiredGuideChapterId())) continue;
            errors.add(Diagnostic.error("UNKNOWN_GUIDE_CHAPTER_REFERENCE", source, "recipe " + recipe.id() + " requires unknown guide chapter " + recipe.requiredGuideChapterId()));
        }
        for (ConfigSchemaSpec schema : session.configSchemas.values()) {
            ArrayList<Diagnostic> configErrors;
            if (this.configRegistry.validate(schema, origin, true, configErrors = new ArrayList<Diagnostic>())) continue;
            errors.addAll(configErrors);
        }
        for (Diagnostic error : errors) {
            this.diagnostics.add(error);
        }
        if (!errors.isEmpty()) {
            ok = false;
        }
        if (this.diagnostics.forSource(source).stream().anyMatch(Diagnostic::isError)) {
            ok = false;
        }
        return ok;
    }

    private static boolean geneKnown(String id, Set<String> knownGenes) {
        if (id == null || id.isBlank()) {
            return false;
        }
        String normalized = GeneDefinition.normalize(id);
        return knownGenes.contains(normalized) || GeneRegistry.exists(normalized)
                || GeneRegistry.isKnownGene(normalized);
    }

    static GeneDefinition toGeneDefinition(GeneSpec spec) {
        GeneCategory category = GeneCategory.fromLegacyName(spec.category());
        ArrayList<GeneEffect> effects = new ArrayList<GeneEffect>();
        for (GeneSpec.EffectSpec effectSpec : spec.effects()) {
            effects.add(GeneEffect.of(effectSpec.kind(), effectSpec.target(), effectSpec.amount(), effectSpec.note()));
        }
        ArrayList<ProductionCapability> arrayList = new ArrayList<ProductionCapability>();
        for (GeneSpec.ProductionSpec entry : spec.production()) {
            arrayList.add(new ProductionCapability(entry.id(), "", entry.proteinId(), entry.outputItemId(), entry.outputCount(), entry.cycleTicks(), entry.nutrientCost(), entry.environmentRequirementId()));
        }
        // GeneSpec organ bindings stay in the public API as reserved data-only metadata; the v1.0 P2
        // runtime organ system was removed, so they are intentionally not projected into GeneMetadata.
        GeneMetadata geneMetadata = new GeneMetadata(spec.mutationOnly(), effects, spec.appearanceTraits(), arrayList, List.of());
        return GeneDefinition.of(spec.id(), spec.sourceSpecies(), category, spec.compatibleSpecies(), spec.conflicts(), spec.bandSize(), spec.bandColor(), spec.mutationOnly(), geneMetadata);
    }

    public synchronized List<AddonInfo> addonInfos() {
        return Collections.unmodifiableList(new ArrayList<AddonInfo>(this.addonInfos.values()));
    }

    /** Stage 03: cheap guard used by the server tick router before allocating behavior state. */
    public boolean hasBehaviors() {
        return !this.registries.behaviors().isEmpty();
    }

    public int runBehaviors(String speciesId, Set<String> activeGenes, long gameTime, Map<String, Object> state) {
        ArrayList<BehaviorSpec> list = new ArrayList<BehaviorSpec>();
        for (Sourced<BehaviorSpec> sourced : this.registries.behaviors().values()) {
            list.add(sourced.value());
        }
        list.sort(Comparator.comparing(BehaviorSpec::id));
        LinkedHashMap<String, Object> sharedState = state == null ? new LinkedHashMap<String, Object>() : new LinkedHashMap<String, Object>(state);
        int executed = 0;
        for (BehaviorSpec behavior : list) {
            if (!behavior.matches(speciesId, activeGenes)) continue;
            try {
                behavior.handler().run(new BehaviorSpec.BehaviorContext(speciesId, activeGenes, gameTime, sharedState));
                ++executed;
            }
            catch (RuntimeException ex) {
                this.diagnostics.error("BEHAVIOR_EXCEPTION", behavior.id(), ex.getClass().getSimpleName() + ": " + ex.getMessage());
            }
        }
        return executed;
    }

    public List<InheritanceRuleSpec> matchingInheritanceRules(String speciesId, String geneId, String mode) {
        String gene = geneId == null ? "" : GeneDefinition.normalize(geneId);
        return this.registries.inheritanceRulesFor(speciesId, gene, mode == null ? "default" : mode);
    }

    public float inheritanceChanceDelta(String speciesId, String geneId, String mode) {
        float delta = 0.0f;
        for (InheritanceRuleSpec rule : this.matchingInheritanceRules(speciesId, geneId, mode)) {
            delta += rule.chanceDelta();
        }
        return delta;
    }

    public float effectiveInheritanceChance(float baseChance, String speciesId, String geneId, String mode) {
        float value = baseChance + this.inheritanceChanceDelta(speciesId, geneId, mode);
        return Math.max(0.0f, Math.min(1.0f, value));
    }

    public int loadIndex(String addonId) {
        return this.loadOrder.getOrDefault(addonId, Integer.MAX_VALUE);
    }

    public String summary() {
        long errors = this.diagnostics.errors().size();
        return "frozen=" + this.frozen + ", addons=" + this.addonInfos.size() + ", diagnostics=" + this.diagnostics.all().size() + ", errors=" + errors;
    }

    public synchronized void resetForTesting() {
        this.pending.clear();
        this.sessions.clear();
        this.addonInfos.clear();
        this.loadOrder.clear();
        this.diagnostics.clear();
        this.registries.clear();
        this.configRegistry.clear();
        this.dataRuntime.clear();
        OverrideRegistry.clear();
        com.genecore.foundation.extension.ExtensionRegistry.reset();
        com.genecore.foundation.adaptation.SpeciesAdapterRegistry.reset();
        GeneRegistry.resetExtensions();
        PhenotypeRegistries.resetExtensionsForTesting();
        com.genecore.foundation.adaptation.CreatureSpeciesRegistry.resetExtensionsForTesting();
        com.genecore.foundation.adaptation.CreatureCapabilityRegistry.resetExtensionsForTesting();
        com.genecore.foundation.adaptation.CreatureAdapterRegistry.resetExtensionsForTesting();
        ContributionRegistry.reset();
        PhenotypeResolver.clearCache();
        this.frozen = false;
        this.coreBootstrapped = false;
        this.bootstrapCore();
    }

    public static Optional<ConfigEntryView> findConfig(String fullKey) {
        return INSTANCE.config().find(fullKey);
    }

    public static void verifyCoreProtection() {
        if (GeneRegistry.coreSnapshot().size() != 50) {
            throw new IllegalStateException("core gene snapshot must contain 50 definitions");
        }
    }
}

