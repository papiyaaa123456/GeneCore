package com.genecore;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.genecore.api.AddonContext;
import com.genecore.api.AddonDescriptor;
import com.genecore.api.ExtensionDependency;
import com.genecore.api.ExtensionDescriptor;
import com.genecore.api.ExtensionDataType;
import com.genecore.api.ExtensionMode;
import com.genecore.api.ExtensionOverrides;
import com.genecore.api.ExtensionReplacementPolicy;
import com.genecore.api.ExtensionState;
import com.genecore.api.ExtensionStatus;
import com.genecore.api.GeneCoreApi;
import com.genecore.api.GenePatch;
import com.genecore.api.GeneSpec;
import com.genecore.api.InheritanceRuleSpec;
import com.genecore.api.MechanicContext;
import com.genecore.api.MechanicOutcome;
import com.genecore.api.MechanicPoint;
import com.genecore.api.MechanicResult;
import com.genecore.api.MechanicWrapper;
import com.genecore.compat.GeneCompatibility;
import com.genecore.compat.GeneCompatibilityRules;
import com.genecore.extension.ExtensionHooks;
import com.genecore.extension.ExtensionPlatform;
import com.genecore.extension.OverrideRegistry;
import com.genecore.foundation.adaptation.SpeciesAdapterRegistry;
import com.genecore.foundation.breeding.GenomeInheritance;
import com.genecore.foundation.expression.ExpressionInput;
import com.genecore.foundation.expression.ExpressionResult;
import com.genecore.foundation.expression.ExpressionService;
import com.genecore.foundation.extension.ExtensionRegistry;
import com.genecore.foundation.gene.GeneAllele;
import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.gene.GeneRegistry;
import com.genecore.foundation.gene.Genome;
import com.genecore.foundation.mutation.MutationRandom;
import com.genecore.foundation.mutation.MutationSource;
import com.genecore.foundation.phenotype.AppearanceAdapterRegistry;
import com.genecore.foundation.phenotype.PhenotypeResolver;
import com.genecore.foundation.phenotype.ResolvedAppearance;
import com.genecore.foundation.phenotype.ResolvedPhenotype;
import com.genecore.foundation.phenotype.SpeciesAppearanceAdapterSpec;
import com.genecore.genecore.MutationRiskEngine;

/** Stage 03 pure-Java checks: unified extension kernel, all eight control modes, lifecycle, gene overrides and live wiring. */
public final class GeneCoreStage03OpenArchitectureLogicTest {
    private static int checks = 0;
    private static final Path ROOT = locateRoot();

    public static void main(String[] args) {
        reset();
        descriptorLifecycleAndValidation();
        mechanismModes();
        deterministicPriorityAndConflictDiagnostics();
        runtimeToggleAndAddonRollback();
        geneOverridePatchDisable();
        inheritedRulesAndHooks();
        appearanceAndMutationWiring();
        speciesAdapterUnification();
        crossAddonGeneCollaboration();
        dataAndMigrationSurface();
        apiCoverageSurface();
        reset();
        System.out.println("Stage 03 Open Architecture Logic: " + checks + " checks passed");
    }

