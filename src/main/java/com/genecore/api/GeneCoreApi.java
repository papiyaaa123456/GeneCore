package com.genecore.api;

import com.genecore.api.AddonDescriptor;
import com.genecore.api.AddonInfo;
import com.genecore.api.ApiVersion;
import com.genecore.api.AbilityOverrideBus;
import com.genecore.api.ConfigQuery;
import com.genecore.api.ContentQuery;
import com.genecore.api.DataService;
import com.genecore.api.DeprecationInfo;
import com.genecore.api.Diagnostic;
import com.genecore.api.ExtensionOverrides;
import com.genecore.api.GeneCoreAddon;
import com.genecore.api.GuideChapterSpec;
import com.genecore.api.MechanicPoint;
import com.genecore.api.TextureTarget;
import com.genecore.extension.ExtensionPlatform;
import com.genecore.extension.OverrideRegistry;
import com.genecore.tutorial.TutorialCatalog;
import java.util.List;

public final class GeneCoreApi {
    public static final String MOD_ID = "genecore";
    public static final String API_GROUP = "genecore";
    public static final ApiVersion API_VERSION = new ApiVersion(1, 0, 0);
    public static final String HOST_VERSION = "1.0.0";
    private static final List<DeprecationInfo> DEPRECATIONS = List.of(new DeprecationInfo("GeneCoreApi.legacyVersionString()", "1.0.0", "2.0.0", "GeneCoreApi.API_VERSION", "Use structured ApiVersion; string helper is retained for 1.x."), new DeprecationInfo("AddonDescriptor.minApiVersion decoration with 'v' prefix", "1.0.0", "2.0.0", "ApiVersion.parse(\"1.0.0\")", "Leading 'v' prefixes are rejected by the 1.x parser."));

    private GeneCoreApi() {
    }

    public static boolean registerAddon(AddonDescriptor descriptor, GeneCoreAddon addon) {
        return ExtensionPlatform.getInstance().registerAddon(descriptor, addon);
    }

    public static ContentQuery content() {
        return ExtensionPlatform.getInstance().content();
    }

    public static ConfigQuery config() {
        return ExtensionPlatform.getInstance().config();
    }

    public static DataService data() {
        return ExtensionPlatform.getInstance().data();
    }

    /**
     * Always-available open override bus for integration mods: replace runtime-drawn textures,
     * translated descriptions and gameplay mechanics without going through addon load-order
     * freezing. Safe to call from any mod constructor/setup; entries are resolved immediately by
     * priority (higher wins, later registration wins on ties).
     */
    public static ExtensionOverrides extensions() {
        return OverrideRegistry.externalOverrides();
    }

    /**
     * Stage 02: always-available global ability override bus. Use {@code replace(...)} to own an
     * ability with a custom executor or {@code cancel(...)} to disable it immediately.
     */
    public static AbilityOverrideBus abilityExecutors() {
        return GlobalAbilityOverrideBus.INSTANCE;
    }

    /** Stage 02: registers an immediate external species ability adapter. */
    public static boolean registerSpeciesAbilityAdapter(
            com.genecore.foundation.ability.SpeciesAbilityAdapterSpec spec) {
        if (spec == null) {
            return false;
        }
        com.genecore.foundation.ability.SpeciesAbilityAdapterRegistry.registerExternal("genecore:api", spec);
        return true;
    }

    /** Stage 02: unified status of one ability on one entity (server or client read-only). */
    public static com.genecore.foundation.ability.AbilityStatus abilityStatus(
            net.minecraft.world.entity.LivingEntity entity, String abilityId) {
        return com.genecore.genecore.AbilityExecutionSystem.status(entity, abilityId);
    }

    /** Stage 02: statuses of every ability relevant to this entity's genotype/phenotype. */
    public static List<com.genecore.foundation.ability.AbilityStatus> abilityStatuses(
            net.minecraft.world.entity.LivingEntity entity) {
        return com.genecore.genecore.AbilityExecutionSystem.statuses(entity);
    }

    /** Stage 02: human-readable diagnosis for why an ability is or is not effective. */
    public static String abilityDiagnosis(net.minecraft.world.entity.LivingEntity entity, String abilityId) {
        return com.genecore.genecore.AbilityExecutionSystem.diagnose(entity, abilityId);
    }

    /** Stage 02: true only when the ability definition has a real wired executor and is not cancelled. */
    public static boolean isAbilityImplemented(String abilityId) {
        return com.genecore.foundation.ability.AbilityStatusResolver.isImplemented(abilityId);
    }

    /** Stage 02: globally enable/disable one ability at runtime (server authoritative). */
    public static void setAbilityEnabled(String abilityId, boolean enabled) {
        com.genecore.genecore.AbilityExecutionSystem.setAbilityEnabled(abilityId, enabled);
    }

    /** Stage 02: bounded ability execution diagnostic buffer. */
    public static List<com.genecore.foundation.ability.AbilityDiagnosticEntry> abilityDiagnostics() {
        return com.genecore.foundation.ability.AbilityDiagnosticLog.entries();
    }

