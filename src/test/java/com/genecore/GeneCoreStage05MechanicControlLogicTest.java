package com.genecore;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import com.genecore.api.AddonContext;
import com.genecore.api.AddonDescriptor;
import com.genecore.api.ExtensionDescriptor;
import com.genecore.api.ExtensionMode;
import com.genecore.api.ExtensionOverrides;
import com.genecore.api.GeneCoreApi;
import com.genecore.api.MechanicConflictPolicy;
import com.genecore.api.MechanicContext;
import com.genecore.api.MechanicControlOptions;
import com.genecore.api.MechanicControlState;
import com.genecore.api.MechanicControllerInfo;
import com.genecore.api.MechanicDiagnostic;
import com.genecore.api.MechanicFailurePolicy;
import com.genecore.api.MechanicOutcome;
import com.genecore.api.MechanicPoint;
import com.genecore.api.MechanicResult;
import com.genecore.api.MechanicStatus;
import com.genecore.api.MechanicTraceStep;
import com.genecore.api.MechanicWrapper;
import com.genecore.api.TextureTarget;
import com.genecore.compat.GeneCompatibility;
import com.genecore.compat.GeneCompatibilityRules;
import com.genecore.extension.ExtensionHooks;
import com.genecore.extension.ExtensionPlatform;
import com.genecore.extension.OverrideRegistry;
import com.genecore.extension.Stage05ReviewFixTestSupport;
import com.genecore.foundation.breeding.GenomeInheritance;
import com.genecore.foundation.extension.ContributionRegistry;
import com.genecore.foundation.extension.ExtensionRegistry;
import com.genecore.foundation.expression.ExpressionCache;
import com.genecore.foundation.expression.ExpressionInput;
import com.genecore.foundation.expression.ExpressionResult;
import com.genecore.foundation.expression.ExpressionService;
import com.genecore.foundation.gene.GeneAllele;
import com.genecore.foundation.gene.Genome;
import com.genecore.foundation.mutation.MutationRandom;
import com.genecore.foundation.mutation.MutationSource;
import com.genecore.foundation.phenotype.AppearanceAdapterRegistry;
import com.genecore.foundation.phenotype.AppearanceResolver;
import com.genecore.foundation.phenotype.PhenotypeCache;
import com.genecore.foundation.phenotype.PhenotypeResolver;
import com.genecore.foundation.phenotype.ResolvedAppearance;
import com.genecore.foundation.phenotype.ResolvedPhenotype;
import com.genecore.foundation.phenotype.SpeciesAppearanceAdapterSpec;
import com.genecore.genecore.EmbryoEditorPreview;
import com.genecore.genecore.Gene;
import com.genecore.genecore.GeneCatalog;
import com.genecore.genecore.MutationRiskEngine;
import com.genecore.genecore.SampleExtractionLogic;
import com.genecore.genecore.Stage05SampleExtractionTestSupport;
import com.genecore.machine.AbstractMachineBlockEntity;
import com.genecore.machine.Stage05MachineTestSupport;

/**
 * Stage 05 pure-Java acceptance checks for the unified mechanic control system: eight control
 * modes, execution context/result metadata, deterministic priority/conflict resolution, explicit
 * options (priority/dependsOn/conflicts/replaces/failure policy), exception isolation/fallback,
 * recursion protection, lazy original implementation, lifecycle integration, controller
 * queries/diagnostics, compiled snapshot cache, legacy compatibility and concurrency.
 */
public final class GeneCoreStage05MechanicControlLogicTest {
    private static final Path ROOT = locateRoot();
    private static int checks = 0;

