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