    /** Stage 03: extension descriptors and lifecycle status. */
    public static List<com.genecore.api.ExtensionStatus> extensionStatuses() {
        return com.genecore.foundation.extension.ExtensionRegistry.all();
    }

    /** Stage 03: status of one declared extension, or null when unknown. */
    public static com.genecore.api.ExtensionStatus extensionStatus(String extensionId) {
        return com.genecore.foundation.extension.ExtensionRegistry.status(extensionId);
    }

    /** Stage 03: runtime-safe enable/disable toggle for a declared extension. */
    public static boolean setExtensionEnabled(String extensionId, boolean enabled) {
        boolean changed = com.genecore.foundation.extension.ExtensionRegistry.setEnabled(extensionId, enabled);
        if (changed) {
            com.genecore.extension.OverrideRegistry.notifyExtensionStateChanged();
        }
        return changed;
    }

    /** Stage 04: dependency-aware toggle returning the affected extension ids and failure code. */
    public static com.genecore.foundation.extension.ExtensionRegistry.DependencyChangeResult
            changeExtensionEnabled(String extensionId, boolean enabled,
                    com.genecore.foundation.extension.ExtensionRegistry.DependencyPolicy policy) {
        return com.genecore.foundation.extension.ExtensionRegistry.setEnabled(extensionId, enabled, policy);
    }

    /** Stage 04: strict uninstall by default; cascade=true also removes dependent extensions. */
    public static boolean uninstallExtension(String extensionId, boolean cascade) {
        return com.genecore.foundation.extension.ExtensionRegistry.uninstall(extensionId, cascade);
    }

    /** Stage 04: all ledger-tracked contributions with source, state and policy metadata. */
    public static List<com.genecore.foundation.extension.ContributionRegistry.Contribution> extensionContributions() {
        return com.genecore.foundation.extension.ContributionRegistry.all();
    }

    /** Stage 04: contributions owned by one extension. */
    public static List<com.genecore.foundation.extension.ContributionRegistry.Contribution>
            extensionContributions(String extensionId) {
        return com.genecore.foundation.extension.ContributionRegistry.byExtension(extensionId);
    }

    /** Stage 04: lookup one contribution by id. */
    public static com.genecore.foundation.extension.ContributionRegistry.Contribution
            extensionContribution(String contributionId) {
        return com.genecore.foundation.extension.ContributionRegistry.get(contributionId);
    }

    /** Stage 04: manual contribution toggle; owning extension state still gates activation. */
    public static boolean setContributionEnabled(String contributionId, boolean enabled) {
        return com.genecore.foundation.extension.ContributionRegistry.setEnabled(contributionId, enabled);
    }

    /** Stage 06: registers an immediate external species identity contribution. */
    public static boolean registerCreatureSpecies(ExtensionDescriptor descriptor, CreatureSpeciesSpec spec) {
        return com.genecore.foundation.adaptation.CreatureSpeciesRegistry.registerExtension(descriptor, spec);
    }

    /** Stage 06: registers an immediate external creature capability contribution. */
    public static boolean registerCreatureCapability(ExtensionDescriptor descriptor, CreatureCapabilitySpec spec) {
        return com.genecore.foundation.adaptation.CreatureCapabilityRegistry.registerExtension(descriptor, spec);
    }

    /** Stage 06: registers an immediate external creature adapter contribution. */
    public static boolean registerCreatureAdapter(ExtensionDescriptor descriptor, CreatureAdapter adapter) {
        return !com.genecore.foundation.adaptation.CreatureAdapterRegistry
                .registerExtension(descriptor, adapter).isEmpty();
    }

    /** Stage 06: resolves the effective merged adapter snapshot for a species/entity id. */
    public static java.util.Optional<com.genecore.foundation.adaptation.CreatureAdapterRegistry.ResolvedCreatureAdapter>
            creatureAdapter(String speciesOrEntityId) {
        return com.genecore.foundation.adaptation.CreatureAdapterRegistry.find(speciesOrEntityId);
    }

    /** Stage 06: effective expanded capability ids for a species/entity id. */
    public static java.util.Set<String> creatureCapabilities(String speciesOrEntityId) {
        return com.genecore.foundation.adaptation.CreatureAdaptationService.capabilities(speciesOrEntityId);
    }

    /** Stage 06: deterministic classifications for an entity type (primary first, conflicts preserved). */
    public static List<String> creatureEntityClassifications(String entityTypeId) {
        return com.genecore.foundation.adaptation.CreatureSpeciesRegistry.classificationsForEntity(entityTypeId);
    }

    /** Stage 06: unified gene compatibility result including species ancestry and adapter veto. */
    public static CreatureCompatibilityResult creatureGeneCompatibility(String geneId, String speciesOrEntityId) {
        com.genecore.foundation.gene.GeneDefinition definition =
                com.genecore.foundation.gene.GeneRegistry.get(geneId);
        if (definition == null) {
            return CreatureCompatibilityResult.deny("GENE_NOT_FOUND", "unknown gene " + geneId);
        }
        return com.genecore.foundation.adaptation.CreatureAdaptationService
                .geneCompatibility(definition, speciesOrEntityId);
    }