    public static void main(String[] args) throws Exception {
        reset();
        appendModifyAndTraceMetadata();
        replaceVsTakeoverSemantics();
        cancelDisableWrapAndFallback();
        exceptionIsolationAndFailurePolicies();
        deterministicPriorityAndTieResolution();
        conflictPoliciesAndExplicitReplacement();
        explicitDependencyAndOptionPriority();
        lazyOriginalImplementationAndRecursionGuard();
        lifecycleDisableEnableUninstallReregister();
        contributionToggleAndTransactionRollback();
        controllerQueriesAndDiagnostics();
        allMechanicPointsExecutableAndWired();
        compiledSnapshotCachePerformanceAndBoundedTrace();
        legacyMechanicCompatibility();
        concurrentExecutionConsistency();
        serverClientIsolationSourceCheck();
        failClosedCallSiteIntegration();
        failedReplaceDoesNotRunLowerTerminal();
        failedReplaceRecoveryOrder();
        registerControlRejectsWrap();
        wrapperDependencyDiagnostics();
        lazyOriginalWithWrapperAndSuccessfulReplace();
        structuredOverrideRollbackOnRegistrationFailure();
        lazyCallSitesSkipOriginalOnTakeover();
        snapshotRestoresCountersAndDiagnosticSequence();
        preFailureConflictReportsDependencyInactiveWrapper();
        sampleExtractionLazyOriginalInvocationCounts();
        legacyIntMechanicFailedNeverReturnsBase();
        reset();
        System.out.println("Stage 05 Mechanic Control Logic: " + checks + " checks passed");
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
            throw new AssertionError("Stage 05 check failed: " + message);
        }
    }

    private static void reset() {
        ExtensionPlatform.getInstance().resetForTesting();
        PhenotypeResolver.clearCache();
        ExpressionCache.shared().clear();
        PhenotypeCache.shared().clear();
    }

    private static ExtensionDescriptor ext(String id, String owner, int priority) {
        return ExtensionDescriptor.builder(id, owner, "1.0.0").targetSystem("mechanic").priority(priority).build();
    }

    private static AddonDescriptor addon(String id) {
        return AddonDescriptor.builder(id, "1.0.0").name(id + " Addon").authors("Test").build();
    }

    private static MechanicOutcome run(MechanicPoint point, String base) {
        return ExtensionHooks.mechanic(point, "target", Map.of("test", true), base);
    }

    private static void appendModifyAndTraceMetadata() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        AtomicInteger appendCalls = new AtomicInteger();
        AtomicInteger modifyCalls = new AtomicInteger();
        check(ext.control(ext("order:append", "order", 10), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.APPEND, ctx -> {
                    appendCalls.incrementAndGet();
                    ctx.put("append_seen", true);
                    return MechanicResult.pass();
                }), "APPEND registers");
        check(ext.control(ext("order:modify", "order", 20), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.MODIFY, ctx -> {
                    modifyCalls.incrementAndGet();
                    return MechanicResult.modified("modified");
                }), "MODIFY registers");

        MechanicOutcome outcome = run(MechanicPoint.EMBRYO_PREVIEW, "base");
        check(outcome.status() == MechanicStatus.MODIFIED, "APPEND+MODIFY outcome status MODIFIED");
        check("modified".equals(outcome.value()), "MODIFY changes working value");
        check(appendCalls.get() == 1 && modifyCalls.get() == 1, "both APPEND and MODIFY execute");
        check(outcome.modifiers().contains("order:modify"), "MODIFY recorded as modifier source");
        check(outcome.trace().stream().anyMatch(s -> s.extensionId().equals("order:append"))
                && outcome.trace().stream().anyMatch(s -> s.extensionId().equals("order:modify")),
                "outcome trace records all executed contribution sources");
        check(outcome.defaultCalled(), "default participates without terminal owner");
        check(outcome.allowLowerContributions(), "normal pipeline allows lower contributions");
        check(!outcome.failed() && !outcome.trace().isEmpty(), "outcome carries non-empty execution trace");
        check(outcome.trace().stream().anyMatch(s -> s.phase() == com.genecore.api.MechanicExecutionPhase.CREATED)
                && outcome.trace().stream().anyMatch(s -> s.phase() == com.genecore.api.MechanicExecutionPhase.COMPLETED),
                "trace contains CREATED and COMPLETED phases");
        check(outcome.trace().stream().anyMatch(s -> s.extensionId().equals("order:append")
                && s.mode() == ExtensionMode.APPEND
                && s.phase() == com.genecore.api.MechanicExecutionPhase.CONTRIBUTION),
                "trace identifies APPEND contributor and phase");
        check(GeneCoreApi.mechanicTrace().stream().anyMatch(s -> s.point() == MechanicPoint.EMBRYO_PREVIEW),
                "global mechanic trace records executed point");
        MechanicTraceStep completed = outcome.trace().stream()
                .filter(s -> s.phase() == com.genecore.api.MechanicExecutionPhase.COMPLETED)
                .findFirst().orElse(null);
        check(completed != null && "order".equals(completed.ownerModId()),
                "COMPLETED trace records actual owner mod id instead of hardcoded value");
        check(!MechanicControlOptions.defaults().hasExplicitConstraints(),
                "default options report no explicit constraints");
        check(MechanicControlOptions.builder().failurePolicy(MechanicFailurePolicy.FAIL_CLOSED).build()
                .hasExplicitConstraints(), "failurePolicy is included in hasExplicitConstraints");
    }

    private static void replaceVsTakeoverSemantics() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        AtomicInteger lowerRan = new AtomicInteger();
        AtomicInteger wrapBefore = new AtomicInteger();
        AtomicInteger wrapAfter = new AtomicInteger();
        check(ext.control(ext("sem:replace", "sem", 30), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.REPLACE, ctx -> {
                    ctx.setValue("replaced");
                    return MechanicResult.pass();
                }), "REPLACE registers");
        check(ext.control(ext("sem:lower", "sem", 10), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.APPEND, ctx -> {
                    lowerRan.incrementAndGet();
                    return MechanicResult.pass();
                }), "lower APPEND registers");
        check(ext.wrap(ext("sem:wrap", "sem", 40), MechanicPoint.EMBRYO_PREVIEW, new MechanicWrapper() {
            @Override public MechanicResult before(MechanicContext context) {
                wrapBefore.incrementAndGet();
                return MechanicResult.pass();
            }
            @Override public Object after(MechanicContext context, Object result) {
                wrapAfter.incrementAndGet();
                return result + "+wrap";
            }
        }), "wrapper around REPLACE registers");
        MechanicOutcome replaced = run(MechanicPoint.EMBRYO_PREVIEW, "base");
        check(replaced.status() == MechanicStatus.REPLACED && replaced.replaced(),
                "REPLACE outcome status REPLACED");
        check("replaced+wrap".equals(replaced.value()), "REPLACE owns value and wrappers still post-process");
        check(lowerRan.get() == 0, "REPLACE skips lower contributions");
        check(wrapBefore.get() == 1 && wrapAfter.get() == 1, "WRAP before/after both participate in REPLACE");
        check(!replaced.defaultCalled() && !replaced.allowLowerContributions(),
                "REPLACE does not invoke default and disallows lower contributions");
        check("sem:replace".equals(replaced.executor()), "REPLACE reports actual executor");

        reset();
        ext = GeneCoreApi.extensions();
        AtomicInteger lowerTakeover = new AtomicInteger();
        AtomicInteger wrapTakeover = new AtomicInteger();
        check(ext.control(ext("sem:takeover", "sem", 30), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.TAKEOVER, ctx -> MechanicResult.takeover("taken")), "TAKEOVER registers");
        check(ext.control(ext("sem:lower2", "sem", 10), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.APPEND, ctx -> {
                    lowerTakeover.incrementAndGet();
                    return MechanicResult.pass();
                }), "lower APPEND under TAKEOVER registers");
        check(ext.wrap(ext("sem:wrap2", "sem", 99), MechanicPoint.EMBRYO_PREVIEW, new MechanicWrapper() {
            @Override public Object after(MechanicContext context, Object result) {
                wrapTakeover.incrementAndGet();
                return result + "+should-not-run";
            }
        }), "wrapper under TAKEOVER registers");
        MechanicOutcome takeover = run(MechanicPoint.EMBRYO_PREVIEW, "base");
        check(takeover.status() == MechanicStatus.TAKEN_OVER && takeover.takenOver(),
                "TAKEOVER outcome status TAKEN_OVER");
        check("taken".equals(takeover.value()), "TAKEOVER value is exclusive");
        check(lowerTakeover.get() == 0 && wrapTakeover.get() == 0,
                "TAKEOVER suppresses lower contributions and wrappers");
        check(!takeover.defaultCalled() && !takeover.allowLowerContributions(),
                "TAKEOVER never invokes default or lowers");
        check("sem:takeover".equals(takeover.executor()), "TAKEOVER reports actual executor");
        check(takeover.trace().stream().anyMatch(s -> s.extensionId().equals("sem:lower2")
                && s.status() == MechanicStatus.DISABLED), "suppressed participants are visible in trace");
    }

    private static void cancelDisableWrapAndFallback() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        AtomicInteger afterCancel = new AtomicInteger();
        check(ext.control(ext("mode:cancel", "mode", 5), MechanicPoint.SAMPLE_EXTRACTION,
                ExtensionMode.CANCEL, null), "null-hook CANCEL registers");
        check(ext.control(ext("mode:aftercancel", "mode", 1), MechanicPoint.SAMPLE_EXTRACTION,
                ExtensionMode.APPEND, ctx -> {
                    afterCancel.incrementAndGet();
                    return MechanicResult.pass();
                }), "lower append under cancel registers");
        MechanicOutcome cancelled = run(MechanicPoint.SAMPLE_EXTRACTION, "base");
        check(cancelled.status() == MechanicStatus.CANCELLED && cancelled.cancelled(),
                "CANCEL status CANCELLED");
        check(afterCancel.get() == 0, "CANCEL stops lower contributions");
        check(!cancelled.defaultCalled(), "CANCEL skips default");

        reset();
        ext = GeneCoreApi.extensions();
        check(ext.control(ext("mode:disable", "mode", 5), MechanicPoint.MUTATION_RESULT,
                ExtensionMode.DISABLE, null), "null-hook DISABLE registers");
        MechanicOutcome disabled = run(MechanicPoint.MUTATION_RESULT, "base");
        check(disabled.status() == MechanicStatus.DISABLED && disabled.disabled(),
                "DISABLE status DISABLED");
        check(disabled.cancelled(), "DISABLE keeps legacy cancelled() compatibility");

        reset();
        ext = GeneCoreApi.extensions();
        List<String> order = new ArrayList<>();
        check(ext.wrap(ext("mode:w1", "mode", 10), MechanicPoint.EMBRYO_PREVIEW, new MechanicWrapper() {
            @Override public MechanicResult before(MechanicContext context) {
                order.add("before1");
                context.setValue("wrapped");
                return MechanicResult.pass();
            }
            @Override public Object after(MechanicContext context, Object result) {
                order.add("after1");
                return result + "+w1";
            }
        }), "wrapper 1 registers");
        check(ext.wrap(ext("mode:w2", "mode", 20), MechanicPoint.EMBRYO_PREVIEW, new MechanicWrapper() {
            @Override public Object after(MechanicContext context, Object result) {
                order.add("after2");
                return result + "+w2";
            }
        }), "wrapper 2 registers");
        MechanicOutcome wrapped = run(MechanicPoint.EMBRYO_PREVIEW, "base");
        check("wrapped+w1+w2".equals(wrapped.value()), "WRAP onion result correct");
        check(order.equals(List.of("before1", "after1", "after2")), "WRAP before forward, after reverse");

        reset();
        ext = GeneCoreApi.extensions();
        AtomicInteger fallbackCalls = new AtomicInteger();
        check(ext.control(ext("mode:broken", "mode", 50), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.REPLACE, ctx -> { throw new IllegalStateException("boom"); }),
                "throwing REPLACE registers");
        check(ext.control(ext("mode:fallback", "mode", 1), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.FALLBACK, ctx -> {
                    fallbackCalls.incrementAndGet();
                    return MechanicResult.replace("fallback-value");
                }), "explicit FALLBACK registers");
        MechanicOutcome fallback = run(MechanicPoint.EMBRYO_PREVIEW, "base");
        check(fallback.status() == MechanicStatus.FALLBACK && fallback.fallbackTriggered(),
                "failed REPLACE triggers explicit FALLBACK status");
        check("fallback-value".equals(fallback.value()) && fallbackCalls.get() == 1,
                "FALLBACK hook runs once with expected result");
        check("mode:fallback".equals(fallback.executor()), "FALLBACK reports fallback executor");
        check(!fallback.errors().isEmpty(), "FALLBACK outcome keeps original error diagnostics");

        reset();
        ext = GeneCoreApi.extensions();
        AtomicInteger inlineCalls = new AtomicInteger();
        check(ext.control(ext("mode:inline", "mode", 50), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.REPLACE, ctx -> { throw new IllegalStateException("boom2"); },
                ctx -> {
                    inlineCalls.incrementAndGet();
                    return MechanicResult.replace("inline");
                }), "inline fallback registers");
        MechanicOutcome inline = run(MechanicPoint.EMBRYO_PREVIEW, "base");
        check("inline".equals(inline.value()) && inlineCalls.get() == 1
                && inline.status() == MechanicStatus.FALLBACK && inline.fallbackTriggered(),
                "inline fallback executes on failure");
    }

    private static void exceptionIsolationAndFailurePolicies() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        AtomicInteger lowCalls = new AtomicInteger();
        check(ext.control(ext("fail:broken", "fail", 50), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.REPLACE, ctx -> { throw new IllegalStateException("broken"); }),
                "broken REPLACE registers");
        check(ext.control(ext("fail:low", "fail", 10), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.APPEND, ctx -> {
                    lowCalls.incrementAndGet();
                    return MechanicResult.modified("low-recovered");
                }), "lower APPEND registers");
        MechanicOutcome recovered = run(MechanicPoint.EMBRYO_PREVIEW, "base");
        check(lowCalls.get() == 0, "failed higher REPLACE stops all lower contributions");
        check(recovered.status() == MechanicStatus.FALLBACK && recovered.fallbackTriggered()
                && "base".equals(recovered.value()),
                "failed REPLACE goes through recovery chain to original without lower modification");
        check(recovered.defaultCalled(), "original fallback reported");
        check(!recovered.errors().isEmpty() && recovered.errors().get(0).contains("REPLACE_EXCEPTION"),
                "failure diagnostic retains exception detail");

        reset();
        ext = GeneCoreApi.extensions();
        ExtensionDescriptor closed = ext("fail:closed", "fail", 50);
        check(ext.control(closed, MechanicPoint.EMBRYO_PREVIEW, ExtensionMode.TAKEOVER,
                MechanicControlOptions.builder().failurePolicy(MechanicFailurePolicy.FAIL_CLOSED).build(),
                ctx -> { throw new IllegalStateException("closed-boom"); }, null),
                "FAIL_CLOSED TAKEOVER registers");
        MechanicOutcome closedOutcome = run(MechanicPoint.EMBRYO_PREVIEW, "base");
        check(closedOutcome.status() == MechanicStatus.FAILED && closedOutcome.failed(),
                "FAIL_CLOSED failure yields FAILED status");
        check(!closedOutcome.defaultCalled() && closedOutcome.error().contains("TAKEOVER_EXCEPTION"),
                "FAIL_CLOSED does not silently recover original");
        check(GeneCoreApi.mechanicTrace().stream().anyMatch(MechanicTraceStep::error),
                "failed hook recorded as error trace step");

        reset();
        ext = GeneCoreApi.extensions();
        AtomicInteger appendCalls = new AtomicInteger();
        check(ext.control(ext("fail:append", "fail", 20), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.APPEND, ctx -> {
                    appendCalls.incrementAndGet();
                    throw new IllegalStateException("append-boom");
                }), "throwing APPEND registers");
        MechanicOutcome degraded = run(MechanicPoint.EMBRYO_PREVIEW, "base");
        check(appendCalls.get() == 1 && !degraded.failed() && "base".equals(degraded.value()),
                "non-terminal hook failure does not break normal original flow");
        check(degraded.degraded() && !degraded.errors().isEmpty(),
                "degraded outcome explicitly records errors");
    }

    private static void deterministicPriorityAndTieResolution() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        check(ext.control(ext("tie:z", "tie", 25), MechanicPoint.MUTATION_RESULT,
                ExtensionMode.TAKEOVER, ctx -> MechanicResult.replace("z")), "z registers first");
        check(ext.control(ext("tie:a", "tie", 25), MechanicPoint.MUTATION_RESULT,
                ExtensionMode.TAKEOVER, ctx -> MechanicResult.replace("a")), "a registers second");
        MechanicOutcome tie = run(MechanicPoint.MUTATION_RESULT, "base");
        check("a".equals(tie.value()), "same priority resolves deterministically by extensionId");
        check(ext.control(ext("tie:high", "tie", 40), MechanicPoint.MUTATION_RESULT,
                ExtensionMode.TAKEOVER, ctx -> MechanicResult.replace("high")), "higher priority registers");
        check("high".equals(run(MechanicPoint.MUTATION_RESULT, "base").value()),
                "higher priority wins over tie");

        reset();
        ext = GeneCoreApi.extensions();
        List<String> sequence = new ArrayList<>();
        check(ext.control(ext("seq:first", "seq", 10), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.APPEND, ctx -> {
                    sequence.add("first");
                    return MechanicResult.pass();
                }), "first same-priority APPEND registers");
        check(ext.control(ext("seq:second", "seq", 10), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.APPEND, ctx -> {
                    sequence.add("second");
                    return MechanicResult.pass();
                }), "second same-priority APPEND registers");
        run(MechanicPoint.EMBRYO_PREVIEW, "base");
        check(sequence.equals(List.of("first", "second")),
                "same priority preserves ascending registration sequence");
    }

    private static void conflictPoliciesAndExplicitReplacement() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        AtomicInteger aCalls = new AtomicInteger();
        AtomicInteger bCalls = new AtomicInteger();
        check(ext.control(ext("conflict:a", "conflict", 50), MechanicPoint.MUTATION_RESULT,
                ExtensionMode.TAKEOVER, ctx -> {
                    aCalls.incrementAndGet();
                    return MechanicResult.replace("a");
                }), "conflict A registers");
        check(ext.control(ext("conflict:b", "conflict", 30), MechanicPoint.MUTATION_RESULT,
                ExtensionMode.TAKEOVER,
                MechanicControlOptions.builder().conflictsWith("conflict:a")
                        .conflictPolicy(MechanicConflictPolicy.PREFER_HIGHEST).build(),
                ctx -> {
                    bCalls.incrementAndGet();
                    return MechanicResult.replace("b");
                }, null), "conflicting B registers");
        MechanicOutcome conflictOutcome = run(MechanicPoint.MUTATION_RESULT, "base");
        check("a".equals(conflictOutcome.value()) && aCalls.get() == 1 && bCalls.get() == 0,
                "PREFER_HIGHEST conflict policy selects higher contribution");
        List<OverrideRegistry.MechanicConflict> conflicts = GeneCoreApi.mechanicConflicts(MechanicPoint.MUTATION_RESULT);
        check(conflicts.stream().anyMatch(c -> c.reason().contains("conflict") || c.reason().contains("replaces")),
                "explicit conflict reported in conflict diagnostics");
        List<MechanicControllerInfo> infos = GeneCoreApi.mechanicControllers(MechanicPoint.MUTATION_RESULT);
        check(infos.stream().anyMatch(i -> i.extensionId().equals("conflict:b")
                && i.state() == MechanicControlState.CONFLICT), "losing conflicting controller marked CONFLICT");
        check(GeneCoreApi.mechanicDiagnostics().stream().anyMatch(d -> d.code().equals("MECHANIC_CONFLICT")),
                "conflict produces bounded mechanic diagnostic");

        reset();
        ext = GeneCoreApi.extensions();
        AtomicInteger bothA = new AtomicInteger();
        AtomicInteger bothB = new AtomicInteger();
        check(ext.control(ext("allow:a", "allow", 20), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.APPEND, ctx -> {
                    bothA.incrementAndGet();
                    return MechanicResult.pass();
                }), "ALLOW_BOTH A registers");
        check(ext.control(ext("allow:b", "allow", 10), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.APPEND,
                MechanicControlOptions.builder().conflictsWith("allow:a")
                        .conflictPolicy(MechanicConflictPolicy.ALLOW_BOTH).build(),
                ctx -> {
                    bothB.incrementAndGet();
                    return MechanicResult.pass();
                }, null), "ALLOW_BOTH B registers");
        run(MechanicPoint.EMBRYO_PREVIEW, "base");
        check(bothA.get() == 1 && bothB.get() == 1, "ALLOW_BOTH lets both conflicting contributions run");

        reset();
        ext = GeneCoreApi.extensions();
        check(ext.control(ext("failconf:a", "failconf", 20), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.APPEND, ctx -> MechanicResult.pass()), "FAIL_CLOSED base registers");
        check(ext.control(ext("failconf:b", "failconf", 10), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.APPEND,
                MechanicControlOptions.builder().conflictsWith("failconf:a")
                        .conflictPolicy(MechanicConflictPolicy.FAIL_CLOSED).build(),
                ctx -> MechanicResult.pass(), null), "FAIL_CLOSED conflicting entry registers");
        MechanicOutcome failClosed = run(MechanicPoint.EMBRYO_PREVIEW, "base");
        check(failClosed.status() == MechanicStatus.FAILED && failClosed.failed(),
                "FAIL_CLOSED conflict policy makes execution fail deterministically");
        check(failClosed.error().toLowerCase().contains("conflict"),
                "FAIL_CLOSED conflict error is diagnostic");

        reset();
        ext = GeneCoreApi.extensions();
        AtomicInteger oldCalls = new AtomicInteger();
        check(ext.control(ext("repl:old", "repl", 30), MechanicPoint.MUTATION_RESULT,
                ExtensionMode.TAKEOVER, ctx -> {
                    oldCalls.incrementAndGet();
                    return MechanicResult.replace("old");
                }), "explicitly replaceable old registers");
        check(ext.control(ext("repl:new", "repl", 5), MechanicPoint.MUTATION_RESULT,
                ExtensionMode.TAKEOVER,
                MechanicControlOptions.builder().replaces("repl:old").build(),
                ctx -> MechanicResult.replace("new"), null), "explicit replacer registers");
        MechanicOutcome repl = run(MechanicPoint.MUTATION_RESULT, "base");
        check("new".equals(repl.value()) && oldCalls.get() == 0,
                "explicit replaces overrides higher-priority old contribution");
        check(GeneCoreApi.mechanicControllers(MechanicPoint.MUTATION_RESULT).stream()
                .anyMatch(i -> i.extensionId().equals("repl:old") && i.state() == MechanicControlState.SUPPRESSED),
                "explicitly replaced controller marked SUPPRESSED");
        check(ExtensionRegistry.isRegistered("repl:new"), "explicit replacer extension registered");
        check(GeneCoreApi.setExtensionEnabled("repl:new", false), "replacer can be disabled");
        check("old".equals(run(MechanicPoint.MUTATION_RESULT, "base").value()) && oldCalls.get() == 1,
                "disabling replacer restores explicit target");
    }

    private static void explicitDependencyAndOptionPriority() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        check(ext.control(ext("opt:base", "opt", 50), MechanicPoint.MUTATION_RESULT,
                ExtensionMode.TAKEOVER, ctx -> MechanicResult.replace("base-50")), "priority 50 baseline registers");
        check(ext.control(ext("opt:boost", "opt", 5), MechanicPoint.MUTATION_RESULT,
                ExtensionMode.TAKEOVER,
                MechanicControlOptions.builder().priority(90).build(),
                ctx -> MechanicResult.replace("boost-90"), null), "contribution priority override registers");
        check("boost-90".equals(run(MechanicPoint.MUTATION_RESULT, "fallback").value()),
                "options contributionPriority overrides descriptor priority for ordering");
        check(GeneCoreApi.extensionContributions("opt:boost").get(0).priority() == 90,
                "ledger records effective contribution priority");
        check(GeneCoreApi.mechanicController(MechanicPoint.MUTATION_RESULT).isPresent()
                && GeneCoreApi.mechanicController(MechanicPoint.MUTATION_RESULT).get().priority() == 90,
                "controller query reports effective priority");

        reset();
        ext = GeneCoreApi.extensions();
        check(ext.control(ext("dep:a", "dep", 30), MechanicPoint.MUTATION_RESULT,
                ExtensionMode.REPLACE, ctx -> MechanicResult.replace("a")), "dependency target registers");
        check(ext.control(ext("dep:b", "dep", 50), MechanicPoint.MUTATION_RESULT,
                ExtensionMode.TAKEOVER,
                MechanicControlOptions.builder().dependsOn("dep:a").build(),
                ctx -> MechanicResult.replace("b"), null), "dependent TAKEOVER registers");
        check("b".equals(run(MechanicPoint.MUTATION_RESULT, "default").value()),
                "dependent TAKEOVER runs while dependency is active");
        check(GeneCoreApi.setExtensionEnabled("dep:a", false), "disable dependency target");
        MechanicOutcome unmet = run(MechanicPoint.MUTATION_RESULT, "default");
        check("default".equals(unmet.value()) && unmet.passed(),
                "dependent TAKEOVER is gated out when dependency inactive");
        check(GeneCoreApi.mechanicControllers(MechanicPoint.MUTATION_RESULT).stream()
                .anyMatch(i -> i.extensionId().equals("dep:b")
                        && i.state() == MechanicControlState.DEPENDENCY_INACTIVE
                        && i.detail().contains("dep:a")),
                "controller query reports DEPENDENCY_INACTIVE with unmet dependency id");
        check(GeneCoreApi.setExtensionEnabled("dep:a", true), "re-enable dependency target");
        check("b".equals(run(MechanicPoint.MUTATION_RESULT, "default").value()),
                "dependent TAKEOVER resumes when dependency active again");
        check(GeneCoreApi.setExtensionEnabled("dep:b", false), "disable dependent TAKEOVER");
        check("a".equals(run(MechanicPoint.MUTATION_RESULT, "default").value()),
                "dependency target executes once dependent is disabled");

        reset();
        ext = GeneCoreApi.extensions();
        check(ext.control(ext("cyc:a", "cyc", 20), MechanicPoint.MUTATION_RESULT,
                ExtensionMode.REPLACE,
                MechanicControlOptions.builder().replaces("cyc:b").build(),
                ctx -> MechanicResult.replace("cyc-a"), null), "cycle entry A registers");
        check(ext.control(ext("cyc:b", "cyc", 10), MechanicPoint.MUTATION_RESULT,
                ExtensionMode.REPLACE,
                MechanicControlOptions.builder().replaces("cyc:a").build(),
                ctx -> MechanicResult.replace("cyc-b"), null), "cycle entry B registers");
        MechanicOutcome cycleOutcome = run(MechanicPoint.MUTATION_RESULT, "default");
        check("default".equals(cycleOutcome.value()) && "default".equals(cycleOutcome.value()),
                "explicit replacement cycle is suppressed deterministically without executing either side");
        check(GeneCoreApi.mechanicControllers(MechanicPoint.MUTATION_RESULT).stream()
                .allMatch(i -> i.state() == MechanicControlState.CONFLICT
                        && i.detail().contains("EXPLICIT_REPLACE_CYCLE")),
                "replacement cycle controllers reported CONFLICT with cycle reason");
        check(GeneCoreApi.mechanicConflicts(MechanicPoint.MUTATION_RESULT).stream()
                .anyMatch(c -> "explicit_replace_cycle".equals(c.reason())),
                "replacement cycle recorded in conflict diagnostics");
    }

    private static void lazyOriginalImplementationAndRecursionGuard() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        check(ext.control(ext("lazy:take", "lazy", 10), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.TAKEOVER, ctx -> MechanicResult.takeover("taken")), "lazy TAKEOVER registers");
        AtomicBoolean supplierCalled = new AtomicBoolean();
        MechanicOutcome takeover = ExtensionHooks.mechanicLazy(MechanicPoint.EMBRYO_PREVIEW, "t", Map.of(),
                () -> {
                    supplierCalled.set(true);
                    return "original";
                });
        check(!supplierCalled.get() && "taken".equals(takeover.value()) && !takeover.defaultCalled(),
                "lazy original supplier is not invoked for successful TAKEOVER");

        reset();
        ext = GeneCoreApi.extensions();
        check(ext.control(ext("lazy:append", "lazy", 10), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.APPEND, ctx -> MechanicResult.pass()), "lazy APPEND registers");
        AtomicInteger originalCalls = new AtomicInteger();
        MechanicOutcome normal = ExtensionHooks.mechanicLazy(MechanicPoint.EMBRYO_PREVIEW, "t", Map.of(),
                () -> {
                    originalCalls.incrementAndGet();
                    return "original";
                });
        check(originalCalls.get() == 1 && "original".equals(normal.value()) && normal.defaultCalled(),
                "lazy original is invoked once when no terminal owner exists");

        reset();
        ext = GeneCoreApi.extensions();
        check(ext.control(ext("lazy:broken", "lazy", 30), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.REPLACE, ctx -> { throw new IllegalStateException("lazy-boom"); }),
                "lazy broken REPLACE registers");
        AtomicInteger recoveryCalls = new AtomicInteger();
        MechanicOutcome recovered = ExtensionHooks.mechanicLazy(MechanicPoint.EMBRYO_PREVIEW, "t", Map.of(),
                () -> {
                    recoveryCalls.incrementAndGet();
                    return "recovered";
                });
        check(recoveryCalls.get() == 1 && "recovered".equals(recovered.value())
                && recovered.status() == MechanicStatus.FALLBACK && recovered.fallbackTriggered(),
                "lazy original recovers failed REPLACE exactly once");

        reset();
        ext = GeneCoreApi.extensions();
        AtomicInteger recursionDepth = new AtomicInteger();
        AtomicBoolean innerFailed = new AtomicBoolean();
        AtomicBoolean innerHasRecursionError = new AtomicBoolean();
        check(ext.control(ext("rec:loop", "rec", 10), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.REPLACE, ctx -> {
                    recursionDepth.incrementAndGet();
                    if (recursionDepth.get() == 1) {
                        MechanicOutcome inner = run(MechanicPoint.EMBRYO_PREVIEW, "inner-base");
                        innerFailed.set(inner.failed());
                        innerHasRecursionError.set(inner.errors().stream()
                                .anyMatch(e -> e.contains("MECHANIC_RECURSION")));
                    }
                    return MechanicResult.replace("outer");
                }), "recursive hook registers");
        MechanicOutcome outer = run(MechanicPoint.EMBRYO_PREVIEW, "base");
        check(recursionDepth.get() == 1, "recursive re-entry is blocked before hook runs twice");
        check(innerFailed.get() && innerHasRecursionError.get(),
                "re-entering same MechanicPoint on same thread returns FAILED MECHANIC_RECURSION");
        check("outer".equals(outer.value()) && !outer.failed(), "outer call still completes normally");
        check(GeneCoreApi.mechanicTrace().stream().anyMatch(s -> s.detail().contains("MECHANIC_RECURSION")),
                "recursion guard visible in trace");
    }

    private static void lifecycleDisableEnableUninstallReregister() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        AtomicInteger firstCalls = new AtomicInteger();
        ExtensionDescriptor first = ext("life:mech", "life", 15);
        check(ext.control(first, MechanicPoint.MUTATION_RESULT, ExtensionMode.REPLACE, ctx -> {
            firstCalls.incrementAndGet();
            return MechanicResult.replace("first");
        }), "first lifecycle hook registers");
        check("first".equals(run(MechanicPoint.MUTATION_RESULT, "base").value()), "first hook active");
        check(GeneCoreApi.setExtensionEnabled("life:mech", false), "extension disable succeeds");
        MechanicOutcome disabled = run(MechanicPoint.MUTATION_RESULT, "base");
        check("base".equals(disabled.value()) && firstCalls.get() == 1,
                "disabled extension hook does not execute");
        check(GeneCoreApi.mechanicControllers(MechanicPoint.MUTATION_RESULT).stream()
                .anyMatch(i -> i.extensionId().equals("life:mech")
                        && i.state() == MechanicControlState.DISABLED && !i.active()),
                "disabled extension controller query reports DISABLED");
        check(GeneCoreApi.setExtensionEnabled("life:mech", true), "extension re-enable succeeds");
        check("first".equals(run(MechanicPoint.MUTATION_RESULT, "base").value()) && firstCalls.get() == 2,
                "re-enabled extension hook executes again");

        check(ExtensionRegistry.uninstall("life:mech"), "extension uninstall succeeds");
        check("base".equals(run(MechanicPoint.MUTATION_RESULT, "base").value()) && firstCalls.get() == 2,
                "uninstalled extension hook no longer executes");
        check(GeneCoreApi.mechanicControllers(MechanicPoint.MUTATION_RESULT).isEmpty(),
                "uninstall removes controller metadata");
        check(GeneCoreApi.extensionContributions("life:mech").isEmpty(),
                "uninstall removes contribution ledger rows");
        check(OverrideRegistry.entries(MechanicPoint.MUTATION_RESULT).isEmpty(),
                "uninstall physically removes hook entries");

        AtomicInteger oldCalls = new AtomicInteger();
        AtomicInteger newCalls = new AtomicInteger();
        check(ext.control(ext("life:mech", "life", 15), MechanicPoint.MUTATION_RESULT,
                ExtensionMode.REPLACE, ctx -> {
                    oldCalls.incrementAndGet();
                    return MechanicResult.replace("old");
                }), "re-register old hook");
        check(ExtensionRegistry.uninstall("life:mech"), "second uninstall succeeds");
        check(ext.control(ext("life:mech", "life", 15), MechanicPoint.MUTATION_RESULT,
                ExtensionMode.REPLACE, ctx -> {
                    newCalls.incrementAndGet();
                    return MechanicResult.replace("new");
                }), "re-register same ID with new hook");
        MechanicOutcome fresh = run(MechanicPoint.MUTATION_RESULT, "base");
        check("new".equals(fresh.value()) && oldCalls.get() == 0 && newCalls.get() == 1,
                "same-ID re-registration starts from new behavior, never resurrects old hook");
        check(OverrideRegistry.entries(MechanicPoint.MUTATION_RESULT).size() == 1,
                "same-ID re-registration leaves single physical entry");
        check(GeneCoreApi.extensionContributions("life:mech").size() == 1,
                "same-ID re-registration leaves single ledger row");
    }

    private static void contributionToggleAndTransactionRollback() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        check(ext.control(ext("ct:mech", "ct", 10), MechanicPoint.MUTATION_RESULT,
                ExtensionMode.REPLACE, ctx -> MechanicResult.replace("on")), "contribution hook registers");
        String cid = GeneCoreApi.extensionContributions("ct:mech").get(0).contributionId();
        check(GeneCoreApi.setContributionEnabled(cid, false), "single contribution disable succeeds");
        check("base".equals(run(MechanicPoint.MUTATION_RESULT, "base").value()),
                "disabled single contribution does not execute");
        check(GeneCoreApi.setContributionEnabled(cid, true), "single contribution re-enable succeeds");
        check("on".equals(run(MechanicPoint.MUTATION_RESULT, "base").value()),
                "re-enabled contribution executes");
        check(GeneCoreApi.uninstallContribution(cid), "single contribution uninstall succeeds");
        check("base".equals(run(MechanicPoint.MUTATION_RESULT, "base").value()),
                "uninstalled contribution does not execute");
        check(OverrideRegistry.entries(MechanicPoint.MUTATION_RESULT).isEmpty(),
                "single contribution uninstall removes physical hook");

        reset();
        ExtensionPlatform platform = ExtensionPlatform.getInstance();
        boolean registered = GeneCoreApi.registerAddon(addon("stage5rollback"), ctx -> {
            ctx.extensions().control(ext("stage5rollback:mech", "stage5rollback", 70),
                    MechanicPoint.MUTATION_RESULT, ExtensionMode.TAKEOVER,
                    c -> MechanicResult.replace("leak"));
            ctx.report(com.genecore.api.Diagnostic.error("TEST_REJECT", "stage5rollback", "forced rejection"));
        });
        check(registered, "rejectable addon queued");
        platform.freeze();
        check(!ExtensionRegistry.isRegistered("stage5rollback:mech"),
                "transaction failure rolls back extension descriptor");
        check("base".equals(run(MechanicPoint.MUTATION_RESULT, "base").value()),
                "transaction failure leaves no mechanic hook");
        check(OverrideRegistry.entries(MechanicPoint.MUTATION_RESULT).isEmpty(),
                "transaction rollback restores empty physical mechanic table");
        check(ContributionRegistry.byOwner("stage5rollback").isEmpty(),
                "transaction failure rolls back contribution ledger");

        reset();
        platform = ExtensionPlatform.getInstance();
        check(GeneCoreApi.registerAddon(addon("stage5addon"), ctx -> {
            ctx.extensions().control(ext("stage5addon:mech", "stage5addon", 60),
                    MechanicPoint.MUTATION_RESULT, ExtensionMode.REPLACE,
                    c -> MechanicResult.replace("addon-on"));
        }), "stage05 addon registers");
        platform.freeze();
        check("addon-on".equals(run(MechanicPoint.MUTATION_RESULT, "base").value()),
                "committed addon hook executes");
        check(GeneCoreApi.uninstallAddon("stage5addon", false), "stage05 addon uninstalls");
        check("base".equals(run(MechanicPoint.MUTATION_RESULT, "base").value()),
                "uninstalled addon hook does not execute");
        check(GeneCoreApi.extensionContributions("stage5addon:mech").isEmpty(),
                "uninstalled addon contribution ledger cleaned");
        check(GeneCoreApi.mechanicControllers(MechanicPoint.MUTATION_RESULT).isEmpty(),
                "uninstalled addon controller metadata cleaned");
    }

    private static void controllerQueriesAndDiagnostics() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        check(!ext.control(ext("query:bad", "query", 1), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.TAKEOVER,
                MechanicControlOptions.builder().replaces("query:bad").build(),
                ctx -> MechanicResult.takeover("bad"), null), "self-replacing contribution rejected");
        check(GeneCoreApi.mechanicDiagnostics().stream().anyMatch(d -> d.code().equals("INVALID_MECHANIC_OPTIONS")),
                "rejected registration produces mechanic diagnostic");
        check(ext.control(ext("query:take", "query", 40), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.TAKEOVER, ctx -> MechanicResult.takeover("take")), "query TAKEOVER registers");
        check(ext.control(ext("query:low", "query", 10), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.MODIFY, ctx -> MechanicResult.modified("low")), "query MODIFY registers");
        Optional<MechanicControllerInfo> controller = GeneCoreApi.mechanicController(MechanicPoint.EMBRYO_PREVIEW);
        check(controller.isPresent() && controller.get().extensionId().equals("query:take")
                && controller.get().controller() && controller.get().mode() == ExtensionMode.TAKEOVER
                && controller.get().state() == MechanicControlState.ACTIVE,
                "mechanicController reports winning TAKEOVER controller");
        List<MechanicControllerInfo> infos = GeneCoreApi.mechanicControllers(MechanicPoint.EMBRYO_PREVIEW);
        check(infos.size() == 2, "mechanicControllers lists all registered controls");
        check(infos.stream().anyMatch(i -> i.extensionId().equals("query:low")
                && i.state() == MechanicControlState.SUPPRESSED && !i.controller()),
                "non-winning contribution under TAKEOVER reported SUPPRESSED");
        check(infos.stream().allMatch(i -> !i.contributionId().isEmpty() && i.registrationSequence() > 0),
                "controller info carries contribution id and registration sequence");

        check(GeneCoreApi.setExtensionEnabled("query:take", false), "disable takeover controller");
        Optional<MechanicControllerInfo> fallbackController = GeneCoreApi.mechanicController(MechanicPoint.EMBRYO_PREVIEW);
        check(fallbackController.isPresent() && fallbackController.get().extensionId().equals("query:low")
                && fallbackController.get().state() == MechanicControlState.ACTIVE,
                "disabling takeover controller promotes remaining active participant");
        check("low".equals(run(MechanicPoint.EMBRYO_PREVIEW, "base").value()),
                "remaining participant executes after controller disabled");

        check(GeneCoreApi.setContributionEnabled(GeneCoreApi.extensionContributions("query:low").get(0).contributionId(), false),
                "manually disable remaining contribution");
        check(GeneCoreApi.mechanicController(MechanicPoint.EMBRYO_PREVIEW).isEmpty(),
                "no controller reported when all contributions inactive");
        check(GeneCoreApi.mechanicControllers(MechanicPoint.EMBRYO_PREVIEW).stream()
                .allMatch(i -> !i.active() && i.state() == MechanicControlState.DISABLED),
                "inactive contributions reported DISABLED with source metadata");

        List<MechanicDiagnostic> diags = GeneCoreApi.mechanicDiagnostics();
        check(!diags.isEmpty() && diags.stream().map(MechanicDiagnostic::sequence).distinct().count() == diags.size(),
                "mechanic diagnostics carry unique monotonic sequence numbers");
        check(GeneCoreApi.mechanicCompilationCount() > 0,
                "compiled snapshot count observable through public diagnostics API");
    }

    private static void allMechanicPointsExecutableAndWired() {
        MechanicPoint[] points = MechanicPoint.values();
        check(points.length == 16, "Stage 05 audit enumerates all 16 built-in MechanicPoints");
        for (MechanicPoint point : points) {
            reset();
            ExtensionOverrides ext = GeneCoreApi.extensions();
            ExtensionDescriptor d = ext("points:" + point.id(), "points", 10);
            check(ext.control(d, point, ExtensionMode.TAKEOVER,
                    ctx -> MechanicResult.takeover("stage05:" + point.id())),
                    "TAKEOVER registers for " + point.id());
            MechanicOutcome outcome = run(point, "base");
            check(outcome.status() == MechanicStatus.TAKEN_OVER
                    && ("stage05:" + point.id()).equals(outcome.value()),
                    "unified pipeline executes TAKEOVER at " + point.id());
            check(GeneCoreApi.mechanicController(point).isPresent(),
                    "controller query works for " + point.id());
            check(GeneCoreApi.extensionPoints().contains(point),
                    "extensionPoints exposes " + point.id());
        }
        // Verify every enum id has at least one real call site outside the enum declaration.
        String source = allMainJavaSource();
        String enumSource = read(ROOT.resolve("src/main/java/com/genecore/api/MechanicPoint.java"));
        for (MechanicPoint point : points) {
            String token = "MechanicPoint." + point.name();
            int count = occurrences(source, token) - occurrences(enumSource, token);
            check(count > 0, "MechanicPoint." + point.name() + " has source call sites (" + count + ")");
        }
    }

    private static void compiledSnapshotCachePerformanceAndBoundedTrace() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        check(ext.control(ext("perf:take", "perf", 10), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.TAKEOVER, ctx -> MechanicResult.takeover("perf")), "perf TAKEOVER registers");
        check("perf".equals(run(MechanicPoint.EMBRYO_PREVIEW, "base").value()), "first call compiles snapshot");
        long countAfterFirst = GeneCoreApi.mechanicCompilationCount();
        for (int i = 0; i < 5000; i++) {
            MechanicOutcome outcome = run(MechanicPoint.EMBRYO_PREVIEW, "base");
            if (!"perf".equals(outcome.value())) {
                throw new AssertionError("Stage 05 check failed: repeated call inconsistent");
            }
        }
        check(GeneCoreApi.mechanicCompilationCount() == countAfterFirst,
                "repeated high-frequency execution reuses compiled immutable snapshot (no rescan/recompile)");
        check(GeneCoreApi.mechanicTrace().size() <= 256,
                "trace ring remains bounded under high-frequency calls");
        check(GeneCoreApi.mechanicDiagnostics().size() <= 128,
                "diagnostic ring remains bounded");
        check(GeneCoreApi.setExtensionEnabled("perf:take", false), "lifecycle change disables perf hook");
        run(MechanicPoint.EMBRYO_PREVIEW, "base");
        check(GeneCoreApi.mechanicCompilationCount() > countAfterFirst,
                "lifecycle state change invalidates and rebuilds compiled snapshot");
        check(GeneCoreApi.setExtensionEnabled("perf:take", true), "lifecycle change re-enables perf hook");
        run(MechanicPoint.EMBRYO_PREVIEW, "base");
        long countAfterReenable = GeneCoreApi.mechanicCompilationCount();
        run(MechanicPoint.EMBRYO_PREVIEW, "base");
        check(GeneCoreApi.mechanicCompilationCount() == countAfterReenable,
                "rebuilt snapshot is cached again after lifecycle change");
        for (int i = 0; i < 2000; i++) {
            run(MechanicPoint.EMBRYO_PREVIEW, "base");
        }
        long start = System.nanoTime();
        int measured = 100_000;
        for (int i = 0; i < measured; i++) {
            run(MechanicPoint.EMBRYO_PREVIEW, "base");
        }
        long elapsed = System.nanoTime() - start;
        System.out.println("[Stage05Perf] calls=" + measured + " totalNanos=" + elapsed
                + " nsPerCall=" + String.format(java.util.Locale.ROOT, "%.1f", elapsed / (double) measured)
                + " compilations=" + GeneCoreApi.mechanicCompilationCount()
                + " traceSize=" + GeneCoreApi.mechanicTrace().size());
    }

    private static void legacyMechanicCompatibility() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        AtomicInteger legacyLow = new AtomicInteger();
        ext.mechanic(MechanicPoint.EMBRYO_PREVIEW, "legacy:low", 1,
                ctx -> {
                    legacyLow.incrementAndGet();
                    return MechanicResult.pass();
                });
        ext.replaceMechanic(MechanicPoint.EMBRYO_PREVIEW, "legacy:owner", 10,
                ctx -> MechanicResult.replace("legacy-owned"));
        check(OverrideRegistry.entries(MechanicPoint.EMBRYO_PREVIEW).size() == 2,
                "legacy mechanic and replaceMechanic both register entries");
        MechanicOutcome outcome = run(MechanicPoint.EMBRYO_PREVIEW, "base");
        check(outcome.replaced() && "legacy-owned".equals(outcome.value()),
                "legacy replaceMechanic still owns result");
        check(legacyLow.get() == 0, "legacy replaceMechanic still terminates lower legacy hooks");
        check(outcome.status() == MechanicStatus.REPLACED && outcome.replaced(),
                "legacy outcome maps onto Stage05 status with old accessor compatibility");
        check(!OverrideRegistry.entries(MechanicPoint.EMBRYO_PREVIEW).isEmpty(),
                "legacy hooks remain visible through raw entry diagnostics");
    }

    private static void concurrentExecutionConsistency() throws Exception {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        check(ext.control(ext("conc:take", "conc", 10), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.TAKEOVER, ctx -> MechanicResult.takeover("consistent")), "concurrent TAKEOVER registers");
        run(MechanicPoint.EMBRYO_PREVIEW, "base");
        long compiledBefore = GeneCoreApi.mechanicCompilationCount();
        int threads = 4;
        int iterations = 250;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (int t = 0; t < threads; t++) {
            futures.add(pool.submit((Callable<Integer>) () -> {
                start.await(5, TimeUnit.SECONDS);
                int ok = 0;
                for (int i = 0; i < iterations; i++) {
                    MechanicOutcome outcome = ExtensionHooks.mechanic(MechanicPoint.EMBRYO_PREVIEW, "target",
                            Map.of("thread", Thread.currentThread().getName()), "base");
                    if (outcome.status() == MechanicStatus.TAKEN_OVER && "consistent".equals(outcome.value())) {
                        ok++;
                    }
                }
                return ok;
            }));
        }
        start.countDown();
        int total = 0;
        for (Future<Integer> future : futures) {
            total += future.get(15, TimeUnit.SECONDS);
        }
        pool.shutdownNow();
        check(total == threads * iterations, "multi-threaded execution returns consistent server-authoritative result");
        check(GeneCoreApi.mechanicCompilationCount() == compiledBefore,
                "concurrent execution shares compiled immutable snapshot without recompilation");
        check(GeneCoreApi.mechanicTrace().size() <= 256, "concurrent trace appends stay bounded");
    }

    private static MechanicControlOptions failClosedOptions() {
        return MechanicControlOptions.builder().failurePolicy(MechanicFailurePolicy.FAIL_CLOSED).build();
    }

    private static boolean registerBrokenReplace(ExtensionOverrides ext, String id, int priority, boolean failClosed,
            boolean throwException) {
        MechanicControlOptions options = failClosed ? failClosedOptions() : MechanicControlOptions.defaults();
        if (throwException) {
            return ext.control(ext(id, "review", priority), MechanicPoint.EMBRYO_PREVIEW, ExtensionMode.REPLACE,
                    options, ctx -> { throw new IllegalStateException("high-replace-failure"); }, null);
        }
        return ext.control(ext(id, "review", priority), MechanicPoint.EMBRYO_PREVIEW, ExtensionMode.REPLACE,
                options, ctx -> MechanicResult.failed("high-replace-forced-failure"), null);
    }

    private static void failClosedCallSiteIntegration() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        Gene glow = GeneCatalog.get("glow");
        check(glow != null && glow.isCompatibleWith("minecraft:chicken"), "baseline glow compatible with chicken");
        check(ext.control(ext("fc:compat.throw", "fc", 50), MechanicPoint.GENE_COMPATIBILITY,
                ExtensionMode.REPLACE, failClosedOptions(),
                ctx -> { throw new IllegalStateException("compat-fail-closed"); }, null),
                "FAIL_CLOSED GENE_COMPATIBILITY hook registers");
        check(!ExtensionHooks.booleanMechanic(MechanicPoint.GENE_COMPATIBILITY, "genecore:glow",
                Map.of("gene", "genecore:glow", "species", "minecraft:chicken"), true, false),
                "booleanMechanic FAIL_CLOSED throw never returns base true");
        check(!glow.isCompatibleWith("minecraft:chicken"),
                "Gene.isCompatibleWith FAIL_CLOSED throw returns safe false");
        MechanicOutcome failedOutcome = ExtensionHooks.mechanic(MechanicPoint.GENE_COMPATIBILITY, "genecore:glow",
                Map.of(), true);
        check(failedOutcome.status() == MechanicStatus.FAILED && failedOutcome.failed()
                && !failedOutcome.cancelled() && !failedOutcome.disabled(),
                "FAILED status is distinct from CANCELLED and DISABLED");
        check(!ExtensionHooks.usable(failedOutcome), "usable() rejects FAILED outcome");

        reset();
        ext = GeneCoreApi.extensions();
        glow = GeneCatalog.get("glow");
        check(ext.control(ext("fc:compat.failed", "fc", 50), MechanicPoint.GENE_COMPATIBILITY,
                ExtensionMode.REPLACE, failClosedOptions(),
                ctx -> MechanicResult.failed("forced-compat-failure"), null),
                "FAIL_CLOSED GENE_COMPATIBILITY failed() hook registers");
        check(!ExtensionHooks.booleanMechanic(MechanicPoint.GENE_COMPATIBILITY, "genecore:glow",
                Map.of("gene", "genecore:glow", "species", "minecraft:chicken"), true, false),
                "booleanMechanic MechanicResult.failed() never returns base true");
        check(!glow.isCompatibleWith("minecraft:chicken"),
                "Gene.isCompatibleWith MechanicResult.failed() returns safe false");

        reset();
        ext = GeneCoreApi.extensions();
        check(ext.control(ext("fc:preview.throw", "fc", 50), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.REPLACE, failClosedOptions(),
                ctx -> { throw new IllegalStateException("preview-fail-closed"); }, null),
                "FAIL_CLOSED EMBRYO_PREVIEW hook registers");
        EmbryoEditorPreview.Result failedPreview = EmbryoEditorPreview.compute("minecraft:chicken",
                List.of("glow"), List.of("crystal"));
        check(failedPreview.status() == EmbryoEditorPreview.Status.INVALID_INPUT && !failedPreview.ok()
                && failedPreview.genes().isEmpty(),
                "object-type EMBRYO_PREVIEW call site returns explicit INVALID_INPUT on FAIL_CLOSED");

        reset();
        ext = GeneCoreApi.extensions();
        check(ext.control(ext("fc:preview.failed", "fc", 50), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.REPLACE, failClosedOptions(),
                ctx -> MechanicResult.failed("forced-preview-failure"), null),
                "FAIL_CLOSED EMBRYO_PREVIEW failed() hook registers");
        check(EmbryoEditorPreview.compute("minecraft:chicken", List.of("glow"), List.of("crystal")).status()
                == EmbryoEditorPreview.Status.INVALID_INPUT,
                "object-type EMBRYO_PREVIEW call site handles MechanicResult.failed too");

        reset();
        ext = GeneCoreApi.extensions();
        check(ext.control(ext("fc:expr.throw", "fc", 50), MechanicPoint.GENE_EXPRESSION,
                ExtensionMode.REPLACE, failClosedOptions(),
                ctx -> { throw new IllegalStateException("expression-fail-closed"); }, null),
                "FAIL_CLOSED GENE_EXPRESSION hook registers");
        ExpressionInput exprInput = ExpressionInput.of("minecraft:chicken",
                new Genome(List.of(new GeneAllele("glow", false))), "adult", 1.0f);
        check(ExpressionService.evaluate(exprInput).activeGenes().isEmpty(),
                "GENE_EXPRESSION FAIL_CLOSED returns empty expression instead of base active genes");

        reset();
        ext = GeneCoreApi.extensions();
        check(ext.control(ext("fc:mutchance.throw", "fc", 50), MechanicPoint.MUTATION_CHANCE,
                ExtensionMode.REPLACE, failClosedOptions(),
                ctx -> { throw new IllegalStateException("chance-fail-closed"); }, null),
                "FAIL_CLOSED MUTATION_CHANCE hook registers");
        check(MutationRiskEngine.chanceForSource(MutationRiskEngine.SOURCE_BREEDING) == 0.0D,
                "MUTATION_CHANCE FAIL_CLOSED returns 0.0, never base chance");

        reset();
        ext = GeneCoreApi.extensions();
        check(ext.control(ext("fc:mutresult.failed", "fc", 50), MechanicPoint.MUTATION_RESULT,
                ExtensionMode.REPLACE, failClosedOptions(),
                ctx -> MechanicResult.failed("forced-mutation-failure"), null),
                "FAIL_CLOSED MUTATION_RESULT hook registers");
        MutationRiskEngine.Result failedMutation = MutationRiskEngine.resolve("minecraft:chicken", List.of("glow"),
                "mutagen", 0.0, 0);
        check(!failedMutation.mutated() && failedMutation.chance() == 0.0D
                && failedMutation.genes().equals(List.of("glow")),
                "MUTATION_RESULT FAIL_CLOSED returns explicit no-mutation/zero-chance result");

        reset();
        ext = GeneCoreApi.extensions();
        check(ext.control(ext("fc:conflict.throw", "fc", 50), MechanicPoint.GENE_CONFLICT,
                ExtensionMode.REPLACE, failClosedOptions(),
                ctx -> { throw new IllegalStateException("conflict-fail-closed"); }, null),
                "FAIL_CLOSED GENE_CONFLICT hook registers");
        check(GeneCompatibilityRules.relation("glow", "crystal") == GeneCompatibility.CONFLICT,
                "GENE_CONFLICT FAIL_CLOSED returns conservative CONFLICT");

        reset();
        ext = GeneCoreApi.extensions();
        int baseTime = Stage05MachineTestSupport.scaledTime("genecore:pcr_cycler", 200);
        check(baseTime == 200 && baseTime != AbstractMachineBlockEntity.FAIL_CLOSED_PROCESSING_TICKS,
                "baseline machine processing time uses normal scaled base");
        AtomicBoolean machineOriginalCalled = new AtomicBoolean(true);
        check(ext.control(ext("fc:machine.time", "fc", 50), MechanicPoint.MACHINE_PROCESSING,
                ExtensionMode.REPLACE, failClosedOptions(), ctx -> {
                    machineOriginalCalled.set(ctx.originalCalled());
                    throw new IllegalStateException("machine-time-fail-closed");
                }, null), "FAIL_CLOSED MACHINE_PROCESSING hook registers");
        int failedTime = Stage05MachineTestSupport.scaledTime("genecore:pcr_cycler", 200);
        check(failedTime == AbstractMachineBlockEntity.FAIL_CLOSED_PROCESSING_TICKS && failedTime != baseTime,
                "machine integer call site MACHINE_PROCESSING never falls back to base time on FAIL_CLOSED");
        check(!machineOriginalCalled.get(), "MACHINE_PROCESSING lazy original is skipped when hook fails closed");
        check(ExtensionHooks.intMechanic(MechanicPoint.MACHINE_PROCESSING, "genecore:pcr_cycler", Map.of(), 200,
                200, 777) == 777, "intMechanic explicit onFailed value is honored for FAILED");

        reset();
        ext = GeneCoreApi.extensions();
        int baseEnergy = Stage05MachineTestSupport.cycleEnergy("genecore:pcr_cycler", 5000);
        check(baseEnergy == 5000 && baseEnergy != AbstractMachineBlockEntity.FAIL_CLOSED_CYCLE_ENERGY,
                "baseline machine cycle energy uses normal scaled base");
        check(ext.control(ext("fc:machine.energy", "fc", 50), MechanicPoint.MACHINE_ENERGY,
                ExtensionMode.REPLACE, failClosedOptions(),
                ctx -> MechanicResult.failed("forced-machine-energy-failure"), null),
                "FAIL_CLOSED MACHINE_ENERGY failed() hook registers");
        int failedEnergy = Stage05MachineTestSupport.cycleEnergy("genecore:pcr_cycler", 5000);
        check(failedEnergy == AbstractMachineBlockEntity.FAIL_CLOSED_CYCLE_ENERGY && failedEnergy != baseEnergy,
                "machine integer call site MACHINE_ENERGY never falls back to base energy on FAIL_CLOSED");
    }

    private static void failedReplaceDoesNotRunLowerTerminal() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        AtomicInteger lowCalls = new AtomicInteger();
        check(registerBrokenReplace(ext, "fr1:high", 50, false, true), "throwing high REPLACE registers");
        check(ext.control(ext("fr1:low", "fr1", 10), MechanicPoint.EMBRYO_PREVIEW, ExtensionMode.REPLACE,
                ctx -> { lowCalls.incrementAndGet(); return MechanicResult.replace("low-replace-won"); }),
                "lower REPLACE registers");
        MechanicOutcome out1 = run(MechanicPoint.EMBRYO_PREVIEW, "base");
        check(lowCalls.get() == 0 && out1.status() == MechanicStatus.FALLBACK
                && "base".equals(out1.value()) && out1.defaultCalled(),
                "throwing high REPLACE stops lower REPLACE and recovers original");

        reset();
        ext = GeneCoreApi.extensions();
        AtomicInteger lowCalls2 = new AtomicInteger();
        check(registerBrokenReplace(ext, "fr2:high", 50, false, false), "failed-result high REPLACE registers");
        check(ext.control(ext("fr2:low", "fr2", 10), MechanicPoint.EMBRYO_PREVIEW, ExtensionMode.REPLACE,
                ctx -> { lowCalls2.incrementAndGet(); return MechanicResult.replace("low-replace-won"); }),
                "lower REPLACE registers for failed() path");
        MechanicOutcome out2 = run(MechanicPoint.EMBRYO_PREVIEW, "base");
        check(lowCalls2.get() == 0 && out2.status() == MechanicStatus.FALLBACK
                && "base".equals(out2.value()),
                "MechanicResult.failed() high REPLACE stops lower REPLACE and recovers original");

        reset();
        ext = GeneCoreApi.extensions();
        AtomicInteger cancelCalls = new AtomicInteger();
        check(registerBrokenReplace(ext, "fr3:high", 50, false, true), "high REPLACE registers for CANCEL test");
        check(ext.control(ext("fr3:cancel", "fr3", 10), MechanicPoint.EMBRYO_PREVIEW, ExtensionMode.CANCEL,
                ctx -> { cancelCalls.incrementAndGet(); return MechanicResult.cancel(); }),
                "lower predicate CANCEL registers");
        MechanicOutcome out3 = run(MechanicPoint.EMBRYO_PREVIEW, "base");
        check(cancelCalls.get() == 0 && !out3.cancelled() && out3.status() == MechanicStatus.FALLBACK
                && "base".equals(out3.value()),
                "throwing high REPLACE stops lower CANCEL from hijacking recovery");

        reset();
        ext = GeneCoreApi.extensions();
        AtomicInteger disableCalls = new AtomicInteger();
        check(registerBrokenReplace(ext, "fr4:high", 50, false, true), "high REPLACE registers for DISABLE test");
        check(ext.control(ext("fr4:disable", "fr4", 10), MechanicPoint.EMBRYO_PREVIEW, ExtensionMode.DISABLE,
                ctx -> { disableCalls.incrementAndGet(); return MechanicResult.disabled(); }),
                "lower predicate DISABLE registers");
        MechanicOutcome out4 = run(MechanicPoint.EMBRYO_PREVIEW, "base");
        check(disableCalls.get() == 0 && !out4.disabled() && out4.status() == MechanicStatus.FALLBACK
                && "base".equals(out4.value()),
                "throwing high REPLACE stops lower DISABLE from hijacking recovery");

        reset();
        ext = GeneCoreApi.extensions();
        AtomicInteger legacyCalls = new AtomicInteger();
        check(registerBrokenReplace(ext, "fr5:high", 50, false, true), "high REPLACE registers for legacy test");
        ext.replaceMechanic(MechanicPoint.EMBRYO_PREVIEW, "fr5:legacy", 10, ctx -> {
            legacyCalls.incrementAndGet();
            return MechanicResult.replace("legacy-low-won");
        });
        MechanicOutcome out5 = run(MechanicPoint.EMBRYO_PREVIEW, "base");
        check(legacyCalls.get() == 0 && out5.status() == MechanicStatus.FALLBACK
                && "base".equals(out5.value()),
                "throwing high REPLACE stops lower legacy replaceMechanic hook");

        reset();
        ext = GeneCoreApi.extensions();
        AtomicInteger closedLowCalls = new AtomicInteger();
        check(registerBrokenReplace(ext, "fr6:high", 50, true, true),
                "FAIL_CLOSED throwing high REPLACE registers");
        check(ext.control(ext("fr6:low", "fr6", 10), MechanicPoint.EMBRYO_PREVIEW, ExtensionMode.REPLACE,
                ctx -> { closedLowCalls.incrementAndGet(); return MechanicResult.replace("low-should-not-win"); }),
                "lower REPLACE registers under FAIL_CLOSED high REPLACE");
        MechanicOutcome out6 = run(MechanicPoint.EMBRYO_PREVIEW, "base");
        check(closedLowCalls.get() == 0 && out6.status() == MechanicStatus.FAILED && out6.failed()
                && !out6.defaultCalled() && !"low-should-not-win".equals(out6.value()),
                "FAIL_CLOSED high REPLACE ends FAILED and lower REPLACE cannot hijack it");

        reset();
        ext = GeneCoreApi.extensions();
        AtomicInteger closedLowCalls2 = new AtomicInteger();
        check(registerBrokenReplace(ext, "fr7:high", 50, true, false),
                "FAIL_CLOSED failed() high REPLACE registers");
        check(ext.control(ext("fr7:low", "fr7", 10), MechanicPoint.EMBRYO_PREVIEW, ExtensionMode.REPLACE,
                ctx -> { closedLowCalls2.incrementAndGet(); return MechanicResult.replace("low-should-not-win"); }),
                "lower REPLACE registers under FAIL_CLOSED failed() high REPLACE");
        MechanicOutcome out7 = run(MechanicPoint.EMBRYO_PREVIEW, "base");
        check(closedLowCalls2.get() == 0 && out7.status() == MechanicStatus.FAILED && out7.failed(),
                "FAIL_CLOSED failed() high REPLACE ends FAILED without lower REPLACE");
    }

    private static void failedReplaceRecoveryOrder() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        AtomicInteger explicitCalls = new AtomicInteger();
        check(ext.control(ext("rec1:inline", "rec", 50), MechanicPoint.EMBRYO_PREVIEW, ExtensionMode.REPLACE,
                failClosedOptions(), ctx -> { throw new IllegalStateException("inline-trigger"); },
                ctx -> MechanicResult.replace("inline-value")), "high REPLACE with inline fallback registers");
        check(ext.control(ext("rec1:explicit", "rec", 60), MechanicPoint.EMBRYO_PREVIEW, ExtensionMode.FALLBACK,
                ctx -> { explicitCalls.incrementAndGet(); return MechanicResult.fallback("explicit-value"); }),
                "explicit FALLBACK registers for inline-order test");
        MechanicOutcome inlineOutcome = run(MechanicPoint.EMBRYO_PREVIEW, "base");
        check(inlineOutcome.status() == MechanicStatus.FALLBACK && "inline-value".equals(inlineOutcome.value())
                && explicitCalls.get() == 0 && inlineOutcome.fallbackTriggered(),
                "inline fallback runs first and wins over explicit FALLBACK");

        reset();
        ext = GeneCoreApi.extensions();
        AtomicInteger explicitCalls2 = new AtomicInteger();
        check(ext.control(ext("rec2:high", "rec", 50), MechanicPoint.EMBRYO_PREVIEW, ExtensionMode.REPLACE,
                ctx -> { throw new IllegalStateException("explicit-trigger"); }), "high REPLACE without inline registers");
        check(ext.control(ext("rec2:explicit", "rec", 60), MechanicPoint.EMBRYO_PREVIEW, ExtensionMode.FALLBACK,
                ctx -> { explicitCalls2.incrementAndGet(); return MechanicResult.fallback("explicit-value"); }),
                "explicit FALLBACK registers");
        MechanicOutcome explicitOutcome = run(MechanicPoint.EMBRYO_PREVIEW, "base");
        check(explicitOutcome.status() == MechanicStatus.FALLBACK
                && "explicit-value".equals(explicitOutcome.value())
                && explicitCalls2.get() == 1 && !explicitOutcome.defaultCalled()
                && explicitOutcome.fallbackTriggered(),
                "explicit FALLBACK runs after failed REPLACE before original recovery");

        reset();
        ext = GeneCoreApi.extensions();
        check(ext.control(ext("rec3:high", "rec", 50), MechanicPoint.EMBRYO_PREVIEW, ExtensionMode.REPLACE,
                ctx -> { throw new IllegalStateException("original-trigger"); }),
                "high REPLACE without fallbacks registers");
        MechanicOutcome originalOutcome = run(MechanicPoint.EMBRYO_PREVIEW, "base-original");
        check(originalOutcome.status() == MechanicStatus.FALLBACK
                && "base-original".equals(originalOutcome.value())
                && originalOutcome.defaultCalled() && originalOutcome.fallbackTriggered(),
                "failed REPLACE without fallback recovers original implementation");

        reset();
        ext = GeneCoreApi.extensions();
        check(ext.control(ext("rec4:high", "rec", 50), MechanicPoint.EMBRYO_PREVIEW, ExtensionMode.REPLACE,
                failClosedOptions(), ctx -> { throw new IllegalStateException("closed-trigger"); }, null),
                "FAIL_CLOSED high REPLACE without fallback registers");
        MechanicOutcome failClosedOutcome = run(MechanicPoint.EMBRYO_PREVIEW, "base-original");
        check(failClosedOutcome.status() == MechanicStatus.FAILED && failClosedOutcome.failed()
                && !failClosedOutcome.defaultCalled(),
                "FAIL_CLOSED skips original recovery after failed REPLACE");
        check(failClosedOutcome.trace().stream().anyMatch(step -> step.detail().contains("FAIL_CLOSED")),
                "FAIL_CLOSED failure policy recorded in trace");
    }

    private static void registerControlRejectsWrap() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        int ledgerBefore = GeneCoreApi.extensionContributions().size();
        check(!ext.control(ext("wrapctl:bad", "wrapctl", 50), MechanicPoint.EMBRYO_PREVIEW, ExtensionMode.WRAP,
                ctx -> MechanicResult.pass(), null), "registerControl(WRAP) is rejected");
        check(OverrideRegistry.entries(MechanicPoint.EMBRYO_PREVIEW).isEmpty(),
                "rejected WRAP control creates no physical mechanic entry");
        check(GeneCoreApi.extensionContributions("wrapctl:bad").isEmpty()
                && GeneCoreApi.extensionContributions().size() == ledgerBefore,
                "rejected WRAP control creates no contribution ledger row");
        check(OverrideRegistry.summary().contains("wrappers=0"),
                "rejected WRAP control creates no physical wrapper entry");
        check(GeneCoreApi.mechanicControllers(MechanicPoint.EMBRYO_PREVIEW).stream()
                .noneMatch(info -> info.extensionId().equals("wrapctl:bad")),
                "rejected WRAP control absent from controller query");
        check(GeneCoreApi.mechanicDiagnostics().stream().anyMatch(d -> d.code().equals("INVALID_MECHANIC_CONTROL")
                && d.detail().contains("wrap")), "rejected WRAP control produces diagnostic");
    }

    private static void wrapperDependencyDiagnostics() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        ExtensionDescriptor wrapDesc = ext("depwrap:wrap", "depwrap", 50);
        check(ext.wrap(wrapDesc, MechanicPoint.EMBRYO_PREVIEW,
                MechanicControlOptions.builder().dependsOn("depwrap:missing").build(), new MechanicWrapper() {
                    @Override public MechanicResult before(MechanicContext context) {
                        context.setValue("wrapped");
                        return MechanicResult.pass();
                    }
                }), "dependency-gated wrapper registers");
        MechanicOutcome skipped = run(MechanicPoint.EMBRYO_PREVIEW, "base");
        check("base".equals(skipped.value()), "wrapper with unmet dependency does not wrap execution");
        MechanicControllerInfo inactive = GeneCoreApi.mechanicControllers(MechanicPoint.EMBRYO_PREVIEW).stream()
                .filter(info -> info.extensionId().equals("depwrap:wrap")).findFirst().orElse(null);
        check(inactive != null && inactive.state() == MechanicControlState.DEPENDENCY_INACTIVE
                && inactive.detail().contains("depwrap:missing") && !inactive.controller(),
                "dependency-gated wrapper reported DEPENDENCY_INACTIVE with missing dependency id: " + inactive
                        + " controllers=" + GeneCoreApi.mechanicControllers(MechanicPoint.EMBRYO_PREVIEW));
        check(ext.declare(ext("depwrap:missing", "depwrap", 1)), "wrapper dependency extension activates");
        MechanicOutcome wrapped = run(MechanicPoint.EMBRYO_PREVIEW, "base");
        check("wrapped".equals(wrapped.value()), "wrapper executes after dependency activates");
        MechanicControllerInfo active = GeneCoreApi.mechanicControllers(MechanicPoint.EMBRYO_PREVIEW).stream()
                .filter(info -> info.extensionId().equals("depwrap:wrap")).findFirst().orElse(null);
        check(active != null && active.state() == MechanicControlState.ACTIVE,
                "wrapper controller state returns ACTIVE after dependency activates");
        check(GeneCoreApi.setExtensionEnabled("depwrap:missing", false), "wrapper dependency disables");
        check("base".equals(run(MechanicPoint.EMBRYO_PREVIEW, "base").value()),
                "wrapper stops wrapping again when dependency disables");
        check(GeneCoreApi.mechanicControllers(MechanicPoint.EMBRYO_PREVIEW).stream()
                .anyMatch(info -> info.extensionId().equals("depwrap:wrap")
                        && info.state() == MechanicControlState.DEPENDENCY_INACTIVE),
                "wrapper controller returns DEPENDENCY_INACTIVE after dependency disables");
    }

    private static void lazyOriginalWithWrapperAndSuccessfulReplace() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        List<String> order = new ArrayList<>();
        check(ext.wrap(ext("lazyrep:wrap", "lazyrep", 60), MechanicPoint.EMBRYO_PREVIEW, new MechanicWrapper() {
            @Override public MechanicResult before(MechanicContext context) {
                order.add("before");
                return MechanicResult.pass();
            }
            @Override public Object after(MechanicContext context, Object result) {
                order.add("after");
                return result + "+wrap";
            }
        }), "wrapper around lazy REPLACE registers");
        check(ext.control(ext("lazyrep:replace", "lazyrep", 40), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.REPLACE, ctx -> MechanicResult.replace("replaced")),
                "lazy REPLACE with explicit value registers");
        AtomicBoolean supplierCalled = new AtomicBoolean(false);
        MechanicOutcome outcome = ExtensionHooks.mechanicLazy(MechanicPoint.EMBRYO_PREVIEW, "t", Map.of(), () -> {
            supplierCalled.set(true);
            throw new IllegalStateException("lazy-original-boom");
        });
        check(outcome.status() == MechanicStatus.REPLACED && !outcome.failed()
                && "replaced+wrap".equals(outcome.value()) && !outcome.defaultCalled(),
                "lazy original failure under WRAP does not fail explicit successful REPLACE");
        check(supplierCalled.get(), "WRAP preload did invoke lazy original and observed the failure");
        check(order.equals(List.of("before", "after")), "WRAP before/after both apply around successful REPLACE");
        check(outcome.errors().stream().anyMatch(error -> error.contains("ORIGINAL_EXCEPTION")),
                "preloaded original failure remains diagnostically visible");

        reset();
        ext = GeneCoreApi.extensions();
        check(ext.control(ext("lazyrep:pass", "lazyrep", 40), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.REPLACE, ctx -> MechanicResult.pass()),
                "REPLACE without explicit value registers");
        MechanicOutcome failed = ExtensionHooks.mechanicLazy(MechanicPoint.EMBRYO_PREVIEW, "t", Map.of(), () -> {
            throw new IllegalStateException("lazy-original-boom-2");
        });
        check(failed.status() == MechanicStatus.FAILED && failed.failed() && !failed.defaultCalled(),
                "REPLACE without explicit value still FAILS when required original implementation fails");
    }

    private static void structuredOverrideRollbackOnRegistrationFailure() {
        reset();
        TextureTarget target = TextureTarget.GUI;
        String textureKey = "genecore:textures/gui/reviewfix_old.png";
        String oldTexture = "reviewfix:textures/gui/old.png";
        String oldTextureContribution = Stage05ReviewFixTestSupport.seedBlankExtensionTexture(target, textureKey,
                oldTexture, 10);
        check(oldTexture.equals(OverrideRegistry.resolveTexture(target, textureKey, "fallback")),
                "existing structured texture override is visible before failed replacement");
        int textureRowsBefore = GeneCoreApi.extensionContributions().size();
        check(!Stage05ReviewFixTestSupport.attemptFailingStructuredTexture(target, textureKey,
                "reviewfix:textures/gui/new.png", 20), "replacement structured texture registration fails");
        check(oldTexture.equals(OverrideRegistry.resolveTexture(target, textureKey, "fallback")),
                "failed texture replacement keeps old physical override visible");
        check(ContributionRegistry.isTracked(oldTextureContribution)
                && ContributionRegistry.isActive(oldTextureContribution)
                && GeneCoreApi.extensionContribution(oldTextureContribution) != null,
                "failed texture replacement keeps old contribution row active");
        check(GeneCoreApi.extensionContributions().size() == textureRowsBefore,
                "failed texture replacement leaves no new or half-registered ledger row");

        String descKey = "reviewfix.stage05.old_description";
        String oldDesc = "Old description";
        String oldDescContribution = Stage05ReviewFixTestSupport.seedBlankExtensionDescription(descKey, oldDesc, 10);
        check(oldDesc.equals(OverrideRegistry.resolveDescription(descKey)),
                "existing structured description override is visible before failed replacement");
        int descRowsBefore = GeneCoreApi.extensionContributions().size();
        check(!Stage05ReviewFixTestSupport.attemptFailingStructuredDescription(descKey, "New description", 20),
                "replacement structured description registration fails");
        check(oldDesc.equals(OverrideRegistry.resolveDescription(descKey)),
                "failed description replacement keeps old physical override visible");
        check(ContributionRegistry.isTracked(oldDescContribution)
                && ContributionRegistry.isActive(oldDescContribution)
                && GeneCoreApi.extensionContribution(oldDescContribution) != null,
                "failed description replacement keeps old contribution row active");
        check(GeneCoreApi.extensionContributions().size() == descRowsBefore,
                "failed description replacement leaves no new or half-registered ledger row");
    }

    private static void lazyCallSitesSkipOriginalOnTakeover() {
        // 1) GENE_EXPRESSION production call site: evaluationCount proves the original compute did not run.
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        ExpressionInput exprInput = ExpressionInput.of("minecraft:chicken",
                new Genome(List.of(new GeneAllele("glow", false))), "adult", 1.0f);
        long evalBefore = ExpressionService.evaluationCount();
        ExpressionResult exprSentinel = ExpressionResult.empty();
        AtomicBoolean exprOriginalCalledInHook = new AtomicBoolean(true);
        check(ext.control(ext("lazyprod:expr", "lazyprod", 50), MechanicPoint.GENE_EXPRESSION,
                ExtensionMode.TAKEOVER, ctx -> {
                    exprOriginalCalledInHook.set(ctx.originalCalled());
                    return MechanicResult.takeover(exprSentinel);
                }), "GENE_EXPRESSION TAKEOVER registers");
        ExpressionResult exprOut = ExpressionService.evaluate(exprInput);
        check(exprOut == exprSentinel && !exprOriginalCalledInHook.get(),
                "GENE_EXPRESSION production TAKEOVER skips original evaluation");
        check(ExpressionService.evaluationCount() == evalBefore,
                "GENE_EXPRESSION original expression computation was not executed");

        // 2) EMBRYO_PREVIEW production call site: computeDefault would evaluate expressions.
        reset();
        ext = GeneCoreApi.extensions();
        EmbryoEditorPreview.Result previewSentinel = new EmbryoEditorPreview.Result(
                EmbryoEditorPreview.Status.CONFLICT, "minecraft:chicken", List.of("glow"), List.of("crystal"),
                List.of("glow"), List.of("glow"), List.of(), "", null);
        long evalBeforePreview = ExpressionService.evaluationCount();
        AtomicBoolean previewOriginalCalled = new AtomicBoolean(true);
        check(ext.control(ext("lazyprod:preview", "lazyprod", 50), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.TAKEOVER, ctx -> {
                    previewOriginalCalled.set(ctx.originalCalled());
                    return MechanicResult.takeover(previewSentinel);
                }), "EMBRYO_PREVIEW TAKEOVER registers");
        EmbryoEditorPreview.Result previewOut = EmbryoEditorPreview.compute("minecraft:chicken", List.of("glow"),
                List.of("crystal"));
        check(previewOut == previewSentinel && !previewOriginalCalled.get(),
                "EMBRYO_PREVIEW production TAKEOVER skips original preview computation");
        check(ExpressionService.evaluationCount() == evalBeforePreview,
                "EMBRYO_PREVIEW original computeDefault did not evaluate expressions");

        // 3) INHERITANCE_RESULT production call site: original inheritance rolls RNG; TAKEOVER must skip it.
        reset();
        ext = GeneCoreApi.extensions();
        Genome parent = new Genome(List.of(new GeneAllele("glow", false)));
        GenomeInheritance.Offspring forcedOffspring = new GenomeInheritance.Offspring(
                new Genome(List.of(new GeneAllele("giant", false))), false, "", 1);
        AtomicInteger rngCalls = new AtomicInteger();
        check(ext.control(ext("lazyprod:inherit", "lazyprod", 50), MechanicPoint.INHERITANCE_RESULT,
                ExtensionMode.TAKEOVER, ctx -> MechanicResult.takeover(forcedOffspring)),
                "INHERITANCE_RESULT TAKEOVER registers");
        GenomeInheritance.Offspring inheritOut = GenomeInheritance.inherit("minecraft:cow", parent, Genome.empty(),
                () -> { rngCalls.incrementAndGet(); return 0.99D; }, MutationSource.BREEDING);
        check(inheritOut == forcedOffspring && rngCalls.get() == 0,
                "INHERITANCE_RESULT production TAKEOVER skips original inheritance and mutation rolls");

        // 4) MUTATION_RESULT production call site: original resolveDefault would query gene compatibility.
        reset();
        ext = GeneCoreApi.extensions();
        AtomicInteger compatCalls = new AtomicInteger();
        check(ext.control(ext("lazyprod:compat", "lazyprod", 10), MechanicPoint.GENE_COMPATIBILITY,
                ExtensionMode.APPEND, ctx -> {
                    compatCalls.incrementAndGet();
                    return MechanicResult.pass();
                }), "GENE_COMPATIBILITY probe registers");
        MutationRiskEngine.Result mutationSentinel = new MutationRiskEngine.Result(List.of("glow"), 0.25D,
                false, "", "sentinel");
        AtomicBoolean mutationOriginalCalled = new AtomicBoolean(true);
        check(ext.control(ext("lazyprod:mutation", "lazyprod", 50), MechanicPoint.MUTATION_RESULT,
                ExtensionMode.TAKEOVER, ctx -> {
                    mutationOriginalCalled.set(ctx.originalCalled());
                    return MechanicResult.takeover(mutationSentinel);
                }), "MUTATION_RESULT TAKEOVER registers");
        MutationRiskEngine.Result mutationOut = MutationRiskEngine.resolve("minecraft:chicken", List.of(),
                "mutagen", 0.0, 0);
        check(mutationOut == mutationSentinel && !mutationOriginalCalled.get() && compatCalls.get() == 0,
                "MUTATION_RESULT production TAKEOVER skips original eligible-pool resolution");

        // 5) PHENOTYPE_RESOLUTION production call site: resolution/layer counters prove defaults were skipped.
        reset();
        ext = GeneCoreApi.extensions();
        ExpressionInput baseInput = ExpressionInput.of("minecraft:chicken", Genome.empty(), "adult", 1.0f);
        ResolvedPhenotype phenotypeSentinel = PhenotypeResolver.resolve(baseInput,
                ExpressionService.evaluate(baseInput));
        long resolutionBefore = PhenotypeResolver.resolutionCount();
        long effectBefore = PhenotypeResolver.effectLayerResolutionCount();
        long appearanceBefore = PhenotypeResolver.appearanceLayerResolutionCount();
        AtomicBoolean phenotypeOriginalCalled = new AtomicBoolean(true);
        check(ext.control(ext("lazyprod:phenotype", "lazyprod", 50), MechanicPoint.PHENOTYPE_RESOLUTION,
                ExtensionMode.TAKEOVER, ctx -> {
                    phenotypeOriginalCalled.set(ctx.originalCalled());
                    return MechanicResult.takeover(phenotypeSentinel);
                }), "PHENOTYPE_RESOLUTION TAKEOVER registers");
        ExpressionInput otherInput = ExpressionInput.of("minecraft:sheep", Genome.empty(), "adult", 1.0f);
        ResolvedPhenotype phenotypeOut = PhenotypeResolver.resolve(otherInput, ExpressionResult.empty());
        check(phenotypeOut == phenotypeSentinel && !phenotypeOriginalCalled.get(),
                "PHENOTYPE_RESOLUTION production TAKEOVER skips default phenotype resolution");
        check(PhenotypeResolver.resolutionCount() == resolutionBefore
                && PhenotypeResolver.effectLayerResolutionCount() == effectBefore
                && PhenotypeResolver.appearanceLayerResolutionCount() == appearanceBefore,
                "PHENOTYPE_RESOLUTION original nested effect/appearance resolution was not executed");

        // 6) GENE_CONFLICT / APPEARANCE_ADAPTATION / SAMPLE_EXTRACTION production TAKEOVER paths.
        reset();
        ext = GeneCoreApi.extensions();
        AtomicBoolean conflictOriginalCalled = new AtomicBoolean(true);
        check(ext.control(ext("lazyprod:conflict", "lazyprod", 50), MechanicPoint.GENE_CONFLICT,
                ExtensionMode.TAKEOVER, ctx -> {
                    conflictOriginalCalled.set(ctx.originalCalled());
                    return MechanicResult.takeover(GeneCompatibility.CONFLICT);
                }), "GENE_CONFLICT TAKEOVER registers");
        check(GeneCompatibilityRules.relation("glow", "crystal") == GeneCompatibility.CONFLICT
                && !conflictOriginalCalled.get(),
                "GENE_CONFLICT production TAKEOVER skips original relation computation");

        reset();
        ext = GeneCoreApi.extensions();
        SpeciesAppearanceAdapterSpec customAdapter = new SpeciesAppearanceAdapterSpec("custom:lazy", 3,
                Set.of(com.genecore.foundation.phenotype.AppearanceLayerSpec.CAP_TINT),
                0xFF010203, 0xFF040506, 0xFF070809, List.of());
        AtomicBoolean adapterOriginalCalled = new AtomicBoolean(true);
        check(ext.control(ext("lazyprod:adapter", "lazyprod", 50), MechanicPoint.APPEARANCE_ADAPTATION,
                ExtensionMode.REPLACE, ctx -> {
                    adapterOriginalCalled.set(ctx.originalCalled());
                    return MechanicResult.replace(customAdapter);
                }), "APPEARANCE_ADAPTATION REPLACE registers");
        ExpressionInput appearanceInput = ExpressionInput.of("minecraft:cow", Genome.empty(), "adult", 1.0f);
        ResolvedAppearance appearanceOut = AppearanceResolver.resolve(ExpressionResult.empty(), appearanceInput);
        check("custom:lazy".equals(appearanceOut.adapterId()) && !adapterOriginalCalled.get(),
                "APPEARANCE_ADAPTATION production REPLACE skips original adapter lookup");
        check(AppearanceAdapterRegistry.resolveSpec("minecraft:cow") != null,
                "appearance adapter registry remains usable after lazy replacement");

        reset();
        ext = GeneCoreApi.extensions();
        AtomicBoolean sampleOriginalCalled = new AtomicBoolean(true);
        check(ext.control(ext("lazyprod:sample", "lazyprod", 50), MechanicPoint.SAMPLE_EXTRACTION,
                ExtensionMode.TAKEOVER, ctx -> {
                    sampleOriginalCalled.set(ctx.originalCalled());
                    return MechanicResult.takeover(List.of("crystal"));
                }), "SAMPLE_EXTRACTION TAKEOVER registers");
        List<String> sampleOut = SampleExtractionLogic.extraGeneIds("minecraft:chicken", List.of("glow"), List.of());
        check(sampleOut.equals(List.of("crystal")) && !sampleOriginalCalled.get(),
                "SAMPLE_EXTRACTION production TAKEOVER skips original extra-gene computation");

        // 7) MACHINE_PROCESSING / MACHINE_ENERGY production helper TAKEOVER paths.
        reset();
        ext = GeneCoreApi.extensions();
        AtomicBoolean machineTimeCalled = new AtomicBoolean(true);
        check(ext.control(ext("lazyprod:machine.time", "lazyprod", 50), MechanicPoint.MACHINE_PROCESSING,
                ExtensionMode.TAKEOVER, ctx -> {
                    machineTimeCalled.set(ctx.originalCalled());
                    return MechanicResult.takeover(77);
                }), "MACHINE_PROCESSING TAKEOVER registers");
        check(Stage05MachineTestSupport.scaledTime("genecore:pcr_cycler", 200) == 77 && !machineTimeCalled.get(),
                "MACHINE_PROCESSING production TAKEOVER skips original EnergyBalanceMath call");
        reset();
        ext = GeneCoreApi.extensions();
        AtomicBoolean machineEnergyCalled = new AtomicBoolean(true);
        check(ext.control(ext("lazyprod:machine.energy", "lazyprod", 50), MechanicPoint.MACHINE_ENERGY,
                ExtensionMode.TAKEOVER, ctx -> {
                    machineEnergyCalled.set(ctx.originalCalled());
                    return MechanicResult.takeover(888);
                }), "MACHINE_ENERGY TAKEOVER registers");
        check(Stage05MachineTestSupport.cycleEnergy("genecore:pcr_cycler", 5000) == 888
                && !machineEnergyCalled.get(),
                "MACHINE_ENERGY production TAKEOVER skips original EnergyBalanceMath call");

        // 8) Source audit: all production call-site files use lazy entries, no eager ExtensionHooks.mechanic remains.
        for (String relative : List.of(
                "src/main/java/com/genecore/genecore/Gene.java",
                "src/main/java/com/genecore/compat/GeneCompatibilityRules.java",
                "src/main/java/com/genecore/genecore/MutationRiskEngine.java",
                "src/main/java/com/genecore/foundation/breeding/GenomeInheritance.java",
                "src/main/java/com/genecore/genecore/SampleExtractionLogic.java",
                "src/main/java/com/genecore/genecore/EmbryoEditorPreview.java",
                "src/main/java/com/genecore/machine/AbstractMachineBlockEntity.java",
                "src/main/java/com/genecore/foundation/phenotype/PhenotypeResolver.java",
                "src/main/java/com/genecore/foundation/phenotype/AppearanceResolver.java",
                "src/main/java/com/genecore/genecore/PhenotypeRuntime.java",
                "src/main/java/com/genecore/foundation/expression/ExpressionService.java")) {
            String source = read(ROOT.resolve(relative));
            check(source.contains("mechanicLazy") || source.contains("booleanMechanicLazy"),
                    "production call-site file uses lazy mechanic entry: " + relative);
            check(!source.contains("ExtensionHooks.mechanic(") && !source.contains("ExtensionHooks.booleanMechanic(")
                    && !source.contains("ExtensionHooks.intMechanic("),
                    "production call-site file has no eager mechanic call: " + relative);
        }
    }

    private static void snapshotRestoresCountersAndDiagnosticSequence() {
        reset();
        long compiledBefore = GeneCoreApi.mechanicCompilationCount();
        int diagnosticsBefore = GeneCoreApi.mechanicDiagnostics().size();
        Object snapshot = Stage05ReviewFixTestSupport.captureOverrideSnapshot();
        run(MechanicPoint.EMBRYO_PREVIEW, "base");
        check(GeneCoreApi.mechanicCompilationCount() == compiledBefore + 1,
                "probe execution increments compiled snapshot counter");
        ExtensionOverrides ext = GeneCoreApi.extensions();
        check(!ext.control(ExtensionDescriptor.builder("snap:bad", "snap", "1.0.0").targetSystem("mechanic").build(),
                MechanicPoint.EMBRYO_PREVIEW, ExtensionMode.TAKEOVER,
                MechanicControlOptions.builder().replaces("snap:bad").build(),
                ctx -> MechanicResult.takeover("x"), null), "probe invalid options rejected");
        List<MechanicDiagnostic> probeDiagnostics = GeneCoreApi.mechanicDiagnostics();
        check(probeDiagnostics.size() == diagnosticsBefore + 1, "probe diagnostic recorded");
        long probeSequence = probeDiagnostics.get(probeDiagnostics.size() - 1).sequence();
        Stage05ReviewFixTestSupport.restoreOverrideSnapshot(snapshot);
        check(GeneCoreApi.mechanicCompilationCount() == compiledBefore,
                "transaction snapshot restores compiled snapshot counter");
        check(GeneCoreApi.mechanicDiagnostics().size() == diagnosticsBefore,
                "transaction snapshot restores bounded diagnostics");
        ExtensionDescriptor secondBad = ExtensionDescriptor.builder("snap:bad2", "snap", "1.0.0")
                .targetSystem("mechanic").build();
        check(!ext.control(secondBad, MechanicPoint.EMBRYO_PREVIEW, ExtensionMode.TAKEOVER,
                MechanicControlOptions.builder().replaces("snap:bad2").build(),
                ctx -> MechanicResult.takeover("x"), null), "second invalid options rejected after restore");
        List<MechanicDiagnostic> afterRestore = GeneCoreApi.mechanicDiagnostics();
        check(afterRestore.size() == diagnosticsBefore + 1
                && afterRestore.get(afterRestore.size() - 1).sequence() == probeSequence,
                "transaction snapshot restores diagnostic sequence monotonically");
    }

    private static void preFailureConflictReportsDependencyInactiveWrapper() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        check(ext.control(ext("probe:conflict-a", "probe", 50), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.TAKEOVER, MechanicControlOptions.builder()
                        .conflictPolicy(MechanicConflictPolicy.FAIL_CLOSED)
                        .conflictsWith("probe:conflict-b").build(),
                ctx -> MechanicResult.takeover("conflict-a"), null),
                "FAIL_CLOSED conflict-a TAKEOVER registers");
        check(ext.control(ext("probe:conflict-b", "probe", 40), MechanicPoint.EMBRYO_PREVIEW,
                ExtensionMode.TAKEOVER, ctx -> MechanicResult.takeover("conflict-b"), null),
                "conflict-b TAKEOVER registers");
        AtomicInteger wrapperCalls = new AtomicInteger();
        check(ext.wrap(ext("probe:dep-wrap", "probe", 30), MechanicPoint.EMBRYO_PREVIEW,
                MechanicControlOptions.builder().dependsOn("probe:missing").build(), new MechanicWrapper() {
                    @Override public MechanicResult before(MechanicContext context) {
                        wrapperCalls.incrementAndGet();
                        return MechanicResult.pass();
                    }

                    @Override public Object after(MechanicContext context, Object result) {
                        wrapperCalls.incrementAndGet();
                        return result;
                    }
                }), "dependency-gated WRAP registers for preFailure test");

        MechanicOutcome outcome = run(MechanicPoint.EMBRYO_PREVIEW, "base");
        check(outcome.status() == MechanicStatus.FAILED && outcome.failed()
                && !outcome.cancelled() && !outcome.disabled()
                && outcome.error().contains("MECHANIC_CONFLICT")
                && outcome.executor().equals("genecore:compiler"),
                "preFailure conflict outcome remains FAILED with compiler executor and conflict error");
        check(wrapperCalls.get() == 0,
                "preFailure conflict does not execute dependency-gated WRAP before/after");
        List<MechanicControllerInfo> controllers = GeneCoreApi.mechanicControllers(MechanicPoint.EMBRYO_PREVIEW);
        List<MechanicControllerInfo> depWrapInfos = controllers.stream()
                .filter(info -> info.extensionId().equals("probe:dep-wrap")).toList();
        check(depWrapInfos.size() == 1 && depWrapInfos.get(0).state() == MechanicControlState.DEPENDENCY_INACTIVE
                && depWrapInfos.get(0).detail().contains("probe:missing")
                && !depWrapInfos.get(0).controller(),
                "preFailure conflict still reports dependency-gated WRAP as DEPENDENCY_INACTIVE: " + depWrapInfos);
        MechanicControllerInfo conflictA = controllers.stream()
                .filter(info -> info.extensionId().equals("probe:conflict-a")).findFirst().orElse(null);
        MechanicControllerInfo conflictB = controllers.stream()
                .filter(info -> info.extensionId().equals("probe:conflict-b")).findFirst().orElse(null);
        check(conflictA != null && conflictA.state() == MechanicControlState.SUPPRESSED
                && conflictB != null && conflictB.state() == MechanicControlState.SUPPRESSED,
                "preFailure conflict keeps both conflict participants SUPPRESSED");
    }

    private static void sampleExtractionLazyOriginalInvocationCounts() {
        AtomicInteger calls = new AtomicInteger();
        Stage05SampleExtractionTestSupport.setOriginalInvocationObserver(mode -> calls.incrementAndGet());
        try {
            // Successful TAKEOVER: both SampleExtractionLogic paths must not invoke the supplier after the pipeline.
            reset();
            ExtensionOverrides ext = GeneCoreApi.extensions();
            check(ext.control(ext("sample:takeover", "sample", 50), MechanicPoint.SAMPLE_EXTRACTION,
                    ExtensionMode.TAKEOVER, ctx -> MechanicResult.takeover(List.of("crystal"))),
                    "SAMPLE_EXTRACTION TAKEOVER registers for supplier-count test");
            calls.set(0);
            List<String> takeoverExtra = SampleExtractionLogic.extraGeneIds("minecraft:chicken",
                    List.of("glow"), List.of());
            int takeoverExtraCalls = calls.get();
            check(takeoverExtra.equals(List.of("crystal")) && takeoverExtraCalls == 0,
                    "extraGeneIds TAKEOVER does not invoke original supplier after pipeline: " + takeoverExtraCalls);
            calls.set(0);
            Set<String> takeoverGuaranteed = SampleExtractionLogic.guaranteedGeneIds("minecraft:chicken",
                    List.of("glow"));
            int takeoverGuaranteedCalls = calls.get();
            check(takeoverGuaranteed.equals(Set.of("crystal")) && takeoverGuaranteedCalls == 0,
                    "guaranteedGeneIds TAKEOVER does not invoke original supplier after pipeline: "
                            + takeoverGuaranteedCalls);

            // Successful REPLACE: both paths must not invoke the supplier after the pipeline.
            reset();
            ext = GeneCoreApi.extensions();
            check(ext.control(ext("sample:replace", "sample", 50), MechanicPoint.SAMPLE_EXTRACTION,
                    ExtensionMode.REPLACE, ctx -> MechanicResult.replace(List.of("crystal"))),
                    "SAMPLE_EXTRACTION REPLACE registers for supplier-count test");
            calls.set(0);
            List<String> replaceExtra = SampleExtractionLogic.extraGeneIds("minecraft:chicken",
                    List.of("glow"), List.of());
            int replaceExtraCalls = calls.get();
            check(replaceExtra.equals(List.of("crystal")) && replaceExtraCalls == 0,
                    "extraGeneIds REPLACE does not invoke original supplier after pipeline: " + replaceExtraCalls);
            calls.set(0);
            Set<String> replaceGuaranteed = SampleExtractionLogic.guaranteedGeneIds("minecraft:chicken",
                    List.of("glow"));
            int replaceGuaranteedCalls = calls.get();
            check(replaceGuaranteed.equals(Set.of("crystal")) && replaceGuaranteedCalls == 0,
                    "guaranteedGeneIds REPLACE does not invoke original supplier after pipeline: "
                            + replaceGuaranteedCalls);

            // Default path: original supplier is invoked exactly once by the pipeline (not again afterwards).
            reset();
            calls.set(0);
            List<String> defaultExtra = SampleExtractionLogic.extraGeneIds("minecraft:chicken",
                    List.of("glow"), List.of());
            int defaultExtraCalls = calls.get();
            check(defaultExtra.equals(List.of("glow")) && defaultExtraCalls == 1,
                    "extraGeneIds default path invokes original supplier exactly once: " + defaultExtraCalls);
            calls.set(0);
            Set<String> defaultGuaranteed = SampleExtractionLogic.guaranteedGeneIds("minecraft:chicken",
                    List.of("glow"));
            int defaultGuaranteedCalls = calls.get();
            check(defaultGuaranteed.equals(Set.of("glow")) && defaultGuaranteedCalls == 1,
                    "guaranteedGeneIds default path invokes original supplier exactly once: "
                            + defaultGuaranteedCalls);

            // CANCELLED: empty result and no original supplier invocation.
            reset();
            ext = GeneCoreApi.extensions();
            check(ext.control(ext("sample:cancel", "sample", 50), MechanicPoint.SAMPLE_EXTRACTION,
                    ExtensionMode.CANCEL, null), "SAMPLE_EXTRACTION CANCEL registers for supplier-count test");
            calls.set(0);
            List<String> cancelExtra = SampleExtractionLogic.extraGeneIds("minecraft:chicken",
                    List.of("glow"), List.of());
            Set<String> cancelGuaranteed = SampleExtractionLogic.guaranteedGeneIds("minecraft:chicken",
                    List.of("glow"));
            check(cancelExtra.isEmpty() && cancelGuaranteed.isEmpty() && calls.get() == 0,
                    "CANCELLED sample extraction returns empty collections without invoking original supplier");

            // FAILED (FAIL_CLOSED): empty result and no original supplier invocation.
            reset();
            ext = GeneCoreApi.extensions();
            check(ext.control(ext("sample:failed", "sample", 50), MechanicPoint.SAMPLE_EXTRACTION,
                    ExtensionMode.TAKEOVER, failClosedOptions(),
                    ctx -> MechanicResult.failed("sample-forced-failure"), null),
                    "SAMPLE_EXTRACTION FAIL_CLOSED failure registers for supplier-count test");
            calls.set(0);
            List<String> failedExtra = SampleExtractionLogic.extraGeneIds("minecraft:chicken",
                    List.of("glow"), List.of());
            Set<String> failedGuaranteed = SampleExtractionLogic.guaranteedGeneIds("minecraft:chicken",
                    List.of("glow"));
            check(failedExtra.isEmpty() && failedGuaranteed.isEmpty() && calls.get() == 0,
                    "FAILED sample extraction returns empty collections without invoking original supplier");

            // Non-collection hook value still falls back to the original supplier once.
            reset();
            ext = GeneCoreApi.extensions();
            check(ext.control(ext("sample:invalid", "sample", 50), MechanicPoint.SAMPLE_EXTRACTION,
                    ExtensionMode.REPLACE, ctx -> MechanicResult.replace("not-a-collection")),
                    "SAMPLE_EXTRACTION non-collection REPLACE registers for fallback test");
            calls.set(0);
            List<String> fallbackExtra = SampleExtractionLogic.extraGeneIds("minecraft:chicken",
                    List.of("glow"), List.of());
            int fallbackExtraCalls = calls.get();
            calls.set(0);
            Set<String> fallbackGuaranteed = SampleExtractionLogic.guaranteedGeneIds("minecraft:chicken",
                    List.of("glow"));
            int fallbackGuaranteedCalls = calls.get();
            check(fallbackExtra.equals(List.of("glow")) && fallbackExtraCalls == 1
                    && fallbackGuaranteed.equals(Set.of("glow")) && fallbackGuaranteedCalls == 1,
                    "non-collection outcome falls back to original supplier exactly once per path");
        } finally {
            Stage05SampleExtractionTestSupport.setOriginalInvocationObserver(null);
        }
    }

    private static void legacyIntMechanicFailedNeverReturnsBase() {
        reset();
        ExtensionOverrides ext = GeneCoreApi.extensions();
        check(ext.control(ext("intfail:legacy", "intfail", 50), MechanicPoint.MACHINE_PROCESSING,
                ExtensionMode.REPLACE, failClosedOptions(),
                ctx -> MechanicResult.failed("forced-int-failure"), null),
                "FAIL_CLOSED int failure hook registers");
        int zeroZero = ExtensionHooks.intMechanic(MechanicPoint.MACHINE_PROCESSING, "target", Map.of(), 0, 0);
        check(zeroZero == Integer.MIN_VALUE && zeroZero != 0,
                "legacy intMechanic FAILED base=0 onCancel=0 returns non-base Integer.MIN_VALUE sentinel: " + zeroZero);
        int equalNonZero = ExtensionHooks.intMechanic(MechanicPoint.MACHINE_PROCESSING, "target", Map.of(),
                200, 200);
        check(equalNonZero == 0 && equalNonZero != 200,
                "legacy intMechanic FAILED base=200 onCancel=200 returns 0 (non-base): " + equalNonZero);
        int zeroSeven = ExtensionHooks.intMechanic(MechanicPoint.MACHINE_PROCESSING, "target", Map.of(), 0, 7);
        check(zeroSeven == 7 && zeroSeven != 0,
                "legacy intMechanic FAILED base=0 onCancel=7 returns 7: " + zeroSeven);
        int twoHundredZero = ExtensionHooks.intMechanic(MechanicPoint.MACHINE_PROCESSING, "target", Map.of(),
                200, 0);
        check(twoHundredZero == 0 && twoHundredZero != 200,
                "legacy intMechanic FAILED base=200 onCancel=0 returns 0: " + twoHundredZero);
    }

    private static void serverClientIsolationSourceCheck() throws IOException {
        Path mechanicDir = ROOT.resolve("src/main/java/com/genecore/foundation/mechanic");
        try (var stream = Files.list(mechanicDir)) {
            for (Path file : stream.toList()) {
                String text = Files.readString(file, StandardCharsets.UTF_8);
                check(!text.contains("net.minecraft.client") && !text.contains("com.mojang.blaze3d"),
                        "mechanic pipeline source " + file.getFileName() + " has no client/render imports");
                check(!text.contains("java.lang.reflect") && !text.contains("sun.misc.Unsafe"),
                        "mechanic pipeline source " + file.getFileName() + " avoids reflection");
            }
        }
        String api = read(ROOT.resolve("src/main/java/com/genecore/api/GeneCoreApi.java"));
        for (String banned : List.of("remove", "replace", "unregister", "disable", "delete", "override")) {
            // Existing public query/diagnostic methods added in Stage05 must not introduce destructive names.
            for (String method : List.of("mechanicControllers(", "mechanicController(", "mechanicTrace(",
                    "mechanicDiagnostics(", "mechanicCompilationCount(")) {
                int idx = api.indexOf("public static " + apiReturnHint(api, method) + " " + method);
                if (idx >= 0) {
                    String line = api.substring(idx, api.indexOf('(', idx));
                    check(!line.toLowerCase().contains(banned),
                            "GeneCoreApi Stage05 method avoids banned destructive token: " + method);
                }
            }
        }
    }

    private static String apiReturnHint(String api, String method) {
        int idx = api.indexOf(" " + method);
        if (idx < 0) {
            return "";
        }
        int start = api.lastIndexOf("public static ", idx);
        if (start < 0) {
            return "";
        }
        String prefix = api.substring(start + "public static ".length(), idx).trim();
        return prefix;
    }

    private static String allMainJavaSource() {
        StringBuilder sb = new StringBuilder();
        Path main = ROOT.resolve("src/main/java");
        try (var walk = Files.walk(main)) {
            for (Path file : walk.filter(p -> p.toString().endsWith(".java")).toList()) {
                sb.append(Files.readString(file, StandardCharsets.UTF_8)).append('\n');
            }
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
        return sb.toString();
    }

    private static String read(Path path) {
        try {
            return Files.readString(path, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static int occurrences(String text, String token) {
        int count = 0;
        int index = 0;
        while ((index = text.indexOf(token, index)) >= 0) {
            count++;
            index += token.length();
        }
        return count;
    }
}
