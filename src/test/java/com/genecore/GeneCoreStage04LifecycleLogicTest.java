package com.genecore;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import com.genecore.api.AddonContext;
import com.genecore.api.AddonDescriptor;
import com.genecore.api.AddonInfo;
import com.genecore.api.BehaviorSpec;
import com.genecore.api.ConfigSchemaSpec;
import com.genecore.api.ExtensionDataType;
import com.genecore.api.ExtensionDescriptor;
import com.genecore.api.ExtensionMode;
import com.genecore.api.ExtensionOverrides;
import com.genecore.api.ExtensionReplacementPolicy;
import com.genecore.api.ExtensionState;
import com.genecore.api.GeneCoreApi;
import com.genecore.api.GeneEffectContribution;
import com.genecore.api.GenePatch;
import com.genecore.api.GeneSpec;
import com.genecore.api.InheritanceRuleSpec;
import com.genecore.api.MachineSpec;
import com.genecore.api.MechanicPoint;
import com.genecore.api.MechanicResult;
import com.genecore.api.ProcessingRecipeSpec;
import com.genecore.api.SpeciesAdapterSpec;
import com.genecore.api.SpeciesSpec;
import com.genecore.api.TextureTarget;
import com.genecore.api.ValidationResult;
import com.genecore.extension.ExtensionHooks;
import com.genecore.extension.ExtensionPlatform;
import com.genecore.extension.OverrideRegistry;
import com.genecore.foundation.ability.AbilityExecutionRegistry;
import com.genecore.foundation.ability.AbilityExecutionResult;
import com.genecore.foundation.ability.SpeciesAbilityAdapterRegistry;
import com.genecore.foundation.ability.SpeciesAbilityAdapterSpec;
import com.genecore.foundation.adaptation.SpeciesAdapterRegistry;
import com.genecore.foundation.expression.ExpressionCache;
import com.genecore.foundation.expression.ExpressionInput;
import com.genecore.foundation.expression.ExpressionService;
import com.genecore.foundation.extension.ContributionRegistry;
import com.genecore.foundation.extension.ExtensionRegistry;
import com.genecore.foundation.gene.GeneAllele;
import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.gene.GeneRegistry;
import com.genecore.foundation.gene.Genome;
import com.genecore.foundation.phenotype.AbilityRegistry;
import com.genecore.foundation.phenotype.AppearanceAdapterRegistry;
import com.genecore.foundation.phenotype.AppearanceTraitRegistry;
import com.genecore.foundation.phenotype.AppearanceTraitSpec;
import com.genecore.foundation.phenotype.PhenotypeCache;
import com.genecore.foundation.phenotype.PhenotypeResolver;
import com.genecore.foundation.phenotype.SpeciesAppearanceAdapterSpec;
import com.genecore.foundation.phenotype.AppearanceLayerSpec;
import com.google.gson.JsonObject;

/**
 * Stage 04 pure-Java checks: unified contribution ledger, lifecycle states, dependency policy,
 * texture/description/ability/gene contribution reversibility, uninstall/re-register cleanup,
 * gene cache invalidation, resource cleanup across registries, rollback and concurrency.
 */
public final class GeneCoreStage04LifecycleLogicTest {
    private static int checks = 0;