    private static Path locateRoot() {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.exists(p.resolve("src/main/java/com/genecore"))) {
            p = p.getParent();
        }
        if (p == null) {
            throw new IllegalStateException("Cannot locate project root");
        }
        return p;
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Stage 03 check failed: " + message);
        }
    }

    private static void reset() {
        ExtensionPlatform.getInstance().resetForTesting();
        PhenotypeResolver.clearCache();
    }

    private static AddonDescriptor descriptor(String id) {
        return AddonDescriptor.builder(id, "1.0.0").name(id + " Addon").authors("Test").build();
    }

    private static ExtensionDescriptor ext(String id, String owner, String target, int priority) {
        return ExtensionDescriptor.builder(id, owner, "1.0.0").targetSystem(target).priority(priority).build();
    }

    private static void descriptorLifecycleAndValidation() {
        reset();
        ExtensionDescriptor a = ExtensionDescriptor.builder("exta:base", "exta", "1.0.0")
                .targetSystem("mechanic").priority(5).build();
        ExtensionDescriptor b = ExtensionDescriptor.builder("extb:child", "extb", "1.0.0")
                .targetSystem("mechanic").priority(7).dependsOn("exta:base", "1.0.0").build();
        check(ExtensionRegistry.registerAll(List.of(b, a)), "batch registration resolves dependencies regardless of declaration order");
        check(ExtensionRegistry.stateOf("exta:base") == ExtensionState.ACTIVE, "registered extension is ACTIVE");
        check(ExtensionRegistry.status("extb:child") != null
                && ExtensionRegistry.status("extb:child").dependencies().size() == 1, "status exposes dependency metadata");

        ExtensionDescriptor missingDep = ExtensionDescriptor.builder("extc:orphan", "extc", "1.0.0")
                .dependsOn("extd:missing", "1.0.0").build();
        check(!ExtensionRegistry.register(missingDep), "missing required dependency rejects registration");
        check(ExtensionRegistry.status("extc:orphan") == null, "rejected descriptor is not stored");
        check(ExtensionRegistry.diagnostics().stream().anyMatch(d -> d.code().equals("EXTENSION_DEPENDENCY_MISSING")),
                "dependency rejection produces diagnostic");

        ExtensionDescriptor conflict = ExtensionDescriptor.builder("extd:conflict", "extd", "1.0.0")
                .conflictsWith("exta:base").build();
        check(!ExtensionRegistry.register(conflict), "conflicting extension rejects registration");
        check(ExtensionRegistry.diagnostics().stream().anyMatch(d -> d.code().equals("EXTENSION_CONFLICT")),
                "conflict rejection produces diagnostic");

        ExtensionDescriptor incompatible = ExtensionDescriptor.builder("exte:future", "exte", "1.0.0")
                .compatibility("[2.0.0,3.0.0]").build();
        check(!ExtensionRegistry.register(incompatible), "incompatible API range rejects registration");
        check(ExtensionRegistry.diagnostics().stream().anyMatch(d -> d.code().equals("EXTENSION_INCOMPATIBLE")),
                "compatibility rejection produces diagnostic");

        ExtensionDescriptor disabled = ExtensionDescriptor.builder("extf:off", "extf", "1.0.0")
                .enabled(false).build();
        check(ExtensionRegistry.register(disabled), "disabled descriptor is registered in DISABLED state");
        check(ExtensionRegistry.stateOf("extf:off") == ExtensionState.DISABLED, "disabled extension state retained");
        check(ExtensionRegistry.setEnabled("extf:off", true), "disabled extension can be enabled later");
        check(ExtensionRegistry.stateOf("extf:off") == ExtensionState.ACTIVE, "enabled extension becomes ACTIVE");
        check(ExtensionRegistry.setEnabled("extf:off", false), "active extension can be disabled");
        check(ExtensionRegistry.uninstall("extf:off") && !ExtensionRegistry.isRegistered("extf:off"),
                "uninstall removes runtime declaration");
        check(!ExtensionRegistry.register(null), "null descriptor rejected");
    }

    private static void mechanismModes() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        // APPEND: observes/mutates but leaves the default value intact.
        AtomicInteger appended = new AtomicInteger();
        ExtensionDescriptor appendDesc = ext("modes:append", "modes", "mechanic", 10);
        check(ext.control(appendDesc, MechanicPoint.EMBRYO_PREVIEW, ExtensionMode.APPEND, ctx -> {
            appended.incrementAndGet();
            ctx.put("append_seen", true);
            return MechanicResult.pass();
        }), "APPEND control registered");
        MechanicOutcome appendedOutcome = ExtensionHooks.mechanic(MechanicPoint.EMBRYO_PREVIEW, "t", Map.of(), "base");
        check(appendedOutcome.passed() && "base".equals(appendedOutcome.value()) && appended.get() == 1,
                "APPEND leaves default value and runs");

        // MODIFY: changes the working value, lower/default still continue.
        ExtensionDescriptor modifyDesc = ext("modes:modify", "modes", "mechanic", 20);
        check(ext.control(modifyDesc, MechanicPoint.EMBRYO_PREVIEW, ExtensionMode.MODIFY,
                ctx -> { ctx.setValue("modified"); return MechanicResult.pass(); }), "MODIFY control registered");
        MechanicOutcome modifiedOutcome = ExtensionHooks.mechanic(MechanicPoint.EMBRYO_PREVIEW, "t", Map.of(), "base");
        check("modified".equals(modifiedOutcome.value()), "MODIFY updates working value while passing");

        // REPLACE: returning PASS makes the current value final; lower hooks never run.
        reset();
        ext = GeneCoreApi.extensions();
        AtomicInteger lowerRan = new AtomicInteger();
        check(ext.control(ext("modes:highreplace", "modes", "mechanic", 50), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.REPLACE, ctx -> { ctx.setValue("replaced"); return MechanicResult.pass(); }),
                "high REPLACE registered");
        check(ext.control(ext("modes:lowappend", "modes", "mechanic", 10), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.APPEND, ctx -> { lowerRan.incrementAndGet(); return MechanicResult.pass(); }),
                "low APPEND registered");
        MechanicOutcome replacedOutcome = ExtensionHooks.mechanic(MechanicPoint.EMBRYO_PREVIEW, "t", Map.of(), "base");
        check(replacedOutcome.replaced() && "replaced".equals(replacedOutcome.value()) && lowerRan.get() == 0,
                "REPLACE owns mechanism and lower entries are skipped");

        // TAKEOVER: same terminal guarantee, explicit mode.
        reset();
        ext = GeneCoreApi.extensions();
        check(ext.control(ext("modes:takeover", "modes", "mechanic", 30), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.TAKEOVER, ctx -> MechanicResult.replace("taken")), "TAKEOVER registered");
        MechanicOutcome takeoverOutcome = ExtensionHooks.mechanic(MechanicPoint.EMBRYO_PREVIEW, "t", Map.of(), "base");
        check(takeoverOutcome.replaced() && "taken".equals(takeoverOutcome.value()), "TAKEOVER returns owned value");

        // CANCEL: null-hook unconditional cancel and predicate cancel.
        reset();
        ext = GeneCoreApi.extensions();
        check(ext.control(ext("modes:cancel", "modes", "mechanic", 5), MechanicPoint.SAMPLE_EXTRACTION,
                ExtensionMode.CANCEL, null), "unconditional CANCEL registered");
        check(ExtensionHooks.mechanic(MechanicPoint.SAMPLE_EXTRACTION, "t", Map.of(), "base").cancelled(),
                "CANCEL stops mechanism safely");

        reset();
        ext = GeneCoreApi.extensions();
        check(ext.control(ext("modes:cancelpred", "modes", "mechanic", 5), MechanicPoint.SAMPLE_EXTRACTION,
                ExtensionMode.CANCEL, ctx -> "block".equals(ctx.targetId()) ? MechanicResult.cancel()
                        : MechanicResult.pass()), "conditional CANCEL registered");
        check(ExtensionHooks.mechanic(MechanicPoint.SAMPLE_EXTRACTION, "block", Map.of(), "base").cancelled(),
                "conditional CANCEL cancels matching target");
        check(ExtensionHooks.mechanic(MechanicPoint.SAMPLE_EXTRACTION, "allow", Map.of(), "base").passed(),
                "conditional CANCEL passes non-matching target");

        // DISABLE: null-hook disables a point; predicate form disables matching targets only.
        reset();
        ext = GeneCoreApi.extensions();
        check(ext.control(ext("modes:disable", "modes", "mechanic", 50), MechanicPoint.MUTATION_RESULT,
                ExtensionMode.DISABLE, null), "DISABLE registered");
        check(ExtensionHooks.mechanic(MechanicPoint.MUTATION_RESULT, "t", Map.of(), "base").cancelled(),
                "DISABLE stops the mechanism like a kill switch");

        // WRAP: before mutates value, after post-processes final result in reverse order.
        reset();
        ext = GeneCoreApi.extensions();
        List<String> order = new ArrayList<>();
        check(ext.wrap(ext("modes:wrap1", "modes", "mechanic", 10), MechanicPoint.EMBRYO_PREVIEW, new MechanicWrapper() {
            @Override public MechanicResult before(MechanicContext context) {
                order.add("before1");
                context.setValue("wrapped");
                return MechanicResult.pass();
            }
            @Override public Object after(MechanicContext context, Object result) {
                order.add("after1");
                return result + "+w1";
            }
        }), "WRAP 1 registered");
        check(ext.wrap(ext("modes:wrap2", "modes", "mechanic", 20), MechanicPoint.EMBRYO_PREVIEW, new MechanicWrapper() {
            @Override public Object after(MechanicContext context, Object result) {
                order.add("after2");
                return result + "+w2";
            }
        }), "WRAP 2 registered");
        MechanicOutcome wrapped = ExtensionHooks.mechanic(MechanicPoint.EMBRYO_PREVIEW, "t", Map.of(), "base");
        check("wrapped+w1+w2".equals(wrapped.value()), "WRAP after runs in reverse order and transforms final value");
        check(order.equals(List.of("before1", "after1", "after2")), "WRAP phases run in deterministic onion order");

        // FALLBACK: runs only when a higher entry throws; also inline fallback hook.
        reset();
        ext = GeneCoreApi.extensions();
        AtomicInteger fallbackCalls = new AtomicInteger();
        check(ext.control(ext("modes:broken", "modes", "mechanic", 50), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.REPLACE, ctx -> { throw new IllegalStateException("boom"); }), "broken REPLACE registered");
        check(ext.control(ext("modes:fallback", "modes", "mechanic", 1), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.FALLBACK, ctx -> {
                    fallbackCalls.incrementAndGet();
                    return MechanicResult.replace("fallback-value");
                }), "FALLBACK registered");
        MechanicOutcome fallbackOutcome = ExtensionHooks.mechanic(MechanicPoint.EMBRYO_PREVIEW, "t", Map.of(), "base");
        check(fallbackOutcome.replaced() && "fallback-value".equals(fallbackOutcome.value())
                && fallbackCalls.get() == 1, "FALLBACK runs after higher failure");

        reset();
        ext = GeneCoreApi.extensions();
        AtomicInteger inlineFallbackCalls = new AtomicInteger();
        check(ext.control(ext("modes:broken2", "modes", "mechanic", 50), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.REPLACE, ctx -> { throw new IllegalStateException("boom2"); },
                ctx -> { inlineFallbackCalls.incrementAndGet(); return MechanicResult.replace("inline"); }),
                "inline fallback hook registered");
        MechanicOutcome inlineOutcome = ExtensionHooks.mechanic(MechanicPoint.EMBRYO_PREVIEW, "t", Map.of(), "base");
        check(inlineOutcome.replaced() && "inline".equals(inlineOutcome.value())
                && inlineFallbackCalls.get() == 1, "inline fallback replaces failed higher hook");
    }

    private static void deterministicPriorityAndConflictDiagnostics() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        AtomicInteger calls = new AtomicInteger();
        // Same priority: lexicographically smaller extensionId wins, independent of registration order.
        ExtensionDescriptor z = ext("zzz:winner", "zzz", "mechanic", 25);
        ExtensionDescriptor a = ext("aaa:loser", "aaa", "mechanic", 25);
        check(ext.control(z, MechanicPoint.MUTATION_RESULT, ExtensionMode.TAKEOVER,
                ctx -> { calls.incrementAndGet(); return MechanicResult.replace("z"); }), "z registered first");
        check(ext.control(a, MechanicPoint.MUTATION_RESULT, ExtensionMode.TAKEOVER,
                ctx -> { calls.incrementAndGet(); return MechanicResult.replace("a"); }), "a registered second");
        MechanicOutcome outcome = ExtensionHooks.mechanic(MechanicPoint.MUTATION_RESULT, "t", Map.of(), "base");
        check("a".equals(outcome.value()) && calls.get() == 1, "same-priority tie resolves deterministically by extensionId");
        List<OverrideRegistry.MechanicConflict> conflicts = GeneCoreApi.mechanicConflicts();
        check(conflicts.size() == 1 && conflicts.get(0).winnerExtensionId().equals("aaa:loser"),
                "same-priority terminal conflict is reported with deterministic winner");

        // Higher priority wins regardless of id.
        ExtensionDescriptor high = ext("zzz:high", "zzz", "mechanic", 40);
        check(ext.control(high, MechanicPoint.MUTATION_RESULT, ExtensionMode.TAKEOVER,
                ctx -> MechanicResult.replace("high")), "higher priority registered");
        check("high".equals(ExtensionHooks.mechanic(MechanicPoint.MUTATION_RESULT, "t", Map.of(), "base").value()),
                "higher priority beats lexicographic tie");
    }

    private static void runtimeToggleAndAddonRollback() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        ExtensionDescriptor toggle = ext("toggler:hook", "toggler", "mechanic", 15);
        check(ext.control(toggle, MechanicPoint.MUTATION_RESULT, ExtensionMode.REPLACE,
                ctx -> MechanicResult.replace("on")), "toggler registered");
        check("on".equals(ExtensionHooks.mechanic(MechanicPoint.MUTATION_RESULT, "t", Map.of(), "base").value()),
                "enabled extension runs");
        check(GeneCoreApi.setExtensionEnabled("toggler:hook", false), "runtime disable succeeds");
        check(ExtensionRegistry.stateOf("toggler:hook") == ExtensionState.DISABLED, "state is DISABLED");
        check("base".equals(ExtensionHooks.mechanic(MechanicPoint.MUTATION_RESULT, "t", Map.of(), "base").value()),
                "disabled extension does not run");
        check(GeneCoreApi.setExtensionEnabled("toggler:hook", true), "runtime enable succeeds");
        check("on".equals(ExtensionHooks.mechanic(MechanicPoint.MUTATION_RESULT, "t", Map.of(), "base").value()),
                "re-enabled extension runs again");

        // Session staging: typed control + gene override commit through ExtensionPlatform.
        reset();
        ExtensionPlatform platform = ExtensionPlatform.getInstance();
        AtomicInteger committed = new AtomicInteger();
        boolean registered = GeneCoreApi.registerAddon(descriptor("stage3addon"), ctx -> {
            ExtensionDescriptor d = ext("stage3addon:mech", "stage3addon", "mechanic", 60);
            check(ctx.extensions().control(d, MechanicPoint.MUTATION_RESULT, ExtensionMode.TAKEOVER,
                    c -> { committed.incrementAndGet(); return MechanicResult.replace("addon"); }),
                    "addon stages typed control");
        });
        check(registered, "addon registered");
        platform.freeze();
        check(ExtensionRegistry.stateOf("stage3addon:mech") == ExtensionState.ACTIVE,
                "addon extension committed active; diags=" + GeneCoreApi.diagnostics());
        check("addon".equals(ExtensionHooks.mechanic(MechanicPoint.MUTATION_RESULT, "t", Map.of(), "base").value())
                && committed.get() == 1, "staged control actually executes after freeze");

        // Rejected addon must not leak descriptors or hooks into global registries.
        reset();
        platform = ExtensionPlatform.getInstance();
        check(GeneCoreApi.registerAddon(descriptor("badstage3"), ctx -> {
            ctx.extensions().control(ext("badstage3:mech", "badstage3", "mechanic", 70),
                    MechanicPoint.MUTATION_RESULT, ExtensionMode.TAKEOVER,
                    c -> MechanicResult.replace("leak"));
            ctx.report(com.genecore.api.Diagnostic.error("TEST_REJECT", "badstage3", "forced rejection"));
        }), "bad addon queued");
        platform.freeze();
        check(!ExtensionRegistry.isRegistered("badstage3:mech"), "rejected addon descriptors rolled back");
        check("base".equals(ExtensionHooks.mechanic(MechanicPoint.MUTATION_RESULT, "t", Map.of(), "base").value()),
                "rejected addon hook does not execute");
    }

    private static void geneOverridePatchDisable() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        check(GeneRegistry.size() == 50, "core baseline starts at 50 genes");

        GeneSpec replacement = GeneSpec.builder("glow", "physical")
                .sourceSpecies("genecore:engineered")
                .effect("attribute", "movement_speed", 0.75f, "stage03 replacement")
                .build();
        ExtensionDescriptor replaceDesc = ext("genemod:replace_glow", "genemod", "gene", 10);
        check(ext.replaceGene(replaceDesc, replacement), "core gene replacement succeeds via public API");
        GeneDefinition glow = GeneRegistry.get("glow");
        check(glow != null && glow.effects().stream().anyMatch(e -> "movement_speed".equals(e.target())
                && Math.abs(e.amount() - 0.75f) < 1e-6), "replacement is authoritative in GeneRegistry");
        ExpressionInput input = ExpressionInput.of("minecraft:cow", new Genome(List.of(new GeneAllele("glow", false))),
                "adult", 1.0f);
        ResolvedPhenotype phenotype = PhenotypeResolver.resolve(input, ExpressionService.evaluate(input));
        check(phenotype.attribute("movement_speed") != null, "gene replacement flows through phenotype resolution");

        // Patch: additive conflicts/traits/effects on an existing gene.
        GenePatch patch = GenePatch.builder("cow_hide")
                .addConflict("swift")
                .addEffect("attribute", "armor", 0.25f, "stage03 patch")
                .addAppearanceTrait("armor")
                .build();
        ExtensionDescriptor patchDesc = ext("genemod:patch_cow_hide", "genemod", "gene", 10);
        check(ext.patchGene(patchDesc, patch), "gene patch succeeds");
        GeneDefinition patched = GeneRegistry.get("cow_hide");
        check(patched.conflicts().contains("swift") && patched.effects().stream()
                .anyMatch(e -> "armor".equals(e.target())), "patch modifies same registry entry");
        check(GeneCompatibilityRules.relation("cow_hide", "swift") == GeneCompatibility.CONFLICT,
                "patched conflict is live in compatibility rules");
        check(patched.appearanceTraits().contains("armor"), "patch adds appearance trait");
        ExpressionInput patchedInput = ExpressionInput.of("minecraft:cow",
                new Genome(List.of(new GeneAllele("cow_hide", false))), "adult", 1.0f);
        ResolvedPhenotype patchedPhenotype = PhenotypeResolver.resolve(patchedInput,
                ExpressionService.evaluate(patchedInput));
        check(patchedPhenotype.hasAbility("armor") || patchedPhenotype.attribute("armor") != null
                || patchedPhenotype.appearance().hasTrait("armor"), "patched effect appears in resolved phenotype");

        // Disable hides the gene from expression/mutation; reset restores baseline.
        ExtensionDescriptor disableDesc = ext("genemod:disable_swift", "genemod", "gene", 10);
        check(ext.disableGene(disableDesc, "swift"), "gene disable succeeds");
        check(GeneRegistry.get("swift") == null && GeneRegistry.isDisabled("swift"), "disabled gene invisible");
        ExpressionInput disabledInput = ExpressionInput.of("minecraft:cow",
                new Genome(List.of(new GeneAllele("swift", false))), "adult", 1.0f);
        ExpressionResult disabledExpr = ExpressionService.evaluate(disabledInput);
        check(!disabledExpr.activeGenes().contains("swift"), "disabled gene is not expressed");
        check(GeneRegistry.enableGene("swift") && GeneRegistry.get("swift") != null, "enable restores gene");

        // Policy and owner protections.
        ExtensionDescriptor additiveOnly = ExtensionDescriptor.builder("genemod:addonly", "genemod", "1.0.0")
                .targetSystem("gene").replacementPolicy(ExtensionReplacementPolicy.ADDITIVE_ONLY).build();
        check(!ext.replaceGene(additiveOnly, GeneSpec.builder("glow", "physical").build()),
                "ADDITIVE_ONLY cannot replace a gene");
        check(!ext.control(additiveOnly, MechanicPoint.MUTATION_RESULT, ExtensionMode.TAKEOVER,
                c -> MechanicResult.replace("denied")), "ADDITIVE_ONLY cannot register TAKEOVER");
        check(!ext.disableGene(ext("genecore:bad", "genecore", "gene", 1), "glow"),
                "core owner cannot use extension override API");
        reset();
        check(GeneRegistry.size() == 50 && !GeneRegistry.isDisabled("swift")
                && GeneRegistry.get("glow").effects().size() >= 2, "reset restores complete core baseline");
    }

    private static void inheritedRulesAndHooks() {
        reset();
        ExtensionPlatform platform = ExtensionPlatform.getInstance();
        check(GeneCoreApi.registerAddon(descriptor("inheritaddon"), ctx -> {
            ctx.registerSpecies(com.genecore.api.SpeciesSpec.builder("inheritaddon:griffin",
                    "inheritaddon:griffin").defaultGene("glow").build());
            ctx.registerInheritanceRule(new InheritanceRuleSpec("inheritaddon:griffin_glow",
                    "", Set.of("inheritaddon:griffin"), Set.of("glow"), "default", 0.5f, ""));
            ExtensionDescriptor chanceHook = ext("inheritaddon:chance", "inheritaddon", "inheritance", 40);
            ctx.extensions().control(chanceHook, MechanicPoint.INHERITANCE_CHANCE, ExtensionMode.MODIFY, mc -> {
                if ("glow".equals(mc.get("geneId"))) {
                    mc.setValue(1.0D);
                }
                return MechanicResult.pass();
            });
        }), "inherit addon queued");
        platform.freeze();
        check(platform.effectiveInheritanceChance(0.5f, "inheritaddon:griffin", "glow", "default") == 1.0f,
                "InheritanceRuleSpec chance delta is applied by live resolver; value="
                        + platform.effectiveInheritanceChance(0.5f, "inheritaddon:griffin", "glow", "default")
                        + " rules=" + platform.matchingInheritanceRules("inheritaddon:griffin", "glow", "default")
                        + " diags=" + GeneCoreApi.diagnostics());
        Genome parent = new Genome(List.of(new GeneAllele("glow", false)));
        GenomeInheritance.Offspring offspring = GenomeInheritance.inherit("minecraft:cow", parent, Genome.empty(),
                () -> 0.99D, MutationSource.BREEDING);
        check(offspring.genome().hasGene("glow"), "INHERITANCE_CHANCE hook overrides core species inheritance probability");

        // Full offspring result can be replaced by a TAKEOVER extension.
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        Genome forced = new Genome(List.of(new GeneAllele("giant", false)));
        check(ext.control(ext("inheritforce:result", "inheritforce", "inheritance", 50),
                MechanicPoint.INHERITANCE_RESULT, ExtensionMode.TAKEOVER,
                mc -> MechanicResult.replace(new GenomeInheritance.Offspring(forced, false, "", 1))),
                "INHERITANCE_RESULT takeover registered");
        GenomeInheritance.Offspring replaced = GenomeInheritance.inherit("minecraft:cow", parent, Genome.empty(),
                MutationRandom.ALWAYS_FAIL, MutationSource.BREEDING);
        check(replaced.genome().hasGene("giant"), "INHERITANCE_RESULT replacement flows through live inheritance path");
    }

    private static void appearanceAndMutationWiring() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        // Mutation chance hook changes real chanceForSource.
        check(ext.control(ext("mutchance:high", "mutchance", "mutation", 50), MechanicPoint.MUTATION_CHANCE,
                ExtensionMode.REPLACE, ctx -> MechanicResult.replace(0.75D)), "MUTATION_CHANCE registered");
        check(Math.abs(MutationRiskEngine.chanceForSource(MutationRiskEngine.SOURCE_BREEDING) - 0.75D) < 1e-9,
                "mutation chance hook flows into MutationRiskEngine");

        // APPEARANCE_ADAPTATION replacement is used by AppearanceResolver.
        reset();
        ext = GeneCoreApi.extensions();
        SpeciesAppearanceAdapterSpec custom = new SpeciesAppearanceAdapterSpec("custom:test_mob", 4,
                Set.of(com.genecore.foundation.phenotype.AppearanceLayerSpec.CAP_TINT),
                0xFF010203, 0xFF040506, 0xFF070809, List.of());
        check(ext.control(ext("appadapt:replace", "appadapt", "appearance", 50),
                MechanicPoint.APPEARANCE_ADAPTATION, ExtensionMode.REPLACE,
                ctx -> MechanicResult.replace(custom)), "APPEARANCE_ADAPTATION registered");
        ExpressionInput input = ExpressionInput.of("minecraft:cow", Genome.empty(), "adult", 1.0f);
        ResolvedPhenotype phenotype = PhenotypeResolver.resolve(input, ExpressionService.evaluate(input));
        ResolvedAppearance appearance = phenotype.appearance();
        check(appearance.adapterId().equals("custom:test_mob") && appearance.adapterVersion() == 4,
                "appearance adaptation hook replaces resolved adapter");
    }

    private static void speciesAdapterUnification() {
        reset();
        ExtensionPlatform platform = ExtensionPlatform.getInstance();
        check(GeneCoreApi.registerAddon(descriptor("foxaddon"), ctx -> {
            com.genecore.api.SpeciesAdapterSpec adapter = com.genecore.api.SpeciesAdapterSpec
                    .builder("foxaddon:fox")
                    .capabilities(Set.of(com.genecore.api.SpeciesAdapterSpec.CAP_BREEDING,
                            com.genecore.api.SpeciesAdapterSpec.CAP_SAMPLING))
                    .species(com.genecore.api.SpeciesSpec.builder("foxaddon:fox", "foxaddon:fox")
                            .defaultGene("glow").build())
                    .abilityAdapter(com.genecore.foundation.ability.SpeciesAbilityAdapterSpec
                            .allAbilities("foxaddon:fox"))
                    .appearanceAdapter(new SpeciesAppearanceAdapterSpec("foxaddon:fox", 2,
                            Set.of(com.genecore.foundation.phenotype.AppearanceLayerSpec.CAP_TINT),
                            0xFF112233, 0xFF445566, 0xFF778899, List.of()))
                    .build();
            ExtensionDescriptor desc = ext("foxaddon:adapter", "foxaddon", "species", 20);
            check(ctx.registerSpeciesAdapter(desc, adapter), "unified species adapter staged");
        }), "fox addon queued");
        check(GeneCoreApi.registerAddon(descriptor("foxextra"), ctx -> {
            com.genecore.api.SpeciesAdapterSpec extra = com.genecore.api.SpeciesAdapterSpec
                    .builder("foxaddon:fox")
                    .capability(com.genecore.api.SpeciesAdapterSpec.CAP_PRODUCTION)
                    .capability(com.genecore.api.SpeciesAdapterSpec.CAP_INTERACTION)
                    .build();
            ExtensionDescriptor desc = ext("foxextra:capabilities", "foxextra", "species", 10);
            check(ctx.registerSpeciesAdapter(desc, extra), "collaborating capability adapter staged");
        }), "fox extra addon queued");
        platform.freeze();
        check(GeneCoreApi.diagnostics().stream().noneMatch(d -> d.isError()),
                "species adapter addons commit without errors: " + GeneCoreApi.diagnostics());
        check(SpeciesAdapterRegistry.isSupported("foxaddon:fox"), "unified species registry advertises entity");
        Set<String> caps = SpeciesAdapterRegistry.capabilities("foxaddon:fox");
        check(caps.contains(com.genecore.api.SpeciesAdapterSpec.CAP_BREEDING)
                && caps.contains(com.genecore.api.SpeciesAdapterSpec.CAP_PRODUCTION)
                && caps.contains(com.genecore.api.SpeciesAdapterSpec.CAP_ABILITY)
                && caps.contains(com.genecore.api.SpeciesAdapterSpec.CAP_APPEARANCE),
                "two addons' capabilities merge deterministically");
        SpeciesAdapterRegistry.Resolved resolved = SpeciesAdapterRegistry.resolve("foxaddon:fox");
        check(resolved != null && resolved.species() != null
                && resolved.species().defaultGenes().contains("glow"), "unified adapter resolves species defaults");
        check(resolved.abilityAdapter() != null && resolved.appearanceAdapter() != null,
                "unified adapter contributes ability and appearance adapters");
        check(AppearanceAdapterRegistry.isRegistered("foxaddon:fox"), "appearance adapter reaches runtime registry");
        check(platform.speciesSpecForEntity("foxaddon:fox").isPresent()
                && ExtensionPlatform.isSpeciesSupported("foxaddon:fox"),
                "third-party species is live for growth/species support");
    }

    private static void crossAddonGeneCollaboration() {
        reset();
        ExtensionPlatform platform = ExtensionPlatform.getInstance();
        check(GeneCoreApi.registerAddon(descriptor("collaba"), ctx -> {
            check(ctx.registerGene(GeneSpec.builder("collaba:collab_gene", "physical")
                    .sourceSpecies("minecraft:wolf")
                    .effect("attribute", "movement_speed", 0.25f, "from collabA")
                    .build()), "addon A registers new gene");
        }), "collab A queued");
        check(GeneCoreApi.registerAddon(AddonDescriptor.builder("collabb", "1.0.0").name("collab B")
                .authors("Test").dependsOn("collaba").build(), ctx -> {
            ExtensionDescriptor patchDesc = ext("collabb:patch_collab_gene", "collabb", "gene", 30);
            check(ctx.extensions().patchGene(patchDesc, GenePatch.builder("collaba:collab_gene")
                    .addEffect("attribute", "armor", 0.10f, "from collabB")
                    .addAppearanceTrait("glow")
                    .build()), "addon B patches gene created by addon A");
            ExtensionDescriptor effectDesc = ext("collabb:effect_collab_gene", "collabb", "gene", 30);
            check(ctx.extensions().patchGene(effectDesc, GenePatch.builder("collaba:collab_gene")
                    .addConflict("swift").build()), "addon B adds conflict rule");
        }), "collab B queued");
        platform.freeze();
        check(GeneCoreApi.diagnostics().stream().noneMatch(d -> d.isError()),
                "cross-addon collaboration commits cleanly: " + GeneCoreApi.diagnostics());
        GeneDefinition definition = GeneRegistry.get("collaba:collab_gene");
        check(definition != null && definition.effects().stream().anyMatch(e -> "movement_speed".equals(e.target()))
                && definition.effects().stream().anyMatch(e -> "armor".equals(e.target())),
                "effects from both addons combine on one gene definition");
        check(definition.appearanceTraits().contains("glow") && definition.conflicts().contains("swift"),
                "patch contributions from addon B are visible on addon A's gene");
        check("collabb".equals(GeneRegistry.ownerOf("collaba:collab_gene")), "source owner tracked after patch");
        ExpressionInput input = ExpressionInput.of("minecraft:wolf",
                new Genome(List.of(new GeneAllele("collaba:collab_gene", false))), "adult", 1.0f);
        ResolvedPhenotype phenotype = PhenotypeResolver.resolve(input, ExpressionService.evaluate(input));
        check(phenotype.attribute("movement_speed") != null && phenotype.attribute("armor") != null,
                "combined gene effects express through unified phenotype pipeline");
        check(phenotype.appearance().expressedTraits().contains("glow"),
                "addon B's appearance patch reaches appearance resolution");
    }

    private static void dataAndMigrationSurface() {
        reset();
        ExtensionDataType<String> type = new ExtensionDataType<>() {
            @Override public String id() { return "dataaddon:note"; }
            @Override public int currentVersion() { return 2; }
            @Override public com.genecore.api.ValidationResult validate(String value) {
                return value == null || value.isBlank() ? com.genecore.api.ValidationResult.fail("EMPTY", "blank")
                        : com.genecore.api.ValidationResult.OK;
            }
            @Override public com.google.gson.JsonObject encode(String value) {
                com.google.gson.JsonObject json = new com.google.gson.JsonObject();
                json.addProperty("text", value);
                return json;
            }
            @Override public String decode(com.google.gson.JsonObject payload) {
                return payload.get("text").getAsString();
            }
            @Override public com.google.gson.JsonObject migrate(int fromVersion, com.google.gson.JsonObject oldPayload) {
                if (fromVersion == 1) {
                    com.google.gson.JsonObject next = new com.google.gson.JsonObject();
                    next.addProperty("text", "v2:" + oldPayload.get("text").getAsString());
                    return next;
                }
                return oldPayload;
            }
        };
        check(GeneCoreApi.registerAddon(descriptor("dataaddon"), ctx -> ctx.registerDataType(type)),
                "data addon queued");
        ExtensionPlatform.getInstance().freeze();
        check(GeneCoreApi.data().put("dataaddon:note", "k1", "hello").valid(), "custom data type stores value");
        check("hello".equals(GeneCoreApi.data().get("dataaddon:note", "k1").orElse("")),
                "custom data type reads value");
        com.google.gson.JsonObject exported = GeneCoreApi.data().exportData();
        check(exported.has("data") && exported.getAsJsonObject("data").has("dataaddon:note"),
                "custom data type exports JSON envelope");
        com.google.gson.JsonObject old = new com.google.gson.JsonObject();
        com.google.gson.JsonObject root = new com.google.gson.JsonObject();
        root.addProperty("format_version", 1);
        com.google.gson.JsonObject data = new com.google.gson.JsonObject();
        com.google.gson.JsonObject entry = new com.google.gson.JsonObject();
        com.google.gson.JsonObject payload = new com.google.gson.JsonObject();
        payload.addProperty("text", "legacy");
        entry.addProperty("version", 1);
        entry.add("payload", payload);
        data.add("dataaddon:note", new com.google.gson.JsonObject());
        data.getAsJsonObject("dataaddon:note").add("old", entry);
        root.add("data", data);
        com.genecore.api.DataService.ImportResult imported = GeneCoreApi.data().importData(root);
        check(imported.loaded() == 1 && imported.migrated() == 1, "custom data import runs version migration");
        check("v2:legacy".equals(GeneCoreApi.data().get("dataaddon:note", "old").orElse("")),
                "migrated payload is stored and readable");
        // Unknown data type/version must be rejected safely (no crash, no partial garbage).
        old.add("unknown", payload);
        check(!GeneCoreApi.data().put("unknown:type", "k", "v").valid(), "unknown data type rejected");
    }

    private static void apiCoverageSurface() {
        // Every public mechanism point must have a live call site in src/main/java (no declare-only points).
        List<String> missing = new ArrayList<>();
        for (MechanicPoint point : MechanicPoint.values()) {
            String needle = "MechanicPoint." + point.name();
            boolean found = false;
            try (java.util.stream.Stream<Path> walk = Files.walk(ROOT.resolve("src/main/java/com/genecore"))) {
                for (Path path : walk.filter(p -> p.toString().endsWith(".java")).toList()) {
                    String text = Files.readString(path, StandardCharsets.UTF_8);
                    if (path.getFileName().toString().equals("MechanicPoint.java")
                            || path.getFileName().toString().equals("GeneCoreApi.java")) {
                        continue;
                    }
                    if (text.contains(needle)) {
                        found = true;
                        break;
                    }
                }
            } catch (java.io.IOException ex) {
                throw new AssertionError(ex);
            }
            if (!found) {
                missing.add(point.name());
            }
        }
        check(missing.isEmpty(), "every MechanicPoint has a live call site (missing=" + missing + ")");
        check(GeneCoreApi.extensionPoints().size() == MechanicPoint.values().length,
                "extensionPoints exposes the complete stable point list");
        check(GeneCoreApi.extensionStatuses() != null && GeneCoreApi.extensionDiagnostics() != null
                && GeneCoreApi.mechanicConflicts() != null, "diagnostic APIs are callable");
    }
}