    /** Stage 06: optional species identity lookup. */
    public static java.util.Optional<CreatureSpeciesSpec> creatureSpecies(String speciesId) {
        return com.genecore.foundation.adaptation.CreatureSpeciesRegistry.find(speciesId);
    }

    /** Stage 04: uninstall one contribution and physically clean its resource entry. */
    public static boolean uninstallContribution(String contributionId) {
        return com.genecore.foundation.extension.ContributionRegistry.uninstallContribution(contributionId);
    }

    /** Stage 04: addon-level enable/disable across all descriptors owned by the addon. */
    public static com.genecore.foundation.extension.ExtensionRegistry.DependencyChangeResult setAddonEnabled(
            String addonId, boolean enabled,
            com.genecore.foundation.extension.ExtensionRegistry.DependencyPolicy policy) {
        return ExtensionPlatform.getInstance().setAddonEnabled(addonId, enabled, policy);
    }

    /** Stage 04: addon-level uninstall; removes extensions, resources, session and AddonInfo. */
    public static boolean uninstallAddon(String addonId, boolean cascade) {
        return ExtensionPlatform.getInstance().uninstallAddon(addonId, cascade);
    }

    /** Stage 04: equal-priority competing active contributions for diagnostics. */
    public static List<com.genecore.foundation.extension.ContributionRegistry.ContributionConflict>
            contributionConflicts() {
        return com.genecore.foundation.extension.ContributionRegistry.conflicts();
    }

    /** Stage 04: direct dependents of a declared extension. */
    public static List<String> dependentExtensions(String extensionId) {
        return com.genecore.foundation.extension.ExtensionRegistry.dependents(extensionId);
    }

    /** Stage 03: extension lifecycle diagnostics (bounded). */
    public static List<Diagnostic> extensionDiagnostics() {
        return com.genecore.foundation.extension.ExtensionRegistry.diagnostics();
    }

    /** Stage 03: deterministic conflict report for competing terminal mechanic claims. */
    public static List<com.genecore.extension.OverrideRegistry.MechanicConflict> mechanicConflicts() {
        return com.genecore.extension.OverrideRegistry.conflicts();
    }

    /** Stage 05: deterministic conflict report for one mechanic point. */
    public static List<com.genecore.extension.OverrideRegistry.MechanicConflict> mechanicConflicts(
            MechanicPoint point) {
        return com.genecore.extension.OverrideRegistry.conflicts(point);
    }

    /** Stage 05: every registered controller/wrapper for a point with live state and source. */
    public static List<MechanicControllerInfo> mechanicControllers(MechanicPoint point) {
        return com.genecore.extension.OverrideRegistry.controllers(point);
    }

    /** Stage 05: the current effective controller (TAKEOVER winner, else REPLACE, else top participant). */
    public static java.util.Optional<MechanicControllerInfo> mechanicController(MechanicPoint point) {
        return com.genecore.extension.OverrideRegistry.controller(point);
    }

    /** Stage 05: recent execution trace steps across points (bounded, oldest first). */
    public static List<MechanicTraceStep> mechanicTrace() {
        return com.genecore.extension.OverrideRegistry.traceSteps();
    }

    /** Stage 05: bounded mechanic diagnostics (registration errors, conflict resolutions, hook failures). */
    public static List<MechanicDiagnostic> mechanicDiagnostics() {
        return com.genecore.extension.OverrideRegistry.diagnostics();
    }

    /** Stage 05: how many times a compiled mechanic snapshot was rebuilt (performance diagnostics). */
    public static long mechanicCompilationCount() {
        return com.genecore.extension.OverrideRegistry.compilationCount();
    }

    /** Stage 03: public gene-registry mutation hooks for diagnostics/tests. */
    public static boolean geneIsPresent(String geneId) {
        return com.genecore.foundation.gene.GeneRegistry.get(geneId) != null;
    }

    /** Every mechanic hook point exposed by the host, for integration mod discovery/UI. */
    public static List<MechanicPoint> extensionPoints() {
        return List.of(MechanicPoint.values());
    }

    /** Every runtime texture slot family that can be re-skinned. */
    public static List<TextureTarget> textureTargets() {
        return List.of(TextureTarget.values());
    }

    public static List<Diagnostic> diagnostics() {
        return ExtensionPlatform.getInstance().diagnostics();
    }

    public static List<AddonInfo> addons() {
        return ExtensionPlatform.getInstance().content().addons();
    }

    public static boolean isFrozen() {
        return ExtensionPlatform.getInstance().isFrozen();
    }

    /** All handbook chapters in display order: core chapters first by order, then addon chapters. */
    public static List<GuideChapterSpec> guideChapters() {
        return TutorialCatalog.chapters();
    }

    /** Looks up one handbook chapter by namespaced id, or null when absent. */
    public static GuideChapterSpec guideChapter(String id) {
        return TutorialCatalog.chapter(id);
    }

    public static List<DeprecationInfo> deprecations() {
        return DEPRECATIONS;
    }

    @Deprecated(forRemoval=true)
    public static String legacyVersionString() {
        return API_VERSION.toString();
    }
}