    public static void main(String[] args) throws Exception {
        reset();
        contributionLedgerMetadataAndManualToggle();
        extensionDisableEnableUninstallAndReregister();
        textureAndDescriptionCandidateLifecycle();
        abilityExecutorOverrideLifecycle();
        dependencyLifecycleAndCycleValidation();
        geneLayersReversibleAndCacheInvalidation();
        resourceLifecycleAcrossRegistries();
        rollbackFailedCommitLeavesNoContribution();
        concurrentRegistrationAndDuplicateOperations();
        reviewNestedSpeciesAdapterLifecycle();
        reviewStructuredOverridePriorityParameter();
        reviewGeneDisableLayersAndEnableLedger();
        reviewSingleContributionUninstallPhysicalCleanup();
        reviewRejectOnlyActiveDependents();
        reviewInPlaceReplacementLedgerConsistency();
        reviewExtendCapabilitiesDeltaAndFallbackProtection();
        reviewRepeatedGeneUpdateSemantics();
        reviewAddonLifecycleAndMetadataCleanup();
        reviewRollbackMixedResourcesCleanup();
        reviewConcurrentPurgeRegisterAndAddonRegistration();
        reset();
        System.out.println("Stage 04 Extension Lifecycle Logic: " + checks + " checks passed");
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Stage 04 check failed: " + message);
        }
    }

    private static void reset() {
        ExtensionPlatform.getInstance().resetForTesting();
        PhenotypeResolver.clearCache();
        ExpressionCache.shared().clear();
        PhenotypeCache.shared().clear();
    }

    private static AddonDescriptor addon(String id) {
        return AddonDescriptor.builder(id, "1.0.0").name(id + " Addon").authors("Test").build();
    }

    private static ExtensionDescriptor ext(String id, String owner, String target, int priority) {
        return ExtensionDescriptor.builder(id, owner, "1.0.0").targetSystem(target).priority(priority).build();
    }

    private static boolean hasDiagnostic(String code) {
        return GeneCoreApi.extensionDiagnostics().stream().anyMatch(d -> d.code().equals(code));
    }

    private static void contributionLedgerMetadataAndManualToggle() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        ExtensionDescriptor a = ext("ledger:a", "ledgera", "mechanic", 20);
        ExtensionDescriptor b = ext("ledger:b", "ledgerb", "mechanic", 20);
        AtomicInteger aCalls = new AtomicInteger();
        check(ext.control(a, MechanicPoint.MUTATION_RESULT, ExtensionMode.REPLACE, ctx -> {
            aCalls.incrementAndGet();
            return MechanicResult.replace("a");
        }), "ledger A control registered");
        check(ext.control(b, MechanicPoint.MUTATION_RESULT, ExtensionMode.REPLACE,
                ctx -> MechanicResult.replace("b")), "ledger B control registered");

        List<ContributionRegistry.Contribution> rows = GeneCoreApi.extensionContributions("ledger:a");
        check(rows.size() == 1, "one ledger row recorded for extension A");
        ContributionRegistry.Contribution row = rows.get(0);
        check("ledgera".equals(row.ownerModId()) && "ledger:a".equals(row.extensionId()),
                "ledger row records owner and extension source");
        check("mechanic".equals(row.targetSystem()) && "mechanic_control".equals(row.contributionType()),
                "ledger row records target system and contribution type");
        check(row.priority() == 20 && row.registrationSequence() > 0, "ledger row records priority and sequence");
        check(row.enabledState() && row.replacementPolicy() == ExtensionReplacementPolicy.ALLOW,
                "ledger row records enabled state and replacement policy");
        check(row.contributionId().contains("ledger:a"), "contribution id carries extension identity");

        List<ContributionRegistry.ContributionConflict> conflicts = GeneCoreApi.contributionConflicts();
        check(conflicts.stream().anyMatch(c -> "mechanic_control".equals(c.contributionType())
                && MechanicPoint.MUTATION_RESULT.id().equals(c.targetId())), "equal-priority competing contributions diagnosed");

        String cid = row.contributionId();
        check(GeneCoreApi.setContributionEnabled(cid, false), "manual contribution disable succeeds");
        check(!GeneCoreApi.extensionContribution(cid).enabledState(), "manual disable reflected in ledger state");
        check("b".equals(ExtensionHooks.mechanic(MechanicPoint.MUTATION_RESULT, "t", Map.of(), "base").value()),
                "manually disabled contribution no longer executes");
        check(GeneCoreApi.setContributionEnabled(cid, true), "manual contribution re-enable succeeds");
        check("a".equals(ExtensionHooks.mechanic(MechanicPoint.MUTATION_RESULT, "t", Map.of(), "base").value()),
                "re-enabled contribution executes again (deterministic id tie)");
        check(GeneCoreApi.contributionConflicts().stream().anyMatch(c -> MechanicPoint.MUTATION_RESULT.id().equals(c.targetId())),
                "re-enabled equal priority conflict is visible again");
        check(GeneCoreApi.extensionContributions().size() == 2, "ledger reports exactly two contributions");
    }

    private static void extensionDisableEnableUninstallAndReregister() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        ExtensionDescriptor d = ext("life:mech", "life", "mechanic", 15);
        check(ext.control(d, MechanicPoint.MUTATION_RESULT, ExtensionMode.REPLACE,
                ctx -> MechanicResult.replace("on")), "lifecycle hook registered");
        String firstContribution = GeneCoreApi.extensionContributions("life:mech").get(0).contributionId();
        check("on".equals(ExtensionHooks.mechanic(MechanicPoint.MUTATION_RESULT, "t", Map.of(), "base").value()),
                "hook executes while active");

        ExtensionRegistry.DependencyChangeResult off = GeneCoreApi.changeExtensionEnabled("life:mech", false,
                ExtensionRegistry.DependencyPolicy.CASCADE);
        check(off.success(), "disable succeeds");
        check(ExtensionRegistry.stateOf("life:mech") == ExtensionState.DISABLED, "state DISABLED");
        check(!GeneCoreApi.extensionContribution(firstContribution).enabledState(), "contribution inactive while owner disabled");
        check("base".equals(ExtensionHooks.mechanic(MechanicPoint.MUTATION_RESULT, "t", Map.of(), "base").value()),
                "disabled extension hook does not execute");

        ExtensionRegistry.DependencyChangeResult on = GeneCoreApi.changeExtensionEnabled("life:mech", true,
                ExtensionRegistry.DependencyPolicy.CASCADE);
        check(on.success() && ExtensionRegistry.stateOf("life:mech") == ExtensionState.ACTIVE,
                "re-enable restores ACTIVE state");
        check("on".equals(ExtensionHooks.mechanic(MechanicPoint.MUTATION_RESULT, "t", Map.of(), "base").value()),
                "re-enabled hook executes again");
        check(GeneCoreApi.extensionContribution(firstContribution).enabledState(),
                "contribution active again after re-enable");

        check(GeneCoreApi.uninstallExtension("life:mech", false), "uninstall succeeds");
        check(ExtensionRegistry.stateOf("life:mech") == ExtensionState.DISCOVERED, "uninstalled extension is gone");
        check(GeneCoreApi.extensionContributions("life:mech").isEmpty(), "uninstall purges ledger rows");
        check(GeneCoreApi.extensionContribution(firstContribution) == null, "old contribution id no longer resolves");
        check("base".equals(ExtensionHooks.mechanic(MechanicPoint.MUTATION_RESULT, "t", Map.of(), "base").value()),
                "uninstalled hook does not execute");
        check(OverrideRegistry.entries(MechanicPoint.MUTATION_RESULT).stream()
                .noneMatch(e -> "life:mech".equals(e.extensionId())), "uninstall physically removes mechanic entry");

        // Re-register the exact same extension id: the new registration must start fresh.
        ExtensionDescriptor fresh = ext("life:mech", "life", "mechanic", 15);
        check(ext.control(fresh, MechanicPoint.MUTATION_RESULT, ExtensionMode.REPLACE,
                ctx -> MechanicResult.replace("fresh")), "same id re-registration succeeds");
        check("fresh".equals(ExtensionHooks.mechanic(MechanicPoint.MUTATION_RESULT, "t", Map.of(), "base").value()),
                "new registration executes new contribution, not old hook");
        List<ContributionRegistry.Contribution> freshRows = GeneCoreApi.extensionContributions("life:mech");
        check(freshRows.size() == 1 && !freshRows.get(0).contributionId().equals(firstContribution),
                "re-registration creates a brand-new contribution id");
        check(OverrideRegistry.entries(MechanicPoint.MUTATION_RESULT).stream()
                .filter(e -> "life:mech".equals(e.extensionId())).count() == 1,
                "old mechanic entry did not resurrect alongside new entry");
        check(GeneCoreApi.uninstallExtension("life:mech", false), "fresh registration uninstalls cleanly");
        check(GeneCoreApi.extensionContributions("life:mech").isEmpty(), "fresh uninstall purges its ledger row");
    }

    private static void textureAndDescriptionCandidateLifecycle() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        ExtensionDescriptor high = ext("tex:high", "texhigh", "texture", 30);
        ExtensionDescriptor low = ext("tex:low", "texlow", "texture", 10);
        String key = "genecore:textures/gui/stage04_life.png";
        String highTex = "texhigh:textures/gui/stage04_life.png";
        String lowTex = "texlow:textures/gui/stage04_life.png";
        check(ext.texture(high, TextureTarget.GUI, key, highTex, 30), "high structured texture registered");
        check(ext.texture(low, TextureTarget.GUI, key, lowTex, 10), "low structured texture registered");
        check(highTex.equals(OverrideRegistry.resolveTexture(TextureTarget.GUI, key, "fallback")),
                "highest-priority active texture candidate wins");
        check(GeneCoreApi.extensionContributions("tex:high").size() == 1
                && GeneCoreApi.extensionContributions("tex:low").size() == 1,
                "both texture candidates are recorded in ledger");
        check(GeneCoreApi.setExtensionEnabled("tex:high", false), "disable high texture extension");
        check(lowTex.equals(OverrideRegistry.resolveTexture(TextureTarget.GUI, key, "fallback")),
                "disabling winner promotes next priority valid candidate");
        check(GeneCoreApi.setExtensionEnabled("tex:high", true), "re-enable high texture extension");
        check(highTex.equals(OverrideRegistry.resolveTexture(TextureTarget.GUI, key, "fallback")),
                "re-enabled high candidate retakes priority");
        check(GeneCoreApi.uninstallExtension("tex:high", false), "uninstall high texture extension");
        check(lowTex.equals(OverrideRegistry.resolveTexture(TextureTarget.GUI, key, "fallback")),
                "uninstalling winner leaves lower contribution intact");

        ExtensionDescriptor highDesc = ext("desc:high", "deschigh", "description", 30);
        ExtensionDescriptor lowDesc = ext("desc:low", "desclow", "description", 10);
        String descKey = "tooltip.stage04.life";
        check(ext.description(highDesc, descKey, "High text", 30), "high structured description registered");
        check(ext.description(lowDesc, descKey, "Low text", 10), "low structured description registered");
        check("High text".equals(OverrideRegistry.resolveDescription(descKey)), "high description wins");
        check(GeneCoreApi.setExtensionEnabled("desc:high", false), "disable high description extension");
        check("Low text".equals(OverrideRegistry.resolveDescription(descKey)),
                "disabled description winner restores next valid candidate");
        check(GeneCoreApi.setExtensionEnabled("desc:high", true), "enable high description extension");
        check("High text".equals(OverrideRegistry.resolveDescription(descKey)), "high description restored");
        check(GeneCoreApi.uninstallExtension("desc:low", false), "uninstall lower description extension");
        check("High text".equals(OverrideRegistry.resolveDescription(descKey)), "unrelated description winner remains");
        check(GeneCoreApi.uninstallExtension("desc:high", false), "uninstall remaining description extension");
        check(OverrideRegistry.resolveDescription(descKey) == null, "no active description returns null");
        check(GeneCoreApi.extensionContributions("tex:high").isEmpty()
                && GeneCoreApi.extensionContributions("desc:high").isEmpty(),
                "texture/description uninstall purges ledger rows");
    }

    private static void abilityExecutorOverrideLifecycle() {
        reset();
        ExtensionPlatform platform = ExtensionPlatform.getInstance();
        AtomicInteger customExecutions = new AtomicInteger();
        check(GeneCoreApi.registerAddon(addon("ovaddon"), ctx -> {
            ExtensionDescriptor d = ext("ovaddon:ability", "ovaddon", "ability", 80);
            check(ctx.extensions().declare(d), "ability descriptor staged");
            ctx.abilityExecutors().replace("luminous_night_glow", "ovaddon:override_exec", 80,
                    context -> {
                        customExecutions.incrementAndGet();
                        return AbilityExecutionResult.success("custom");
                    });
            check(ctx.registerAbilityExecutor("ovaddon:extra_exec",
                    context -> AbilityExecutionResult.success("extra")), "addon executor staged");
        }), "ability override addon queued");
        platform.freeze();
        check(GeneCoreApi.diagnostics().stream().noneMatch(d -> d.isError()),
                "ability addon commits cleanly: " + GeneCoreApi.diagnostics());
        AbilityRegistry.get("luminous_night_glow");
        AbilityExecutionRegistry.ResolvedExecutor override = AbilityExecutionRegistry.resolveExecutor(
                "luminous_night_glow", AbilityRegistry.get("luminous_night_glow"));
        check(override.kind() == AbilityExecutionRegistry.ResolutionKind.OVERRIDE
                && "ovaddon:override_exec".equals(override.executorId()), "override binding resolves to custom executor");
        check(AbilityExecutionRegistry.contains("ovaddon:extra_exec"), "extra executor registered");
        List<ContributionRegistry.Contribution> rows = GeneCoreApi.extensionContributions("ovaddon:ability");
        check(rows.size() >= 2, "ability executor and binding contributions recorded");

        check(GeneCoreApi.setExtensionEnabled("ovaddon:ability", false), "disable ability extension");
        AbilityExecutionRegistry.ResolvedExecutor fallback = AbilityExecutionRegistry.resolveExecutor(
                "luminous_night_glow", AbilityRegistry.get("luminous_night_glow"));
        check(fallback.kind() == AbilityExecutionRegistry.ResolutionKind.DEFAULT,
                "disabled override restores default executor");
        check(fallback.available() && AbilityExecutionRegistry.contains("genecore:luminous_night_glow"),
                "default executor remains available");
        check(!AbilityExecutionRegistry.contains("ovaddon:extra_exec"), "disabled extension executor hidden");
        check(GeneCoreApi.setExtensionEnabled("ovaddon:ability", true), "re-enable ability extension");
        check(AbilityExecutionRegistry.resolveExecutor("luminous_night_glow",
                AbilityRegistry.get("luminous_night_glow")).kind() == AbilityExecutionRegistry.ResolutionKind.OVERRIDE,
                "re-enabled ability override active again");
        check(AbilityExecutionRegistry.contains("ovaddon:extra_exec"), "re-enabled extension executor visible");

        check(GeneCoreApi.uninstallExtension("ovaddon:ability", false), "uninstall ability extension");
        check(AbilityExecutionRegistry.resolveExecutor("luminous_night_glow",
                AbilityRegistry.get("luminous_night_glow")).kind() == AbilityExecutionRegistry.ResolutionKind.DEFAULT,
                "uninstall restores default executor");
        check(!AbilityExecutionRegistry.contains("ovaddon:extra_exec"), "uninstall cleans extension executor");
        check(GeneCoreApi.extensionContributions("ovaddon:ability").isEmpty(), "uninstall purges ability contributions");
        check(customExecutions.get() == 0, "override was not spuriously executed");
    }

    private static void dependencyLifecycleAndCycleValidation() {
        reset();
        ExtensionDescriptor a = ext("dep:a", "depa", "lifecycle", 10);
        ExtensionDescriptor b = ExtensionDescriptor.builder("dep:b", "depb", "1.0.0")
                .targetSystem("lifecycle").priority(10).dependsOn("dep:a", "1.0.0").build();
        ExtensionDescriptor c = ExtensionDescriptor.builder("dep:c", "depc", "1.0.0")
                .targetSystem("lifecycle").priority(10).dependsOn("dep:b", "1.0.0").build();
        ExtensionDescriptor d = ext("dep:d", "depd", "lifecycle", 10);
        check(ExtensionRegistry.registerAll(List.of(c, b, a, d)), "dependency graph registers in batch");

        ExtensionRegistry.DependencyChangeResult rejected = ExtensionRegistry.setEnabled("dep:a", false,
                ExtensionRegistry.DependencyPolicy.REJECT);
        check(!rejected.success() && "EXTENSION_DEPENDENTS_ACTIVE".equals(rejected.code()),
                "strict disable rejects with dependents code");
        check(rejected.affected().contains("dep:b") && rejected.affected().contains("dep:c"),
                "strict rejection returns transitive dependent list");
        check(ExtensionRegistry.stateOf("dep:a") == ExtensionState.ACTIVE
                && ExtensionRegistry.stateOf("dep:b") == ExtensionState.ACTIVE
                && ExtensionRegistry.stateOf("dep:c") == ExtensionState.ACTIVE,
                "rejected disable leaves all states untouched");

        ExtensionRegistry.DependencyChangeResult cascaded = ExtensionRegistry.setEnabled("dep:a", false,
                ExtensionRegistry.DependencyPolicy.CASCADE);
        check(cascaded.success(), "cascade disable succeeds");
        check(ExtensionRegistry.stateOf("dep:a") == ExtensionState.DISABLED
                && ExtensionRegistry.stateOf("dep:b") == ExtensionState.DISABLED
                && ExtensionRegistry.stateOf("dep:c") == ExtensionState.DISABLED,
                "cascade leaves no dependent ACTIVE");
        check(ExtensionRegistry.stateOf("dep:d") == ExtensionState.ACTIVE, "unrelated extension unaffected");
        check(cascaded.affected().indexOf("dep:c") < cascaded.affected().indexOf("dep:b"),
                "dependents disabled from farthest downstream first");
        check(hasDiagnostic("EXTENSION_CASCADE_DISABLED"), "cascade transition diagnostic recorded");

        // No dependent may be enabled directly while its mandatory dependency is inactive.
        ExtensionRegistry.DependencyChangeResult direct = ExtensionRegistry.setEnabled("dep:c", true,
                ExtensionRegistry.DependencyPolicy.CASCADE);
        check(direct.success(), "re-enabling dependent restores required topological chain");
        check(ExtensionRegistry.stateOf("dep:a") == ExtensionState.ACTIVE
                && ExtensionRegistry.stateOf("dep:b") == ExtensionState.ACTIVE
                && ExtensionRegistry.stateOf("dep:c") == ExtensionState.ACTIVE,
                "topological dependency chain restored to ACTIVE");
        check(direct.affected().indexOf("dep:a") < direct.affected().indexOf("dep:b")
                && direct.affected().indexOf("dep:b") < direct.affected().indexOf("dep:c"),
                "enable affected list is topological dependencies first");

        ExtensionRegistry.setEnabled("dep:a", false, ExtensionRegistry.DependencyPolicy.CASCADE);
        ExtensionRegistry.DependencyChangeResult restored = ExtensionRegistry.setEnabled("dep:a", true,
                ExtensionRegistry.DependencyPolicy.CASCADE);
        check(restored.success(), "re-enable root succeeds");
        check(restored.affected().indexOf("dep:a") < restored.affected().indexOf("dep:b")
                && restored.affected().indexOf("dep:b") < restored.affected().indexOf("dep:c"),
                "cascade-disabled dependents restored in topological order");

        ExtensionDescriptor wrongVersion = ExtensionDescriptor.builder("dep:wrong", "depw", "1.0.0")
                .dependsOn("dep:a", "2.0.0").build();
        check(!ExtensionRegistry.register(wrongVersion), "dependency version mismatch rejected");
        check(hasDiagnostic("EXTENSION_DEPENDENCY_VERSION"), "dependency version failure diagnostic");

        check(!ExtensionRegistry.uninstall("dep:a"), "strict uninstall rejects extension with dependents");
        check(ExtensionRegistry.isRegistered("dep:a") && ExtensionRegistry.isRegistered("dep:b"),
                "strict uninstall leaves dependency graph intact");
        check(hasDiagnostic("EXTENSION_UNINSTALL_BLOCKED"), "uninstall rejection diagnostic");
        check(ExtensionRegistry.uninstallCascade("dep:a"), "cascade uninstall succeeds");
        check(!ExtensionRegistry.isRegistered("dep:a") && !ExtensionRegistry.isRegistered("dep:b")
                && !ExtensionRegistry.isRegistered("dep:c"), "cascade uninstall removes dependents and target");
        check(ExtensionRegistry.isRegistered("dep:d"), "cascade uninstall keeps unrelated extension");

        // Cycle and markActive guard.
        reset();
        ExtensionDescriptor x = ExtensionDescriptor.builder("cyc:x", "cycx", "1.0.0").dependsOn("cyc:y").build();
        ExtensionDescriptor y = ExtensionDescriptor.builder("cyc:y", "cycy", "1.0.0").dependsOn("cyc:x").build();
        check(!ExtensionRegistry.registerAll(List.of(x, y)), "dependency cycle rejected");
        check(hasDiagnostic("EXTENSION_DEPENDENCY_CYCLE"), "cycle diagnostic recorded");
        check(!ExtensionRegistry.isRegistered("cyc:x") && !ExtensionRegistry.isRegistered("cyc:y"),
                "rejected cycle batch not stored");

        ExtensionDescriptor base = ext("mark:base", "markbase", "lifecycle", 1);
        check(ExtensionRegistry.register(base), "mark test base registered");
        ExtensionDescriptor off = ExtensionDescriptor.builder("mark:off", "markoff", "1.0.0")
                .targetSystem("lifecycle").enabled(false).dependsOn("mark:base", "1.0.0").build();
        check(ExtensionRegistry.register(off), "disabled dependent registered");
        check(!ExtensionRegistry.markActive("mark:off"), "markActive cannot bypass disabled/validation guard");
        check(ExtensionRegistry.stateOf("mark:off") == ExtensionState.DISABLED,
                "markActive rejection leaves state non-ACTIVE");
        check(hasDiagnostic("EXTENSION_ACTIVATION_REJECTED"), "markActive rejection diagnostic");
        check(ExtensionRegistry.setEnabled("mark:off", true), "dependency-aware enable succeeds");
        check(ExtensionRegistry.stateOf("mark:base") == ExtensionState.ACTIVE
                && ExtensionRegistry.stateOf("mark:off") == ExtensionState.ACTIVE,
                "enable activates dependency and dependent in order");
    }

    private static void geneLayersReversibleAndCacheInvalidation() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        ExtensionDescriptor patchA = ext("genepatch:a", "genepatcha", "gene", 20);
        ExtensionDescriptor patchB = ext("genepatch:b", "genepatchb", "gene", 10);
        check(ext.patchGene(patchA, GenePatch.builder("cow_hide")
                .addEffect("attribute", "armor", 0.20f, "patch A")
                .addAppearanceTrait("armor").build()), "addon A patch applied");
        check(ext.patchGene(patchB, GenePatch.builder("cow_hide")
                .addEffect("attribute", "stage04_bonus", 0.30f, "patch B").build()),
                "addon B patch applied");
        GeneDefinition both = GeneRegistry.get("cow_hide");
        check(hasEffect(both, "armor") && hasEffect(both, "stage04_bonus"),
                "both addon patches combine on one gene");
        check(GeneCoreApi.extensionContributions("genepatch:a").size() == 1
                && GeneCoreApi.extensionContributions("genepatch:b").size() == 1,
                "gene patches recorded in ledger");

        check(GeneCoreApi.setExtensionEnabled("genepatch:a", false), "disable patch A");
        GeneDefinition onlyB = GeneRegistry.get("cow_hide");
        check(!hasEffect(onlyB, "armor") && hasEffect(onlyB, "stage04_bonus"),
                "disabling patch A removes only its contribution, patch B remains");
        check(!onlyB.appearanceTraits().contains("armor"), "patch A appearance trait removed with it");
        check(GeneCoreApi.setExtensionEnabled("genepatch:a", true), "re-enable patch A");
        check(hasEffect(GeneRegistry.get("cow_hide"), "armor")
                && hasEffect(GeneRegistry.get("cow_hide"), "stage04_bonus"), "patch A restored with B intact");
        check(GeneCoreApi.setExtensionEnabled("genepatch:b", false), "disable patch B");
        GeneDefinition onlyA = GeneRegistry.get("cow_hide");
        check(hasEffect(onlyA, "armor") && !hasEffect(onlyA, "stage04_bonus"),
                "disabling patch B keeps patch A contribution");
        check(GeneCoreApi.setExtensionEnabled("genepatch:b", true), "re-enable patch B");

        // Replacement + independent patch, then disable each separately.
        reset();
        ExtensionOverrides ext2 = GeneCoreApi.extensions();
        ExtensionDescriptor replace = ext("generep:glow", "generep", "gene", 30);
        ExtensionDescriptor patch = ext("generep:patch", "genepatch2", "gene", 20);
        check(ext2.replaceGene(replace, GeneSpec.builder("glow", "physical")
                .sourceSpecies("genecore:engineered")
                .effect("attribute", "replacement_stat", 0.5f, "replace").build()),
                "replacement layer applied");
        check(ext2.patchGene(patch, GenePatch.builder("glow")
                .addEffect("attribute", "armor", 0.25f, "on top").build()),
                "patch layer applied on replacement");
        GeneDefinition combined = GeneRegistry.get("glow");
        check(hasEffect(combined, "replacement_stat") && hasEffect(combined, "armor"),
                "replacement and patch layers combine");
        check(GeneCoreApi.setExtensionEnabled("generep:glow", false), "disable replacement");
        GeneDefinition basePlusPatch = GeneRegistry.get("glow");
        check(!hasEffect(basePlusPatch, "replacement_stat") && hasEffect(basePlusPatch, "armor"),
                "disabling replacement restores baseline but keeps other addon patch");
        check(GeneCoreApi.setExtensionEnabled("generep:patch", false), "disable remaining patch");
        GeneDefinition baseline = GeneRegistry.get("glow");
        check(!hasEffect(baseline, "replacement_stat") && !hasEffect(baseline, "armor"),
                "disabling all layers restores pristine baseline");

        // Disable layer + enableGene cache/version behavior.
        reset();
        ExtensionOverrides ext3 = GeneCoreApi.extensions();
        ExtensionDescriptor disable = ext("genedis:swift", "genedis", "gene", 10);
        check(ext3.disableGene(disable, "swift"), "gene disable layer applied");
        check(GeneRegistry.get("swift") == null && GeneRegistry.isDisabled("swift"), "disabled gene hidden");
        check(GeneCoreApi.setExtensionEnabled("genedis:swift", false), "disable gene-disable extension");
        check(GeneRegistry.get("swift") != null && !GeneRegistry.isDisabled("swift"),
                "disabling disable-layer extension removes only its layer and unhides gene");
        check(GeneCoreApi.setExtensionEnabled("genedis:swift", true), "re-enable gene-disable extension");
        check(GeneRegistry.get("swift") == null && GeneRegistry.isDisabled("swift"),
                "re-enabled disable layer hides gene again");
        ExpressionInput input = ExpressionInput.of("minecraft:cow",
                new Genome(List.of(new GeneAllele("swift", false))), "adult", 1.0f);
        check(!ExpressionService.evaluate(input).activeGenes().contains("swift"),
                "disabled gene not expressed");
        PhenotypeResolver.resolve(input, ExpressionService.evaluate(input));
        check(PhenotypeCache.shared().size() > 0 || ExpressionCache.shared().size() > 0,
                "cache populated before enableGene");
        long versionBefore = GeneRegistry.version();
        check(GeneRegistry.enableGene("swift"), "enableGene succeeds");
        check(GeneRegistry.version() > versionBefore, "enableGene bumps registry version");
        check(ExpressionCache.shared().size() == 0 && PhenotypeCache.shared().size() == 0,
                "enableGene clears expression and phenotype caches");
        check(GeneRegistry.get("swift") != null && !GeneRegistry.isDisabled("swift"), "enabled gene visible");
        check(ExpressionService.evaluate(input).activeGenes().contains("swift"),
                "enabled gene expressed again");
    }

    private static boolean hasEffect(GeneDefinition definition, String target) {
        return definition != null && definition.effects().stream().anyMatch(e -> target.equals(e.target()));
    }

    private static void resourceLifecycleAcrossRegistries() {
        reset();
        ExtensionPlatform platform = ExtensionPlatform.getInstance();
        final ExtensionDescriptor[] speciesAdapterDesc = new ExtensionDescriptor[1];
        check(GeneCoreApi.registerAddon(addon("resaddon"), ctx -> {
            check(ctx.registerGene(GeneSpec.builder("resaddon:test_gene", "physical")
                    .sourceSpecies("minecraft:wolf")
                    .effect("attribute", "movement_speed", 0.25f, "res").build()), "res gene staged");
            check(ctx.registerSpecies(SpeciesSpec.builder("resaddon:test_species", "resaddon:test_species")
                    .defaultGene("glow").build()), "res species staged");
            check(ctx.registerBehavior(new BehaviorSpec("resaddon:behavior", "res behavior", "desc",
                    Set.of(), Set.of(), context -> { })), "res behavior staged");
            check(ctx.registerInheritanceRule(new InheritanceRuleSpec("resaddon:rule", "",
                    Set.of("resaddon:test_species"), Set.of("glow"), "default", 0.2f, "")),
                    "res inheritance rule staged");
            check(ctx.registerMachine(new MachineSpec("resaddon:machine", "res machine", "resaddon",
                    1000, 100, 0, 1, 1, "", Set.of("resaddon:recipe"))), "res machine staged");
            check(ctx.registerProcessingRecipe(new ProcessingRecipeSpec("resaddon:recipe", "resaddon:machine",
                    Map.of("minecraft:carrot", 1), Map.of("resaddon:product", 1), 0, 1, "", "resaddon")),
                    "res recipe staged");
            check(ctx.registerConfig(ConfigSchemaSpec.builder("resaddon:config", 1)
                    .bool("toggle", true, "toggle", false).build()), "res config staged");
            check(ctx.registerDataType(new ExtensionDataType<String>() {
                @Override public String id() { return "resaddon:note"; }
                @Override public int currentVersion() { return 1; }
                @Override public ValidationResult validate(String value) {
                    return value == null || value.isBlank() ? ValidationResult.fail("EMPTY", "blank") : ValidationResult.OK;
                }
                @Override public JsonObject encode(String value) {
                    JsonObject json = new JsonObject();
                    json.addProperty("text", value);
                    return json;
                }
                @Override public String decode(JsonObject payload) {
                    return payload.get("text").getAsString();
                }
            }), "res data type staged");
            check(ctx.registerAppearanceTrait(AppearanceTraitSpec.builder("resaddon:trait")
                    .priority(10).flag("glow").build()), "res appearance trait staged");
            check(ctx.registerSpeciesAppearanceAdapter(new SpeciesAppearanceAdapterSpec("resaddon:app_species",
                    1, Set.of(AppearanceLayerSpec.CAP_TINT), 0xFF112233, 0xFF445566, 0xFF778899, List.of())),
                    "res appearance adapter staged");
            check(ctx.registerAbilityExecutor("resaddon:ability_exec",
                    context -> AbilityExecutionResult.success("ok")), "res ability executor staged");
            ExtensionDescriptor adapterDesc = ext("resaddon:species_adapter", "resaddon", "species", 20);
            speciesAdapterDesc[0] = adapterDesc;
            check(ctx.registerSpeciesAdapter(adapterDesc, SpeciesAdapterSpec.builder("resaddon:adapter_entity")
                    .capability(SpeciesAdapterSpec.CAP_BREEDING).build()), "res species adapter staged");
        }), "resource addon queued");
        platform.freeze();
        check(GeneCoreApi.diagnostics().stream().noneMatch(d -> d.isError()),
                "resource addon commits cleanly: " + GeneCoreApi.diagnostics());

        check(GeneRegistry.get("resaddon:test_gene") != null, "res gene visible");
        check(platform.registries().hasSpecies("resaddon:test_species"), "res species visible");
        check(platform.registries().behavior("resaddon:behavior").isPresent(), "res behavior visible");
        check(platform.registries().inheritanceRule("resaddon:rule").isPresent(), "res inheritance rule visible");
        check(platform.registries().machine("resaddon:machine").isPresent(), "res machine visible");
        check(platform.registries().recipe("resaddon:recipe").isPresent(), "res recipe visible");
        check(GeneCoreApi.config().find("resaddon:config.toggle").isPresent(), "res config visible");
        check(!GeneCoreApi.data().put("resaddon:note", "k", "v").failed()
                && GeneCoreApi.data().get("resaddon:note", "k").isPresent(), "res data type usable");
        check(AppearanceTraitRegistry.get("resaddon:trait") != null, "res appearance trait visible");
        check(AppearanceAdapterRegistry.isRegistered("resaddon:app_species"), "res appearance adapter visible");
        check(AbilityExecutionRegistry.contains("resaddon:ability_exec"), "res ability executor visible");
        check(SpeciesAdapterRegistry.isSupported("resaddon:adapter_entity"), "res species adapter visible");

        String geneExt = contributionExtension("resaddon", "gene_definition");
        check(GeneCoreApi.setExtensionEnabled(geneExt, false), "disable res gene extension");
        check(GeneRegistry.get("resaddon:test_gene") == null, "disabled gene contribution hidden");
        check(GeneCoreApi.setExtensionEnabled(geneExt, true), "enable res gene extension");
        check(GeneRegistry.get("resaddon:test_gene") != null, "re-enabled gene contribution visible");

        String speciesExt = contributionExtension("resaddon", "species_definition");
        check(GeneCoreApi.setExtensionEnabled(speciesExt, false), "disable res species extension");
        check(!platform.registries().hasSpecies("resaddon:test_species"), "disabled species contribution hidden");
        check(GeneCoreApi.setExtensionEnabled(speciesExt, true), "enable res species extension");
        check(platform.registries().hasSpecies("resaddon:test_species"), "re-enabled species visible");

        String behaviorExt = contributionExtension("resaddon", "behavior_definition");
        check(GeneCoreApi.setExtensionEnabled(behaviorExt, false), "disable res behavior extension");
        check(platform.registries().behavior("resaddon:behavior").isEmpty(), "disabled behavior hidden");
        check(GeneCoreApi.setExtensionEnabled(behaviorExt, true), "enable res behavior extension");
        check(platform.registries().behavior("resaddon:behavior").isPresent(), "re-enabled behavior visible");

        String inheritanceExt = contributionExtension("resaddon", "inheritance_rule");
        check(GeneCoreApi.setExtensionEnabled(inheritanceExt, false), "disable res inheritance extension");
        check(platform.registries().inheritanceRule("resaddon:rule").isEmpty(), "disabled inheritance rule hidden");
        check(GeneCoreApi.setExtensionEnabled(inheritanceExt, true), "enable res inheritance extension");
        check(platform.registries().inheritanceRule("resaddon:rule").isPresent(), "re-enabled inheritance rule visible");

        String machineExt = contributionExtension("resaddon", "machine_definition");
        check(GeneCoreApi.setExtensionEnabled(machineExt, false), "disable res machine extension");
        check(platform.registries().machine("resaddon:machine").isEmpty(), "disabled machine hidden");
        check(GeneCoreApi.setExtensionEnabled(machineExt, true), "enable res machine extension");
        check(platform.registries().machine("resaddon:machine").isPresent(), "re-enabled machine visible");

        String recipeExt = contributionExtension("resaddon", "processing_recipe");
        check(GeneCoreApi.setExtensionEnabled(recipeExt, false), "disable res recipe extension");
        check(platform.registries().recipe("resaddon:recipe").isEmpty(), "disabled recipe hidden");
        check(GeneCoreApi.setExtensionEnabled(recipeExt, true), "enable res recipe extension");
        check(platform.registries().recipe("resaddon:recipe").isPresent(), "re-enabled recipe visible");

        String configExt = contributionExtension("resaddon", "config_schema");
        check(GeneCoreApi.setExtensionEnabled(configExt, false), "disable res config extension");
        check(GeneCoreApi.config().find("resaddon:config.toggle").isEmpty(), "disabled config hidden");
        check(GeneCoreApi.setExtensionEnabled(configExt, true), "enable res config extension");
        check(GeneCoreApi.config().find("resaddon:config.toggle").isPresent(), "re-enabled config visible");

        String dataExt = contributionExtension("resaddon", "data_type");
        check(GeneCoreApi.setExtensionEnabled(dataExt, false), "disable res data extension");
        check(GeneCoreApi.data().put("resaddon:note", "k2", "v2").failed(), "disabled data type rejects writes");
        check(GeneCoreApi.data().get("resaddon:note", "k").isEmpty(), "disabled data type hidden");
        check(GeneCoreApi.setExtensionEnabled(dataExt, true), "enable res data extension");
        check(GeneCoreApi.data().get("resaddon:note", "k").isPresent(), "re-enabled data type restores stored value");

        String appearanceExt = contributionExtension("resaddon", "appearance_trait");
        check(GeneCoreApi.setExtensionEnabled(appearanceExt, false), "disable res appearance extension");
        check(AppearanceTraitRegistry.get("resaddon:trait") == null, "disabled appearance trait hidden");
        check(!AppearanceAdapterRegistry.isRegistered("resaddon:app_species"), "disabled appearance adapter hidden");
        check(GeneCoreApi.setExtensionEnabled(appearanceExt, true), "enable res appearance extension");
        check(AppearanceTraitRegistry.get("resaddon:trait") != null, "re-enabled appearance trait visible");
        check(AppearanceAdapterRegistry.isRegistered("resaddon:app_species"), "re-enabled appearance adapter visible");

        String abilityExt = contributionExtension("resaddon", "ability_executor");
        check(GeneCoreApi.setExtensionEnabled(abilityExt, false), "disable res ability extension");
        check(!AbilityExecutionRegistry.contains("resaddon:ability_exec"), "disabled ability executor hidden");
        check(GeneCoreApi.setExtensionEnabled(abilityExt, true), "enable res ability extension");
        check(AbilityExecutionRegistry.contains("resaddon:ability_exec"), "re-enabled ability executor visible");

        ExtensionDescriptor adapterDesc = speciesAdapterDesc[0];
        check(GeneCoreApi.setExtensionEnabled(adapterDesc.extensionId(), false), "disable res species adapter");
        check(!SpeciesAdapterRegistry.isSupported("resaddon:adapter_entity"), "disabled species adapter hidden");
        check(GeneCoreApi.setExtensionEnabled(adapterDesc.extensionId(), true), "enable res species adapter");
        check(SpeciesAdapterRegistry.isSupported("resaddon:adapter_entity"), "re-enabled species adapter visible");

        // Full uninstall cleans actual entries and re-registering the same extension id does not revive them.
        check(GeneCoreApi.uninstallExtension(behaviorExt, false), "uninstall behavior extension");
        check(platform.registries().behavior("resaddon:behavior").isEmpty(), "uninstall removes behavior content");
        check(GeneCoreApi.extensionContributions(behaviorExt).isEmpty(), "uninstall purges behavior contribution");
        ExtensionDescriptor revived = ExtensionDescriptor.builder(behaviorExt, "resaddon", "1.0.0")
                .targetSystem("behavior").build();
        check(ExtensionRegistry.register(revived), "same behavior extension id re-registers");
        check(platform.registries().behavior("resaddon:behavior").isEmpty(),
                "re-registering same id does not resurrect old behavior content");
        check(GeneCoreApi.uninstallExtension(appearanceExt, false), "uninstall appearance extension");
        check(AppearanceTraitRegistry.get("resaddon:trait") == null
                && !AppearanceAdapterRegistry.isRegistered("resaddon:app_species"),
                "uninstall removes appearance trait and adapter");
        check(GeneCoreApi.uninstallExtension(dataExt, false), "uninstall data extension");
        check(platform.dataRuntime().dataTypes().keySet().stream().noneMatch(id -> id.equals("resaddon:note")),
                "uninstall removes data type");
        check(GeneCoreApi.uninstallExtension(speciesExt, false), "uninstall species extension");
        check(!platform.registries().hasSpecies("resaddon:test_species"), "uninstall removes species content");
        check(GeneCoreApi.uninstallExtension(geneExt, false), "uninstall gene extension");
        check(GeneRegistry.get("resaddon:test_gene") == null, "uninstall removes externally added gene");
    }

    private static String contributionExtension(String owner, String contributionType) {
        return GeneCoreApi.extensionContributions().stream()
                .filter(c -> owner.equals(c.ownerModId()) && contributionType.equals(c.contributionType()))
                .findFirst().orElseThrow().extensionId();
    }

    private static void rollbackFailedCommitLeavesNoContribution() {
        reset();
        ExtensionPlatform platform = ExtensionPlatform.getInstance();
        check(GeneCoreApi.registerAddon(addon("badcommit"), ctx -> {
            ExtensionDescriptor d = ext("badcommit:gene_ext", "badcommit", "gene", 20);
            check(ctx.extensions().declare(d), "badcommit descriptor staged");
            check(ctx.registerGene(GeneSpec.builder("badcommit:ghost", "physical")
                    .sourceSpecies("minecraft:wolf")
                    .effect("attribute", "movement_speed", 0.1f, "ghost").build()), "badcommit gene staged");
            check(ctx.extensions().patchGene(d, GenePatch.builder("nonexistent_ghost_gene")
                    .addEffect("attribute", "armor", 0.1f, "bad").build()), "badcommit invalid patch staged");
        }), "badcommit addon queued");
        check(GeneCoreApi.registerAddon(addon("goodcommit"), ctx -> {
            check(ctx.registerGene(GeneSpec.builder("goodcommit:real", "physical")
                    .sourceSpecies("minecraft:wolf")
                    .effect("attribute", "movement_speed", 0.2f, "real").build()), "goodcommit gene staged");
        }), "goodcommit addon queued");
        platform.freeze();

        AddonInfo bad = GeneCoreApi.content().addon("badcommit").orElseThrow();
        AddonInfo good = GeneCoreApi.content().addon("goodcommit").orElseThrow();
        check(bad.status() == AddonInfo.Status.REJECTED, "failing addon rejected by rollback transaction");
        check(good.status() == AddonInfo.Status.LOADED, "sibling addon commits after rolled-back round");
        check(GeneCoreApi.diagnostics().stream().anyMatch(d -> d.code().equals("OVERRIDE_COMMIT_EXCEPTION")),
                "commit exception diagnostic recorded");

        check(GeneRegistry.get("badcommit:ghost") == null, "failed commit partial gene removed");
        check(GeneRegistry.get("goodcommit:real") != null, "good addon gene committed");
        check(GeneRegistry.size() == 51, "gene registry contains baseline plus only good addon gene");
        check(ExtensionRegistry.status("badcommit:gene_ext") == null, "failed commit descriptor rolled back");
        check(GeneCoreApi.extensionContributions("badcommit:gene_ext").isEmpty(),
                "failed commit contributions purged");
        check(ContributionRegistry.byOwner("goodcommit").size() == 1,
                "only committed sibling contribution remains");
        check(GeneCoreApi.extensionContributions().stream().noneMatch(c -> c.ownerModId().equals("badcommit")),
                "no ledger row leaks from failed commit");
        check(OverrideRegistry.entries(MechanicPoint.GENE_EXPRESSION).isEmpty()
                || OverrideRegistry.entries(MechanicPoint.GENE_EXPRESSION).stream()
                        .noneMatch(e -> e.owner().equals("badcommit")), "no override entries leak from failed commit");
    }

    private static void reviewNestedSpeciesAdapterLifecycle() {
        reset();
        ExtensionPlatform platform = ExtensionPlatform.getInstance();
        check(GeneCoreApi.registerAddon(addon("nestaddon"), ctx -> {
            ExtensionDescriptor d = ext("nestaddon:species", "nestaddon", "species", 25);
            SpeciesAdapterSpec spec = SpeciesAdapterSpec.builder("nestaddon:critter")
                    .capability(SpeciesAdapterSpec.CAP_BREEDING)
                    .abilityAdapter(SpeciesAbilityAdapterSpec.builder("nestaddon:critter")
                            .support("thorn_armor").build())
                    .appearanceAdapter(new SpeciesAppearanceAdapterSpec("nestaddon:critter", 1,
                            Set.of(AppearanceLayerSpec.CAP_TINT), 0xFF112233, 0xFF445566, 0xFF778899,
                            List.of()))
                    .build();
            check(ctx.registerSpeciesAdapter(d, spec), "nested species adapter staged");
        }), "nested addon queued");
        platform.freeze();
        check(GeneCoreApi.diagnostics().stream().noneMatch(d -> d.isError()),
                "nested species adapter commits cleanly: " + GeneCoreApi.diagnostics());
        check(ExtensionRegistry.byOwner("nestaddon").size() == 1,
                "nested ability/appearance adapters reuse unified descriptor lifecycle");
        List<ContributionRegistry.Contribution> rows = GeneCoreApi.extensionContributions("nestaddon:species");
        check(rows.stream().anyMatch(c -> "species_ability_adapter".equals(c.contributionType())
                && "nestaddon:critter".equals(c.targetId())), "ability sub-adapter bound to unified extension");
        check(rows.stream().anyMatch(c -> "appearance_adapter".equals(c.contributionType())
                && "nestaddon:critter".equals(c.targetId())), "appearance sub-adapter bound to unified extension");
        check(SpeciesAbilityAdapterRegistry.get("nestaddon:critter") != null
                && AppearanceAdapterRegistry.get("nestaddon:critter") != null,
                "nested ability and appearance adapters visible");

        check(GeneCoreApi.setExtensionEnabled("nestaddon:species", false), "disable unified species extension");
        check(!SpeciesAdapterRegistry.isSupported("nestaddon:critter"), "disabled unified species adapter hidden");
        check(SpeciesAbilityAdapterRegistry.get("nestaddon:critter") == null,
                "disabled unified extension hides nested ability adapter");
        check(AppearanceAdapterRegistry.get("nestaddon:critter") == null,
                "disabled unified extension hides nested appearance adapter");
        check(GeneCoreApi.setExtensionEnabled("nestaddon:species", true), "re-enable unified species extension");
        check(SpeciesAbilityAdapterRegistry.get("nestaddon:critter") != null
                && AppearanceAdapterRegistry.get("nestaddon:critter") != null,
                "re-enabled unified extension restores nested adapters");

        check(GeneCoreApi.uninstallExtension("nestaddon:species", false), "uninstall unified species extension");
        check(!SpeciesAdapterRegistry.isSupported("nestaddon:critter"), "uninstall removes species adapter");
        check(SpeciesAbilityAdapterRegistry.get("nestaddon:critter") == null
                && !SpeciesAbilityAdapterRegistry.hasRegisteredAdapter("nestaddon:critter"),
                "uninstall physically removes nested ability adapter");
        check(AppearanceAdapterRegistry.get("nestaddon:critter") == null
                && !AppearanceAdapterRegistry.isRegistered("nestaddon:critter")
                && AppearanceAdapterRegistry.registeredSpecies().stream().noneMatch("nestaddon:critter"::equals),
                "uninstall physically removes nested appearance adapter");
        check(GeneCoreApi.extensionContributions("nestaddon:species").isEmpty(),
                "uninstall purges nested adapter ledger rows");
        check(GeneCoreApi.content().addon("nestaddon").isEmpty(),
                "uninstalling addon's only descriptor retires AddonInfo");
    }

    private static void reviewStructuredOverridePriorityParameter() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        ExtensionDescriptor texHighDescriptor = ext("prio:tex_a", "priotexa", "texture", 99);
        ExtensionDescriptor texLowDescriptor = ext("prio:tex_b", "priotexb", "texture", 1);
        String key = "prio:stage04:texture";
        check(ext.texture(texHighDescriptor, TextureTarget.GUI, key, "priotexa:tex.png", 5),
                "texture with descriptor priority 99 and call priority 5 registered");
        check(ext.texture(texLowDescriptor, TextureTarget.GUI, key, "priotexb:tex.png", 15),
                "texture with descriptor priority 1 and call priority 15 registered");
        check("priotexb:tex.png".equals(OverrideRegistry.resolveTexture(TextureTarget.GUI, key, "fallback")),
                "texture winner follows call priority, not descriptor priority");
        check(GeneCoreApi.extensionContributions("prio:tex_a").get(0).priority() == 5
                && GeneCoreApi.extensionContributions("prio:tex_b").get(0).priority() == 15,
                "texture ledger reflects call priority");

        ExtensionDescriptor descHighDescriptor = ext("prio:desc_a", "priodesca", "description", 99);
        ExtensionDescriptor descLowDescriptor = ext("prio:desc_b", "priodescb", "description", 1);
        String descKey = "prio.stage04.description";
        check(ext.description(descHighDescriptor, descKey, "Text priority 5", 5),
                "description with descriptor priority 99 and call priority 5 registered");
        check(ext.description(descLowDescriptor, descKey, "Text priority 15", 15),
                "description with descriptor priority 1 and call priority 15 registered");
        check("Text priority 15".equals(OverrideRegistry.resolveDescription(descKey)),
                "description winner follows call priority, not descriptor priority");
        check(GeneCoreApi.extensionContributions("prio:desc_a").get(0).priority() == 5
                && GeneCoreApi.extensionContributions("prio:desc_b").get(0).priority() == 15,
                "description ledger reflects call priority");
    }

    private static void reviewGeneDisableLayersAndEnableLedger() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        ExtensionDescriptor a = ext("gdis:a", "gdisa", "gene", 20);
        ExtensionDescriptor b = ext("gdis:b", "gdisb", "gene", 10);
        check(ext.disableGene(a, "glow"), "extension A disable layer applied");
        check(!ext.disableGene(a, "glow"), "same extension duplicate disable rejected");
        check(GeneCoreApi.extensionContributions("gdis:a").size() == 1,
                "duplicate disable does not leave extra ledger row");
        check(ext.disableGene(b, "glow"), "extension B can hold its own disable layer for same gene");
        check(GeneCoreApi.extensionContributions("gdis:a").size() == 1
                && GeneCoreApi.extensionContributions("gdis:b").size() == 1,
                "both extensions own independent disable layers");
        check(GeneRegistry.get("glow") == null && GeneRegistry.isDisabled("glow"),
                "gene hidden while any active disable layer exists");
        String cidA = GeneCoreApi.extensionContributions("gdis:a").get(0).contributionId();
        String cidB = GeneCoreApi.extensionContributions("gdis:b").get(0).contributionId();

        check(GeneCoreApi.setExtensionEnabled("gdis:a", false), "disable extension A");
        check(GeneRegistry.get("glow") == null && GeneRegistry.isDisabled("glow"),
                "extension B disable layer keeps gene hidden");
        check(GeneCoreApi.setExtensionEnabled("gdis:b", false), "disable extension B");
        check(GeneRegistry.get("glow") != null && !GeneRegistry.isDisabled("glow"),
                "gene visible only after both disable layers inactive");
        check(GeneCoreApi.setExtensionEnabled("gdis:a", true), "re-enable extension A");
        check(GeneRegistry.get("glow") == null, "extension A active disable layer hides gene again");
        check(GeneCoreApi.setExtensionEnabled("gdis:b", true), "re-enable extension B");

        check(GeneRegistry.enableGene("glow"), "enableGene clears disable layers for gene");
        check(GeneRegistry.get("glow") != null && !GeneRegistry.isDisabled("glow"), "enabled gene visible");
        check(GeneCoreApi.extensionContributions("gdis:a").isEmpty()
                && GeneCoreApi.extensionContributions("gdis:b").isEmpty(),
                "enableGene removes disable layer ledger rows consistently");
        check(GeneCoreApi.extensionContribution(cidA) == null
                && GeneCoreApi.extensionContribution(cidB) == null,
                "enableGene old disable contribution ids no longer resolve");
        check(GeneCoreApi.setExtensionEnabled("gdis:a", false), "toggle A after enableGene");
        check(GeneCoreApi.setExtensionEnabled("gdis:a", true), "re-enable A after enableGene");
        check(GeneRegistry.get("glow") != null && !GeneRegistry.isDisabled("glow"),
                "toggling old extension state cannot resurrect removed disable layer");

        // External disable before addon effect contribution: effect layer stored while disabled, applied on restore.
        reset();
        ExtensionOverrides ext2 = GeneCoreApi.extensions();
        ExtensionDescriptor preDisable = ext("gdis:pre", "gdispre", "gene", 20);
        check(ext2.disableGene(preDisable, "glow"), "external disable layer applied before addon");
        check(GeneRegistry.get("glow") == null, "pre-disabled gene hidden");
        ExtensionPlatform platform = ExtensionPlatform.getInstance();
        check(GeneCoreApi.registerAddon(addon("latefx"), ctx -> {
            check(ctx.addGeneEffect(GeneEffectContribution.of("latefx:glow_fx", "glow",
                    "attribute", "armor", 0.2f, "late")), "addon effect on disabled gene staged");
        }), "late effect addon queued");
        platform.freeze();
        check(GeneCoreApi.diagnostics().stream().noneMatch(d -> d.isError()),
                "effect on pre-disabled gene commits without GENE_EFFECT_TARGET_MISSING: " + GeneCoreApi.diagnostics());
        check(GeneRegistry.get("glow") == null, "gene stays hidden while external disable layer active");
        check(GeneCoreApi.setExtensionEnabled("gdis:pre", false), "disable external disable-layer extension");
        GeneDefinition restored = GeneRegistry.get("glow");
        check(restored != null, "disabling disable-layer extension restores pre-disabled gene");
        check(hasEffect(restored, "armor"), "late effect layer applies after gene restored");
        check(GeneCoreApi.setExtensionEnabled("gdis:pre", true), "re-enable external disable layer");
        check(GeneRegistry.get("glow") == null, "gene hidden again with late effect stored but inactive");
        check(GeneCoreApi.setExtensionEnabled("gdis:pre", false), "disable external layer again for effect test");
        String fxExt = contributionExtension("latefx", "gene_effect");
        check(GeneCoreApi.setExtensionEnabled(fxExt, false), "disable late effect extension");
        check(!hasEffect(GeneRegistry.get("glow"), "armor"), "late effect layer hidden when its extension disabled");
        check(GeneCoreApi.setExtensionEnabled(fxExt, true), "re-enable late effect extension");
        check(hasEffect(GeneRegistry.get("glow"), "armor"), "late effect layer restored with extension");
    }

    private static void reviewSingleContributionUninstallPhysicalCleanup() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        ExtensionDescriptor patch = ext("uninst:patch", "uninst", "gene", 20);
        check(ext.patchGene(patch, GenePatch.builder("cow_hide")
                .addEffect("attribute", "armor", 0.33f, "single").build()), "single patch contribution applied");
        String cid = GeneCoreApi.extensionContributions("uninst:patch").get(0).contributionId();
        check(GeneCoreApi.uninstallContribution(cid), "GeneCoreApi single contribution uninstall succeeds");
        check(GeneCoreApi.extensionContribution(cid) == null
                && GeneCoreApi.extensionContributions("uninst:patch").isEmpty(),
                "single uninstall removes ledger row");
        check(!hasEffect(GeneRegistry.get("cow_hide"), "armor"),
                "single uninstall physically removes gene patch layer");
        check(!GeneCoreApi.uninstallContribution(cid), "already uninstalled contribution returns false");

        ExtensionDescriptor texA = ext("uninst:tex_a", "uninsttexa", "texture", 20);
        ExtensionDescriptor texB = ext("uninst:tex_b", "uninsttexb", "texture", 10);
        String key = "uninst:stage04:texture";
        check(ext.texture(texA, TextureTarget.GUI, key, "uninsttexa:tex.png", 20), "texture A applied");
        check(ext.texture(texB, TextureTarget.GUI, key, "uninsttexb:tex.png", 10), "texture B applied");
        String texCid = GeneCoreApi.extensionContributions("uninst:tex_a").get(0).contributionId();
        check(GeneCoreApi.uninstallContribution(texCid), "texture contribution uninstalled");
        check("uninsttexb:tex.png".equals(OverrideRegistry.resolveTexture(TextureTarget.GUI, key, "fallback")),
                "single texture uninstall physically removes winner and reveals next candidate");
        check(GeneCoreApi.extensionContributions("uninst:tex_a").isEmpty(),
                "texture single uninstall cleans ledger");

        ExtensionPlatform platform = ExtensionPlatform.getInstance();
        check(GeneCoreApi.registerAddon(addon("uninstaddon"), ctx -> {
            ExtensionDescriptor d = ext("uninstaddon:species", "uninstaddon", "species", 20);
            check(ctx.registerSpeciesAdapter(d, SpeciesAdapterSpec.builder("uninstaddon:critter")
                    .capability(SpeciesAdapterSpec.CAP_BREEDING).build()), "uninstall test species adapter staged");
        }), "uninstall test addon queued");
        platform.freeze();
        check(SpeciesAdapterRegistry.isSupported("uninstaddon:critter"), "species adapter visible before uninstall");
        String speciesCid = GeneCoreApi.extensionContributions("uninstaddon:species").stream()
                .filter(c -> "species_adapter".equals(c.contributionType())).findFirst().orElseThrow().contributionId();
        check(GeneCoreApi.uninstallContribution(speciesCid), "species adapter contribution uninstalled via public API");
        check(!SpeciesAdapterRegistry.isSupported("uninstaddon:critter"),
                "species adapter physical entry removed by single contribution uninstall");
        check(GeneCoreApi.extensionContribution(speciesCid) == null,
                "species adapter ledger row removed by single contribution uninstall");
    }

    private static void reviewRejectOnlyActiveDependents() {
        reset();
        ExtensionDescriptor base = ext("rej:base", "rejbase", "lifecycle", 10);
        ExtensionDescriptor dep = ExtensionDescriptor.builder("rej:dep", "rejdep", "1.0.0")
                .targetSystem("lifecycle").priority(10).dependsOn("rej:base", "1.0.0").build();
        check(ExtensionRegistry.registerAll(List.of(base, dep)), "dependency pair registered");
        ExtensionRegistry.DependencyChangeResult activeReject = ExtensionRegistry.setEnabled("rej:base",
                false, ExtensionRegistry.DependencyPolicy.REJECT);
        check(!activeReject.success() && activeReject.affected().contains("rej:dep"),
                "ACTIVE dependent still rejects REJECT policy");
        check(ExtensionRegistry.setEnabled("rej:dep", false, ExtensionRegistry.DependencyPolicy.CASCADE).success(),
                "dependent disabled first");
        ExtensionRegistry.DependencyChangeResult disabledDepReject = ExtensionRegistry.setEnabled("rej:base",
                false, ExtensionRegistry.DependencyPolicy.REJECT);
        check(disabledDepReject.success(), "DISABLED dependent no longer blocks REJECT disable");
        check(ExtensionRegistry.stateOf("rej:base") == ExtensionState.DISABLED
                && ExtensionRegistry.stateOf("rej:dep") == ExtensionState.DISABLED,
                "base disabled and dependent remains DISABLED");
        ExtensionRegistry.DependencyChangeResult repeat = ExtensionRegistry.setEnabled("rej:base",
                false, ExtensionRegistry.DependencyPolicy.REJECT);
        check(repeat.success(), "repeated disable of already DISABLED target succeeds");
    }

    private static void reviewInPlaceReplacementLedgerConsistency() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        ExtensionDescriptor tex = ext("inplace:tex", "inplacetex", "texture", 30);
        String key = "inplace:stage04:texture";
        check(ext.texture(tex, TextureTarget.GUI, key, "inplacetex:first.png", 30), "first texture registered");
        String firstTexCid = GeneCoreApi.extensionContributions("inplace:tex").get(0).contributionId();
        check(ext.texture(tex, TextureTarget.GUI, key, "inplacetex:second.png", 30),
                "same extension texture replaced in place");
        List<ContributionRegistry.Contribution> texRows = GeneCoreApi.extensionContributions("inplace:tex");
        check(texRows.size() == 1, "same extension texture replacement leaves exactly one ledger row");
        check(!texRows.get(0).contributionId().equals(firstTexCid)
                && GeneCoreApi.extensionContribution(firstTexCid) == null,
                "old texture contribution id unregistered on in-place replacement");
        check("inplacetex:second.png".equals(OverrideRegistry.resolveTexture(TextureTarget.GUI, key, "fallback")),
                "texture resolution returns newest entry only");

        ExtensionDescriptor desc = ext("inplace:desc", "inplacedesc", "description", 30);
        String descKey = "inplace.stage04.description";
        check(ext.description(desc, descKey, "first", 30), "first description registered");
        String firstDescCid = GeneCoreApi.extensionContributions("inplace:desc").get(0).contributionId();
        check(ext.description(desc, descKey, "second", 30), "same extension description replaced in place");
        List<ContributionRegistry.Contribution> descRows = GeneCoreApi.extensionContributions("inplace:desc");
        check(descRows.size() == 1 && !descRows.get(0).contributionId().equals(firstDescCid)
                && GeneCoreApi.extensionContribution(firstDescCid) == null,
                "description replacement removes old contribution ledger row");
        check("second".equals(OverrideRegistry.resolveDescription(descKey)), "newest description wins");

        ExtensionDescriptor species = ext("inplace:species", "inplacesp", "species", 20);
        check(SpeciesAdapterRegistry.register(species, SpeciesAdapterSpec.builder("inplace:critter1")
                .capability(SpeciesAdapterSpec.CAP_BREEDING).build()), "first species adapter registered");
        String firstSpeciesCid = GeneCoreApi.extensionContributions("inplace:species").get(0).contributionId();
        check(SpeciesAdapterRegistry.register(species, SpeciesAdapterSpec.builder("inplace:critter1")
                .capability(SpeciesAdapterSpec.CAP_SAMPLING).build()), "same extension species adapter replaced");
        List<ContributionRegistry.Contribution> speciesRows = GeneCoreApi.extensionContributions("inplace:species");
        check(speciesRows.size() == 1 && !speciesRows.get(0).contributionId().equals(firstSpeciesCid)
                && GeneCoreApi.extensionContribution(firstSpeciesCid) == null,
                "species adapter replacement cleans old contribution row");
        check(SpeciesAdapterRegistry.isSupported("inplace:critter1"), "replacement species adapter remains visible");

        ExtensionDescriptor appearance = ext("inplace:appearance", "inplaceapp", "appearance", 20);
        check(ExtensionRegistry.register(appearance), "appearance descriptor registered");
        String appCid1 = ContributionRegistry.register(appearance, "appearance", "appearance_adapter",
                "inplace:creature", 20);
        check(!appCid1.isEmpty(), "appearance contribution 1 recorded");
        AppearanceAdapterRegistry.registerExtension("inplaceapp", appearance.extensionId(), appCid1,
                new SpeciesAppearanceAdapterSpec("inplace:creature", 1, Set.of(AppearanceLayerSpec.CAP_TINT),
                        0xFF010101, 0xFF020202, 0xFF030303, List.of()));
        String appCid2 = ContributionRegistry.register(appearance, "appearance", "appearance_adapter",
                "inplace:creature", 20);
        check(!appCid2.isEmpty(), "appearance contribution 2 recorded");
        AppearanceAdapterRegistry.registerExtension("inplaceapp", appearance.extensionId(), appCid2,
                new SpeciesAppearanceAdapterSpec("inplace:creature", 1, Set.of(AppearanceLayerSpec.CAP_OVERLAY),
                        0xFF010101, 0xFF020202, 0xFF030303, List.of()));
        List<ContributionRegistry.Contribution> appRows = GeneCoreApi.extensionContributions("inplace:appearance");
        check(appRows.size() == 1 && !appRows.get(0).contributionId().equals(appCid1)
                && GeneCoreApi.extensionContribution(appCid1) == null,
                "appearance adapter replacement leaves one ledger row and removes old contribution");
        check(AppearanceAdapterRegistry.get("inplace:creature").capabilities()
                .contains(AppearanceLayerSpec.CAP_OVERLAY)
                && !AppearanceAdapterRegistry.get("inplace:creature").capabilities()
                .contains(AppearanceLayerSpec.CAP_TINT),
                "appearance adapter physical entry replaced, not duplicated");

        ExtensionDescriptor ability = ext("inplace:ability", "inplaceabil", "ability", 20);
        check(ExtensionRegistry.register(ability), "ability descriptor registered");
        String abCid1 = ContributionRegistry.register(ability, "ability", "species_ability_adapter",
                "inplace:critter2", 20);
        SpeciesAbilityAdapterRegistry.registerExtension("inplaceabil", ability.extensionId(), abCid1,
                SpeciesAbilityAdapterSpec.builder("inplace:critter2").support("thorn_armor").build());
        String abCid2 = ContributionRegistry.register(ability, "ability", "species_ability_adapter",
                "inplace:critter2", 20);
        SpeciesAbilityAdapterRegistry.registerExtension("inplaceabil", ability.extensionId(), abCid2,
                SpeciesAbilityAdapterSpec.builder("inplace:critter2").support("water_breathing").build());
        List<ContributionRegistry.Contribution> abRows = GeneCoreApi.extensionContributions("inplace:ability");
        check(abRows.size() == 1 && !abRows.get(0).contributionId().equals(abCid1)
                && GeneCoreApi.extensionContribution(abCid1) == null,
                "species ability adapter replacement leaves one ledger row and removes old contribution");
        check(SpeciesAbilityAdapterRegistry.get("inplace:critter2").supportedAbilities().contains("water_breathing")
                && !SpeciesAbilityAdapterRegistry.get("inplace:critter2").supportedAbilities().contains("thorn_armor"),
                "species ability physical entry replaced, not duplicated");
    }

    private static void reviewExtendCapabilitiesDeltaAndFallbackProtection() {
        reset();
        ExtensionPlatform platform = ExtensionPlatform.getInstance();
        check(GeneCoreApi.registerAddon(addon("capbase"), ctx -> {
            check(ctx.registerSpeciesAppearanceAdapter(new SpeciesAppearanceAdapterSpec("capbase:creature", 1,
                    Set.of(AppearanceLayerSpec.CAP_PROPORTION, AppearanceLayerSpec.CAP_OVERLAY,
                            AppearanceLayerSpec.CAP_TRANSPARENCY),
                    0xFF112233, 0xFF445566, 0xFF778899,
                    List.of(SpeciesAppearanceAdapterSpec.deriveFlag("armor", "horn")))),
                    "base appearance adapter staged");
        }), "base appearance addon queued");
        check(GeneCoreApi.registerAddon(addon("capext"), ctx -> {
            check(ctx.extendSpeciesAppearanceCapabilities("capbase:creature",
                    Set.of(AppearanceLayerSpec.CAP_GLOW)), "capability extension staged");
        }), "capability extension addon queued");
        platform.freeze();
        check(GeneCoreApi.diagnostics().stream().noneMatch(d -> d.isError()),
                "capability extension addons commit cleanly: " + GeneCoreApi.diagnostics());
        SpeciesAppearanceAdapterSpec both = AppearanceAdapterRegistry.get("capbase:creature");
        check(both != null && both.capabilities().containsAll(Set.of(AppearanceLayerSpec.CAP_PROPORTION,
                AppearanceLayerSpec.CAP_OVERLAY, AppearanceLayerSpec.CAP_TRANSPARENCY,
                AppearanceLayerSpec.CAP_GLOW)), "base and extended capabilities merge dynamically");
        check(both.palettePrimary() == 0xFF112233 && both.derivedRules().size() == 1,
                "base palette and derived rules present while base active");
        String baseExt = contributionExtension("capbase", "appearance_adapter");
        String extExt = contributionExtension("capext", "appearance_adapter_extend");
        check(GeneCoreApi.setExtensionEnabled(baseExt, false), "disable base appearance adapter extension");
        SpeciesAppearanceAdapterSpec fallbackPlusDelta = AppearanceAdapterRegistry.get("capbase:creature");
        check(fallbackPlusDelta != null && fallbackPlusDelta.capabilities().contains(AppearanceLayerSpec.CAP_GLOW),
                "capability extension remains active when base disabled");
        check(!fallbackPlusDelta.capabilities().contains(AppearanceLayerSpec.CAP_PROPORTION)
                && !fallbackPlusDelta.capabilities().contains(AppearanceLayerSpec.CAP_OVERLAY)
                && !fallbackPlusDelta.capabilities().contains(AppearanceLayerSpec.CAP_TRANSPARENCY),
                "capability extension does not retain stale capabilities from disabled base");
        check(fallbackPlusDelta.palettePrimary() == SpeciesAppearanceAdapterSpec.fallback().palettePrimary()
                && fallbackPlusDelta.derivedRules().isEmpty(),
                "capability extension resolves against fallback, not frozen base palette/rules");
        check(GeneCoreApi.setExtensionEnabled(extExt, false), "disable capability extension");
        check(AppearanceAdapterRegistry.get("capbase:creature") == null,
                "both base and extension disabled hides adapter spec");
        check(GeneCoreApi.setExtensionEnabled(baseExt, true), "enable base only");
        SpeciesAppearanceAdapterSpec baseOnly = AppearanceAdapterRegistry.get("capbase:creature");
        check(baseOnly != null && baseOnly.capabilities().contains(AppearanceLayerSpec.CAP_PROPORTION)
                && !baseOnly.capabilities().contains(AppearanceLayerSpec.CAP_GLOW),
                "base only has base capabilities without disabled extension delta");
        check(GeneCoreApi.setExtensionEnabled(extExt, true), "re-enable capability extension");
        check(AppearanceAdapterRegistry.get("capbase:creature").capabilities()
                .containsAll(Set.of(AppearanceLayerSpec.CAP_PROPORTION, AppearanceLayerSpec.CAP_GLOW)),
                "re-enabled extension merges delta with active base again");

        reset();
        boolean foundationRejected = false;
        try {
            AppearanceAdapterRegistry.extendCapabilities("fallbackprobe", "", "", "genecore:fallback",
                    Set.of(AppearanceLayerSpec.CAP_GLOW));
        } catch (IllegalArgumentException expected) {
            foundationRejected = true;
        }
        check(foundationRejected, "foundation extendCapabilities rejects fallback target");

        reset();
        check(GeneCoreApi.registerAddon(addon("fallbackaddon"), ctx -> {
            check(!ctx.extendSpeciesAppearanceCapabilities("genecore:fallback",
                    Set.of(AppearanceLayerSpec.CAP_GLOW)), "session rejects fallback capability extension");
        }), "fallback rejection addon queued");
        ExtensionPlatform.getInstance().freeze();
        check(GeneCoreApi.diagnostics().stream().anyMatch(d -> "INVALID_SPECIES_ADAPTER".equals(d.code())),
                "fallback capability extension diagnostic recorded");
    }

    private static void reviewRepeatedGeneUpdateSemantics() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        ExtensionDescriptor patch = ext("repeat:patch", "repeatpatch", "gene", 20);
        check(ext.patchGene(patch, GenePatch.builder("cow_hide")
                .addEffect("attribute", "armor", 0.10f, "first").build()), "first patch applied");
        String firstPatchCid = GeneCoreApi.extensionContributions("repeat:patch").get(0).contributionId();
        check(ext.patchGene(patch, GenePatch.builder("cow_hide")
                .addEffect("attribute", "armor", 0.25f, "second").build()), "same extension patch replaced");
        List<ContributionRegistry.Contribution> patchRows = GeneCoreApi.extensionContributions("repeat:patch");
        check(patchRows.size() == 1 && GeneCoreApi.extensionContribution(firstPatchCid) == null,
                "repeated patch keeps one ledger contribution and unregisters old id");
        GeneDefinition patched = GeneRegistry.get("cow_hide");
        check(patched.effects().stream().filter(e -> "armor".equals(e.target())).count() == 1
                && Math.abs(patched.effects().stream().filter(e -> "armor".equals(e.target()))
                        .findFirst().orElseThrow().amount() - 0.25f) < 0.0001f,
                "repeated patch replaces effect instead of stacking duplicate layers");

        ExtensionDescriptor replace = ext("repeat:replace", "repeatreplace", "gene", 30);
        check(ext.replaceGene(replace, GeneSpec.builder("glow", "physical")
                .sourceSpecies("genecore:engineered")
                .effect("attribute", "first_replacement", 0.4f, "v1").build()), "first replace applied");
        String firstReplaceCid = GeneCoreApi.extensionContributions("repeat:replace").get(0).contributionId();
        check(hasEffect(GeneRegistry.get("glow"), "first_replacement"), "first replacement effective");
        check(ext.replaceGene(replace, GeneSpec.builder("glow", "physical")
                .sourceSpecies("genecore:engineered")
                .effect("attribute", "second_replacement", 0.6f, "v2").build()), "same extension replace updated");
        List<ContributionRegistry.Contribution> replaceRows = GeneCoreApi.extensionContributions("repeat:replace");
        check(replaceRows.size() == 1 && GeneCoreApi.extensionContribution(firstReplaceCid) == null,
                "repeated replace keeps one ledger contribution and unregisters old id");
        GeneDefinition replaced = GeneRegistry.get("glow");
        check(hasEffect(replaced, "second_replacement") && !hasEffect(replaced, "first_replacement"),
                "repeated replace uses newest definition rather than keeping old higher-sequence layer");
    }

    private static void reviewAddonLifecycleAndMetadataCleanup() {
        reset();
        ExtensionPlatform platform = ExtensionPlatform.getInstance();
        check(GeneCoreApi.registerAddon(addon("addonlife"), ctx -> {
            check(ctx.registerGene(GeneSpec.builder("addonlife:g", "physical")
                    .sourceSpecies("minecraft:wolf")
                    .effect("attribute", "movement_speed", 0.15f, "life").build()), "addonlife gene staged");
        }), "addonlife queued");
        platform.freeze();
        check(GeneCoreApi.diagnostics().stream().noneMatch(d -> d.isError()),
                "addonlife commits cleanly: " + GeneCoreApi.diagnostics());
        check(GeneCoreApi.content().addon("addonlife").isPresent(), "addonlife AddonInfo present");
        check(GeneCoreApi.content().addon("addonlife").orElseThrow().status() == AddonInfo.Status.LOADED,
                "addonlife status LOADED");
        check(GeneRegistry.get("addonlife:g") != null, "addonlife gene visible");
        check(!ExtensionRegistry.byOwner("addonlife").isEmpty(), "legacy contribution has owned extension descriptor");
        ExtensionRegistry.DependencyChangeResult off = GeneCoreApi.setAddonEnabled("addonlife", false,
                ExtensionRegistry.DependencyPolicy.REJECT);
        check(off.success(), "addon-level disable succeeds: " + off.code());
        check(ExtensionRegistry.byOwner("addonlife").stream()
                .allMatch(s -> s.state() == ExtensionState.DISABLED), "all addon extensions DISABLED");
        check(GeneRegistry.get("addonlife:g") == null, "addon gene hidden after addon disable");
        ExtensionRegistry.DependencyChangeResult on = GeneCoreApi.setAddonEnabled("addonlife", true,
                ExtensionRegistry.DependencyPolicy.CASCADE);
        check(on.success(), "addon-level enable succeeds: " + on.code());
        check(ExtensionRegistry.byOwner("addonlife").stream()
                .allMatch(s -> s.state() == ExtensionState.ACTIVE), "all addon extensions ACTIVE again");
        check(GeneRegistry.get("addonlife:g") != null, "addon gene visible after addon enable");

        check(GeneCoreApi.uninstallAddon("addonlife", false), "addon-level uninstall succeeds");
        check(ExtensionRegistry.byOwner("addonlife").isEmpty(), "addon uninstall removes all extensions");
        check(GeneRegistry.get("addonlife:g") == null, "addon uninstall removes gene content");
        check(GeneCoreApi.content().addon("addonlife").isEmpty(), "addon uninstall removes AddonInfo");
        check(GeneCoreApi.extensionContributions().stream().noneMatch(c -> "addonlife".equals(c.ownerModId())),
                "addon uninstall purges all ledger rows and source metadata");
        check(platform.addonInfos().stream().noneMatch(info -> "addonlife".equals(info.id())),
                "platform addonInfos no longer reports LOADED addon");

        reset();
        check(GeneCoreApi.registerAddon(addon("singleauto"), ctx -> {
            check(ctx.registerGene(GeneSpec.builder("singleauto:g", "physical")
                    .sourceSpecies("minecraft:wolf")
                    .effect("attribute", "movement_speed", 0.1f, "auto").build()), "singleauto gene staged");
        }), "singleauto queued");
        platform.freeze();
        String onlyExt = contributionExtension("singleauto", "gene_definition");
        check(GeneCoreApi.uninstallExtension(onlyExt, false), "uninstall only extension of singleauto");
        check(GeneCoreApi.content().addon("singleauto").isEmpty(),
                "uninstalling last extension retires AddonInfo automatically");
        check(platform.addonInfos().stream().noneMatch(info -> "singleauto".equals(info.id())),
                "retired addon no longer present in platform addonInfos");
    }

    private static void reviewRollbackMixedResourcesCleanup() {
        reset();
        ExtensionPlatform platform = ExtensionPlatform.getInstance();
        check(GeneCoreApi.registerAddon(addon("rollbackmix"), ctx -> {
            ExtensionDescriptor mechanic = ext("rollbackmix:mechanic", "rollbackmix", "mechanic", 30);
            check(ctx.extensions().declare(mechanic), "rollbackmix mechanic descriptor staged");
            check(ctx.extensions().control(mechanic, MechanicPoint.MUTATION_RESULT, ExtensionMode.REPLACE,
                    c -> MechanicResult.replace("bad")), "rollbackmix mechanic hook staged");
            ExtensionDescriptor species = ext("rollbackmix:species", "rollbackmix", "species", 20);
            check(ctx.registerSpeciesAdapter(species, SpeciesAdapterSpec.builder("rollbackmix:critter")
                    .capability(SpeciesAdapterSpec.CAP_BREEDING).build()), "rollbackmix species adapter staged");
            ExtensionDescriptor badGene = ext("rollbackmix:bad_gene", "rollbackmix", "gene", 20);
            check(ctx.extensions().patchGene(badGene, GenePatch.builder("ghost_stage04_fix")
                    .addEffect("attribute", "armor", 0.1f, "bad").build()), "rollbackmix invalid patch staged");
        }), "rollbackmix queued");
        platform.freeze();
        check(GeneCoreApi.content().addon("rollbackmix").orElseThrow().status() == AddonInfo.Status.REJECTED,
                "mixed failing addon rejected");
        check(OverrideRegistry.entries(MechanicPoint.MUTATION_RESULT).stream()
                .noneMatch(e -> "rollbackmix".equals(e.owner())), "failed commit rollback leaves no mechanic hook");
        check(!SpeciesAdapterRegistry.isSupported("rollbackmix:critter"),
                "failed commit rollback leaves no species adapter physical entry");
        check(ExtensionRegistry.status("rollbackmix:mechanic") == null
                && ExtensionRegistry.status("rollbackmix:species") == null,
                "failed commit rollback leaves no extension descriptors");
        check(ContributionRegistry.byOwner("rollbackmix").isEmpty()
                && GeneCoreApi.extensionContributions("rollbackmix:mechanic").isEmpty(),
                "failed commit rollback leaves no ledger or source rows");
    }

    private static void reviewConcurrentPurgeRegisterAndAddonRegistration() throws Exception {
        reset();
        long versionBefore = ContributionRegistry.version();
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            ids.add("purge:ext" + i);
        }
        ExecutorService pool = Executors.newFixedThreadPool(8);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> futures = new ArrayList<>();
        for (String id : ids) {
            futures.add(pool.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                for (int round = 0; round < 4; round++) {
                    ExtensionDescriptor d = ext(id, "purge", "mechanic", 10);
                    GeneCoreApi.extensions().control(d, MechanicPoint.MUTATION_RESULT,
                            ExtensionMode.REPLACE, c -> MechanicResult.replace("purge"));
                    Thread.yield();
                }
                return true;
            }));
            futures.add(pool.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                for (int round = 0; round < 4; round++) {
                    GeneCoreApi.uninstallExtension(id, false);
                    Thread.yield();
                }
                return true;
            }));
        }
        start.countDown();
        boolean allCompleted = true;
        for (Future<Boolean> future : futures) {
            allCompleted &= future.get(30, TimeUnit.SECONDS);
        }
        pool.shutdownNow();
        check(allCompleted, "concurrent purge/register workers complete without exception");
        check(ContributionRegistry.version() > versionBefore, "ledger version advances under concurrent purge/register");
        for (String id : ids) {
            boolean registered = ExtensionRegistry.isRegistered(id);
            List<ContributionRegistry.Contribution> rows = GeneCoreApi.extensionContributions(id);
            long physical = OverrideRegistry.entries(MechanicPoint.MUTATION_RESULT).stream()
                    .filter(e -> id.equals(e.extensionId())).count();
            if (registered) {
                check(rows.size() == 1, "registered extension has exactly one ledger row after race: " + id + " rows=" + rows.size());
                check(physical == 1, "registered extension has exactly one physical mechanic entry: " + id);
            } else {
                check(rows.isEmpty(), "uninstalled extension has no residual ledger row: " + id);
                check(physical == 0, "uninstalled extension has no residual physical entry: " + id);
            }
        }

        // Concurrent registerAddon: distinct ids all survive; duplicate id admits exactly one winner.
        reset();
        int addonThreads = 8;
        int perThreadAddons = 4;
        ExecutorService addonPool = Executors.newFixedThreadPool(addonThreads);
        CountDownLatch addonStart = new CountDownLatch(1);
        List<Future<Boolean>> addonFutures = new ArrayList<>();
        for (int t = 0; t < addonThreads; t++) {
            final int threadId = t;
            addonFutures.add(addonPool.submit(() -> {
                addonStart.await(5, TimeUnit.SECONDS);
                boolean ok = true;
                for (int i = 0; i < perThreadAddons; i++) {
                    String id = "concaddon" + threadId + "_" + i;
                    ok &= GeneCoreApi.registerAddon(addon(id), ctx -> { });
                }
                return ok;
            }));
        }
        addonStart.countDown();
        boolean allAddonsRegistered = true;
        for (Future<Boolean> future : addonFutures) {
            allAddonsRegistered &= future.get(30, TimeUnit.SECONDS);
        }
        addonPool.shutdownNow();
        check(allAddonsRegistered, "concurrent distinct addon registrations all accepted");
        ExtensionPlatform platform = ExtensionPlatform.getInstance();
        platform.freeze();
        check(platform.addonInfos().size() == addonThreads * perThreadAddons,
                "concurrent addon registration preserves every AddonInfo; count=" + platform.addonInfos().size());

        reset();
        int dupThreads = 6;
        ExecutorService dupPool = Executors.newFixedThreadPool(dupThreads);
        CountDownLatch dupStart = new CountDownLatch(1);
        List<Future<Boolean>> dupFutures = new ArrayList<>();
        for (int t = 0; t < dupThreads; t++) {
            dupFutures.add(dupPool.submit(() -> {
                dupStart.await(5, TimeUnit.SECONDS);
                return GeneCoreApi.registerAddon(addon("dupaddon"), ctx -> { });
            }));
        }
        dupStart.countDown();
        int accepted = 0;
        for (Future<Boolean> future : dupFutures) {
            if (future.get(30, TimeUnit.SECONDS)) {
                accepted++;
            }
        }
        dupPool.shutdownNow();
        check(accepted == 1, "concurrent duplicate addon registration accepts exactly one winner; accepted=" + accepted);
        check(GeneCoreApi.diagnostics().stream().anyMatch(d -> "DUPLICATE_ADDON".equals(d.code())),
                "duplicate addon registration diagnostic recorded");
    }

    private static void concurrentRegistrationAndDuplicateOperations() throws Exception {
        reset();
        int threads = 8;
        int perThread = 4;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> futures = new ArrayList<>();
        for (int t = 0; t < threads; t++) {
            final int threadId = t;
            futures.add(pool.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                boolean all = true;
                for (int i = 0; i < perThread; i++) {
                    int index = threadId * perThread + i;
                    ExtensionDescriptor d = ext("conc:ext" + index, "conc", "mechanic", 10);
                    all &= GeneCoreApi.extensions().control(d, MechanicPoint.MUTATION_RESULT,
                            ExtensionMode.REPLACE, ctx -> MechanicResult.replace("v" + index));
                }
                return all;
            }));
        }
        start.countDown();
        boolean allOk = true;
        for (Future<Boolean> future : futures) {
            allOk &= future.get(30, TimeUnit.SECONDS);
        }
        pool.shutdownNow();
        check(allOk, "all concurrent control registrations succeed");
        check(ExtensionRegistry.all().size() == threads * perThread,
                "concurrent registration preserves every extension");
        check(GeneCoreApi.extensionContributions().size() == threads * perThread,
                "concurrent registration records exactly one contribution per extension");
        check(OverrideRegistry.entries(MechanicPoint.MUTATION_RESULT).size() == threads * perThread,
                "concurrent mechanics registration has no lost or duplicate entry");

        // Duplicate update of the same extension id replaces its own contribution only.
        String extId = "conc:ext0";
        String oldContribution = GeneCoreApi.extensionContributions(extId).get(0).contributionId();
        ExtensionDescriptor replacement = ext(extId, "conc", "mechanic", 10);
        check(GeneCoreApi.extensions().control(replacement, MechanicPoint.MUTATION_RESULT,
                ExtensionMode.REPLACE, ctx -> MechanicResult.replace("replaced")), "duplicate update succeeds");
        List<ContributionRegistry.Contribution> rows = GeneCoreApi.extensionContributions(extId);
        check(rows.size() == 1, "duplicate update keeps one contribution row for extension");
        check(!rows.get(0).contributionId().equals(oldContribution)
                && GeneCoreApi.extensionContribution(oldContribution) == null,
                "duplicate update replaces old contribution id");
        check(OverrideRegistry.entries(MechanicPoint.MUTATION_RESULT).stream()
                .filter(e -> extId.equals(e.extensionId())).count() == 1,
                "duplicate update does not duplicate mechanic entry");
        check(GeneCoreApi.extensionContributions().size() == threads * perThread,
                "duplicate update leaves global ledger count unchanged");

        // Repeated disable/enable toggles stay consistent.
        for (int round = 0; round < 5; round++) {
            check(GeneCoreApi.setExtensionEnabled(extId, false), "repeated disable " + round);
            check(GeneCoreApi.extensionContributions(extId).get(0).enabledState() == false,
                    "contribution inactive on repeated disable");
            check(GeneCoreApi.setExtensionEnabled(extId, true), "repeated enable " + round);
            check(GeneCoreApi.extensionContributions(extId).get(0).enabledState(),
                    "contribution active on repeated enable");
        }
        check(GeneCoreApi.uninstallExtension(extId, false), "uninstall one concurrent extension");
        check(GeneCoreApi.extensionContributions(extId).isEmpty(), "uninstall cleans concurrent extension ledger");
        check(OverrideRegistry.entries(MechanicPoint.MUTATION_RESULT).stream()
                .noneMatch(e -> extId.equals(e.extensionId())), "uninstall cleans concurrent mechanic entry");
        check(ExtensionRegistry.all().size() == threads * perThread - 1,
                "uninstall removes exactly one extension");
    }
}
