package com.genecore.foundation.mechanic;

import com.genecore.api.ExtensionMode;
import com.genecore.api.MechanicContext;
import com.genecore.api.MechanicDecision;
import com.genecore.api.MechanicExecutionPhase;
import com.genecore.api.MechanicFailurePolicy;
import com.genecore.api.MechanicOutcome;
import com.genecore.api.MechanicPoint;
import com.genecore.api.MechanicResult;
import com.genecore.api.MechanicStatus;
import com.genecore.api.MechanicTraceStep;
import com.genecore.api.MechanicWrapper;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Stage 05 unified mechanic execution pipeline.
 *
 * <p>Semantics summary (full details in docs/stage05):</p>
 * <ul>
 *   <li>Compiled active contributions run in deterministic order (priority desc, extensionId asc,
 *       registration sequence asc; legacy entries keep historical load order tie-break).</li>
 *   <li>TAKEOVER is exclusive: the highest deterministic active TAKEOVER runs alone; every other
 *       contribution, wrapper and the original implementation is suppressed.</li>
 *   <li>REPLACE owns the original/default: higher-priority entries may run first, wrappers still
 *       wrap the result, lower entries/default are skipped; on failure inline fallback, explicit
 *       FALLBACK entries and finally the original implementation are tried unless fail-closed.</li>
 *   <li>APPEND/MODIFY update the working value/context and continue; CANCEL stops this invocation
 *       (not recoverable by lower contributions); DISABLE disables the mechanism/provider with
 *       status DISABLED; both are terminal for lower contributions and skip wrappers.</li>
 *   <li>WRAP runs before contributions in order and after the final result in reverse (onion).</li>
 *   <li>FALLBACK runs only after a failure (inline fallback, explicit FALLBACK entries, original
 *       implementation recovery).</li>
 *   <li>Exceptions/failures are isolated, recorded in errors/trace and never silently reported as
 *       normal success; a failed terminal owner falls back per its failure policy.</li>
 *   <li>Re-entering the same {@link MechanicPoint} on one thread is blocked with status FAILED and
 *       error code MECHANIC_RECURSION.</li>
 * </ul>
 */
public final class MechanicPipeline {
    private static final ThreadLocal<ArrayDeque<MechanicPoint>> ACTIVE_STACK =
            ThreadLocal.withInitial(ArrayDeque::new);

    private MechanicPipeline() {
    }

    public static MechanicOutcome execute(MechanicPoint point, String targetId, Map<String, Object> data,
            Object eagerBaseValue, boolean lazyOriginal, Supplier<Object> originalSupplier,
            MechanicCompiler.CompiledPoint compiled) {
        if (point == null) {
            return new MechanicOutcome(MechanicDecision.PASS, eagerBaseValue);
        }
        ArrayDeque<MechanicPoint> stack = ACTIVE_STACK.get();
        if (stack.contains(point)) {
            String error = "MECHANIC_RECURSION:" + point.id();
            ArrayList<MechanicTraceStep> trace = new ArrayList<>();
            trace.add(new MechanicTraceStep(0, point, targetId, "genecore", "genecore", "recursion-guard", null,
                    MechanicExecutionPhase.PRECHECK, MechanicStatus.FAILED, error, true, 0L));
            return new MechanicOutcome(MechanicDecision.PASS, MechanicStatus.FAILED, eagerBaseValue,
                    "genecore", "recursion-guard", List.of(), false, false, false, error, List.of(error), trace);
        }
        stack.push(point);
        try {
            return run(point, targetId, data, eagerBaseValue, lazyOriginal, originalSupplier,
                    compiled == null ? new MechanicCompiler.CompiledPoint(List.of(), List.of(), List.of(),
                            List.of(), "", "", "") : compiled);
        } finally {
            stack.pop();
            if (stack.isEmpty()) {
                ACTIVE_STACK.remove();
            }
        }
    }

    private static MechanicContext hook(ExecutionContext context) {
        return (MechanicContext) context;
    }

    private static MechanicOutcome run(MechanicPoint point, String targetId, Map<String, Object> data,
            Object eagerBaseValue, boolean lazyOriginal, Supplier<Object> originalSupplier,
            MechanicCompiler.CompiledPoint compiled) {
        ExecutionContext context = new MechanicContext(point, targetId, data, eagerBaseValue, !lazyOriginal);
        TraceLog log = new TraceLog(point, targetId);
        log.add("genecore", "genecore", "pipeline", null, MechanicExecutionPhase.CREATED,
                MechanicStatus.SUCCESS, "created", false, 0L);
        if (!compiled.preFailure().isEmpty()) {
            context.setPhase(MechanicExecutionPhase.PRECHECK);
            context.addError(compiled.preFailure());
            log.add("genecore", "genecore", "compiler", null, MechanicExecutionPhase.PRECHECK,
                    MechanicStatus.FAILED, compiled.preFailure(), false, 0L);
            return complete(context, log, MechanicStatus.FAILED, MechanicDecision.PASS, eagerBaseValue,
                    "genecore:compiler", "compiler", false, false, false);
        }
        if (!compiled.suppressed().isEmpty()) {
            context.setPhase(MechanicExecutionPhase.PRECHECK);
            for (MechanicSuppressed suppressed : compiled.suppressed()) {
                log.add(suppressed.extensionId(), suppressed.ownerModId(), suppressed.hookId(), suppressed.mode(),
                        MechanicExecutionPhase.PRECHECK, MechanicStatus.DISABLED, suppressed.reason(), false, 0L);
                if (suppressed.conflict()) {
                    log.recordConflict(suppressed.extensionId() + "<-" + suppressed.reason());
                }
            }
        }
        OriginalAccess original = new OriginalAccess(lazyOriginal, originalSupplier);
        MechanicContribution takeover = null;
        for (MechanicContribution contribution : compiled.contributions()) {
            if (contribution.mode() == ExtensionMode.TAKEOVER) {
                takeover = contribution;
                break;
            }
        }
        if (takeover != null) {
            return runTakeover(context, log, original, compiled, takeover);
        }
        return runNormal(context, log, original, compiled);
    }

    // ------------------------------------------------------------------ exclusive TAKEOVER path

    private static MechanicOutcome runTakeover(ExecutionContext context, TraceLog log, OriginalAccess original,
            MechanicCompiler.CompiledPoint compiled, MechanicContribution takeover) {
        ArrayList<MechanicContribution> fallbacks = new ArrayList<>();
        for (MechanicContribution contribution : compiled.contributions()) {
            if (contribution != takeover && contribution.mode() == ExtensionMode.FALLBACK) {
                fallbacks.add(contribution);
            }
        }
        context.setActor(takeover.extensionId(), takeover.ownerModId(), takeover.hookId(), ExtensionMode.TAKEOVER);
        context.setPhase(MechanicExecutionPhase.CONTRIBUTION);
        long start = System.nanoTime();
        MechanicResult result = null;
        String failure = "";
        try {
            result = normalize(takeover.hook() == null ? MechanicResult.pass() : takeover.hook().apply(hook(context)));
        } catch (Throwable ex) {
            rethrowIfFatal(ex);
            failure = exceptionText("TAKEOVER", takeover, ex);
            context.addError(failure);
            log.add(takeover.extensionId(), takeover.ownerModId(), takeover.hookId(), ExtensionMode.TAKEOVER,
                    MechanicExecutionPhase.CONTRIBUTION, MechanicStatus.FAILED, failure, true,
                    System.nanoTime() - start);
        }
        boolean failed = !failure.isEmpty();
        if (!failed && result.status() == MechanicStatus.FAILED) {
            failure = result.error().isEmpty() ? "TAKEOVER_FAILED:" + takeover.qualifiedHookId() : result.error();
            context.addError(failure);
            log.add(takeover.extensionId(), takeover.ownerModId(), takeover.hookId(), ExtensionMode.TAKEOVER,
                    MechanicExecutionPhase.CONTRIBUTION, MechanicStatus.FAILED, failure, true,
                    System.nanoTime() - start);
            failed = true;
        }
        if (!failed && (context.cancelled() || result.cancelled())) {
            MechanicStatus status = result.status() == MechanicStatus.DISABLED ? MechanicStatus.DISABLED
                    : MechanicStatus.CANCELLED;
            String detail = context.cancelled() && !context.cancelReason().isEmpty() ? context.cancelReason()
                    : "takeover_" + status.name().toLowerCase();
            log.add(takeover.extensionId(), takeover.ownerModId(), takeover.hookId(), ExtensionMode.TAKEOVER,
                    MechanicExecutionPhase.CONTRIBUTION, status, detail, false, System.nanoTime() - start);
            return complete(context, log, status, MechanicDecision.CANCEL, null, takeover.extensionId(),
                    takeover.hookId(), false, false, false);
        }
        if (!failed) {
            Object value = result.hasValue() ? result.value() : context.value();
            context.setValue(value);
            context.addModifier(takeover.extensionId());
            log.add(takeover.extensionId(), takeover.ownerModId(), takeover.hookId(), ExtensionMode.TAKEOVER,
                    MechanicExecutionPhase.CONTRIBUTION, MechanicStatus.TAKEN_OVER, "takeover_exclusive", false,
                    System.nanoTime() - start);
            return complete(context, log, MechanicStatus.TAKEN_OVER, MechanicDecision.REPLACE, value,
                    takeover.extensionId(), takeover.hookId(), false, false, false);
        }

        // TAKEOVER failed: recovery chain inline fallback -> explicit FALLBACK entries -> original (unless fail-closed).
        Partial inline = tryInlineFallback(takeover, context, log);
        if (inline != null) {
            return completePartial(context, log, inline, List.of(), true);
        }
        Partial explicit = tryFallbackEntries(fallbacks, context, log);
        if (explicit != null) {
            return completePartial(context, log, explicit, List.of(), true);
        }
        if (takeover.options().failurePolicy() == MechanicFailurePolicy.FAIL_CLOSED) {
            log.add(takeover.extensionId(), takeover.ownerModId(), takeover.hookId(), ExtensionMode.TAKEOVER,
                    MechanicExecutionPhase.COMPLETED, MechanicStatus.FAILED, "failure_policy=FAIL_CLOSED", false, 0L);
            return complete(context, log, MechanicStatus.FAILED, MechanicDecision.PASS, context.value(),
                    takeover.extensionId(), takeover.hookId(), false, false, true);
        }
        if (original.ensure(context, log)) {
            Object value = context.value();
            log.add("genecore", "genecore", "original", null, MechanicExecutionPhase.ORIGINAL,
                    MechanicStatus.FALLBACK, "takeover_original_fallback", false, 0L);
            return complete(context, log, MechanicStatus.FALLBACK, MechanicDecision.PASS, value,
                    "genecore:original", "original", true, false, true);
        }
        return complete(context, log, MechanicStatus.FAILED, MechanicDecision.PASS, context.value(),
                "genecore:original", "original", false, false, true);
    }

    // ------------------------------------------------------------------ normal (non-TAKEOVER) path

    private static MechanicOutcome runNormal(ExecutionContext context, TraceLog log, OriginalAccess original,
            MechanicCompiler.CompiledPoint compiled) {
        ArrayList<MechanicContribution> entries = new ArrayList<>();
        ArrayList<MechanicContribution> fallbacks = new ArrayList<>();
        for (MechanicContribution contribution : compiled.contributions()) {
            if (contribution.mode() == ExtensionMode.FALLBACK) {
                fallbacks.add(contribution);
            } else if (contribution.mode() != ExtensionMode.TAKEOVER) {
                entries.add(contribution);
            }
        }
        List<MechanicWrapperBinding> wrappers = compiled.wrappers();
        boolean hadFailure = false;
        boolean terminalFailure = false;
        boolean failClosedFailure = false;
        boolean modified = false;
        boolean fallbackAttempted = false;
        boolean originalFailed = false;
        Object originalBefore = context.value();

        // WRAP before phase (highest priority outermost; deterministic order).
        if (!wrappers.isEmpty()) {
            if (!original.ensure(context, log)) {
                originalFailed = true;
                hadFailure = true;
                terminalFailure = true;
            }
            for (MechanicWrapperBinding wrapper : wrappers) {
                context.setActor(wrapper.extensionId(), wrapper.ownerModId(), wrapper.hookId(), ExtensionMode.WRAP);
                context.setPhase(MechanicExecutionPhase.WRAPPER_BEFORE);
                long start = System.nanoTime();
                Object beforeValue = context.value();
                try {
                    MechanicResult before = normalize(wrapper.wrapper().before(hook(context)));
                    if (before.status() == MechanicStatus.FAILED) {
                        String error = before.error().isEmpty() ? "WRAP_BEFORE_FAILED:" + wrapper.extensionId() : before.error();
                        context.addError(error);
                        hadFailure = true;
                        log.add(wrapper.extensionId(), wrapper.ownerModId(), wrapper.hookId(), ExtensionMode.WRAP,
                                MechanicExecutionPhase.WRAPPER_BEFORE, MechanicStatus.FAILED, error, true,
                                System.nanoTime() - start);
                        continue;
                    }
                    if (context.cancelled() || before.cancelled()) {
                        MechanicStatus status = before.status() == MechanicStatus.DISABLED ? MechanicStatus.DISABLED
                                : MechanicStatus.CANCELLED;
                        String detail = context.cancelled() && !context.cancelReason().isEmpty() ? context.cancelReason()
                                : "wrap_before_" + status.name().toLowerCase();
                        log.add(wrapper.extensionId(), wrapper.ownerModId(), wrapper.hookId(), ExtensionMode.WRAP,
                                MechanicExecutionPhase.WRAPPER_BEFORE, status, detail, false,
                                System.nanoTime() - start);
                        return complete(context, log, status, MechanicDecision.CANCEL, null, wrapper.extensionId(),
                                wrapper.hookId(), false, false, false);
                    }
                    if (before.hasValue() && (before.decision() == MechanicDecision.REPLACE
                            || before.status() == MechanicStatus.MODIFIED)) {
                        context.setValue(before.value());
                        context.addModifier(wrapper.extensionId());
                        modified = true;
                        log.add(wrapper.extensionId(), wrapper.ownerModId(), wrapper.hookId(), ExtensionMode.WRAP,
                                MechanicExecutionPhase.WRAPPER_BEFORE, MechanicStatus.MODIFIED, "before_value", false,
                                System.nanoTime() - start);
                    } else {
                        if (!Objects.equals(beforeValue, context.value())) {
                            context.addModifier(wrapper.extensionId());
                            modified = true;
                            log.add(wrapper.extensionId(), wrapper.ownerModId(), wrapper.hookId(), ExtensionMode.WRAP,
                                    MechanicExecutionPhase.WRAPPER_BEFORE, MechanicStatus.MODIFIED, "before_mutated", false,
                                    System.nanoTime() - start);
                        } else {
                            log.add(wrapper.extensionId(), wrapper.ownerModId(), wrapper.hookId(), ExtensionMode.WRAP,
                                    MechanicExecutionPhase.WRAPPER_BEFORE, MechanicStatus.SUCCESS, "before_pass", false,
                                    System.nanoTime() - start);
                        }
                    }
                } catch (Throwable ex) {
                    rethrowIfFatal(ex);
                    String error = exceptionText("WRAP_BEFORE", null, ex) + "[" + wrapper.extensionId() + "]";
                    context.addError(error);
                    hadFailure = true;
                    log.add(wrapper.extensionId(), wrapper.ownerModId(), wrapper.hookId(), ExtensionMode.WRAP,
                            MechanicExecutionPhase.WRAPPER_BEFORE, MechanicStatus.FAILED, error, true,
                            System.nanoTime() - start);
                }
            }
        }

        Partial terminal = null;
        for (MechanicContribution entry : entries) {
            ExtensionMode mode = entry.mode();
            context.setActor(entry.extensionId(), entry.ownerModId(), entry.hookId(), mode);
            context.setPhase(MechanicExecutionPhase.CONTRIBUTION);
            long start = System.nanoTime();
            if (mode == ExtensionMode.CANCEL || mode == ExtensionMode.DISABLE) {
                if (entry.hook() == null) {
                    MechanicStatus status = mode == ExtensionMode.DISABLE ? MechanicStatus.DISABLED
                            : MechanicStatus.CANCELLED;
                    log.add(entry.extensionId(), entry.ownerModId(), entry.hookId(), mode,
                            MechanicExecutionPhase.CONTRIBUTION, status, "unconditional_" + mode.id(), false,
                            System.nanoTime() - start);
                    return complete(context, log, status, MechanicDecision.CANCEL, null, entry.extensionId(),
                            entry.hookId(), false, false, false);
                }
                try {
                    MechanicResult result = normalize(entry.hook().apply(hook(context)));
                    if (result.status() == MechanicStatus.FAILED) {
                        String error = result.error().isEmpty() ? "HOOK_FAILED:" + entry.qualifiedHookId() : result.error();
                        context.addError(error);
                        hadFailure = true;
                        log.add(entry.extensionId(), entry.ownerModId(), entry.hookId(), mode,
                                MechanicExecutionPhase.CONTRIBUTION, MechanicStatus.FAILED, error, true,
                                System.nanoTime() - start);
                        continue;
                    }
                    if (context.cancelled() || result.cancelled()) {
                        MechanicStatus status = result.status() == MechanicStatus.DISABLED || mode == ExtensionMode.DISABLE
                                ? MechanicStatus.DISABLED : MechanicStatus.CANCELLED;
                        String detail = context.cancelled() && !context.cancelReason().isEmpty() ? context.cancelReason()
                                : mode.id();
                        log.add(entry.extensionId(), entry.ownerModId(), entry.hookId(), mode,
                                MechanicExecutionPhase.CONTRIBUTION, status, detail, false, System.nanoTime() - start);
                        return complete(context, log, status, MechanicDecision.CANCEL, null, entry.extensionId(),
                                entry.hookId(), false, false, false);
                    }
                    if (result.decision() == MechanicDecision.REPLACE) {
                        Object value = result.hasValue() ? result.value() : context.value();
                        context.setValue(value);
                        context.addModifier(entry.extensionId());
                        log.add(entry.extensionId(), entry.ownerModId(), entry.hookId(), mode,
                                MechanicExecutionPhase.CONTRIBUTION, MechanicStatus.REPLACED, "predicate_replace", false,
                                System.nanoTime() - start);
                        return complete(context, log, MechanicStatus.REPLACED, MechanicDecision.REPLACE, value,
                                entry.extensionId(), entry.hookId(), false, false, false);
                    }
                    if (result.status() == MechanicStatus.MODIFIED && result.hasValue()) {
                        context.setValue(result.value());
                        context.addModifier(entry.extensionId());
                        modified = true;
                        log.add(entry.extensionId(), entry.ownerModId(), entry.hookId(), mode,
                                MechanicExecutionPhase.CONTRIBUTION, MechanicStatus.MODIFIED, "predicate_modified", false,
                                System.nanoTime() - start);
                    } else {
                        log.add(entry.extensionId(), entry.ownerModId(), entry.hookId(), mode,
                                MechanicExecutionPhase.CONTRIBUTION, MechanicStatus.SUCCESS, "predicate_pass", false,
                                System.nanoTime() - start);
                    }
                } catch (Throwable ex) {
                    rethrowIfFatal(ex);
                    String error = exceptionText(mode.id().toUpperCase(), entry, ex);
                    context.addError(error);
                    hadFailure = true;
                    log.add(entry.extensionId(), entry.ownerModId(), entry.hookId(), mode,
                            MechanicExecutionPhase.CONTRIBUTION, MechanicStatus.FAILED, error, true,
                            System.nanoTime() - start);
                }
                continue;
            }

            if (mode == ExtensionMode.APPEND || mode == ExtensionMode.MODIFY
                    || (mode == ExtensionMode.REPLACE && entry.legacy())) {
                if (!original.ensure(context, log)) {
                    originalFailed = true;
                    hadFailure = true;
                    terminalFailure = true;
                }
            }
            Object valueBefore = context.value();
            MechanicResult result;
            try {
                result = normalize(entry.hook() == null ? MechanicResult.pass() : entry.hook().apply(hook(context)));
            } catch (Throwable ex) {
                rethrowIfFatal(ex);
                String error = exceptionText(mode.id().toUpperCase(), entry, ex);
                context.addError(error);
                hadFailure = true;
                if (mode == ExtensionMode.REPLACE) {
                    terminalFailure = true;
                    if (entry.options().failurePolicy() == MechanicFailurePolicy.FAIL_CLOSED) {
                        failClosedFailure = true;
                    }
                }
                log.add(entry.extensionId(), entry.ownerModId(), entry.hookId(), mode,
                        MechanicExecutionPhase.CONTRIBUTION, MechanicStatus.FAILED, error, true,
                        System.nanoTime() - start);
                Partial inline = tryInlineFallback(entry, context, log);
                if (inline != null) {
                    terminal = inline;
                    break;
                }
                if (mode == ExtensionMode.REPLACE) {
                    // A failed REPLACE owns the call: lower contributions must not hijack recovery.
                    break;
                }
                continue;
            }
            if (result.status() == MechanicStatus.FAILED) {
                String error = result.error().isEmpty() ? "HOOK_FAILED:" + entry.qualifiedHookId() : result.error();
                context.addError(error);
                hadFailure = true;
                if (mode == ExtensionMode.REPLACE) {
                    terminalFailure = true;
                    if (entry.options().failurePolicy() == MechanicFailurePolicy.FAIL_CLOSED) {
                        failClosedFailure = true;
                    }
                }
                log.add(entry.extensionId(), entry.ownerModId(), entry.hookId(), mode,
                        MechanicExecutionPhase.CONTRIBUTION, MechanicStatus.FAILED, error, true,
                        System.nanoTime() - start);
                Partial inline = tryInlineFallback(entry, context, log);
                if (inline != null) {
                    terminal = inline;
                    break;
                }
                if (mode == ExtensionMode.REPLACE) {
                    // A failed REPLACE owns the call: lower contributions must not hijack recovery.
                    break;
                }
                continue;
            }
            if (context.cancelled() || result.cancelled()) {
                MechanicStatus status = result.status() == MechanicStatus.DISABLED ? MechanicStatus.DISABLED
                        : MechanicStatus.CANCELLED;
                String detail = context.cancelled() && !context.cancelReason().isEmpty() ? context.cancelReason()
                        : "hook_" + status.name().toLowerCase();
                log.add(entry.extensionId(), entry.ownerModId(), entry.hookId(), mode,
                        MechanicExecutionPhase.CONTRIBUTION, status, detail, false, System.nanoTime() - start);
                return complete(context, log, status, MechanicDecision.CANCEL, null, entry.extensionId(),
                        entry.hookId(), false, false, false);
            }
            if (mode == ExtensionMode.APPEND) {
                if (entry.legacy()) {
                    if (result.decision() == MechanicDecision.REPLACE) {
                        Object value = result.hasValue() ? result.value() : context.value();
                        context.setValue(value);
                        context.addModifier(entry.extensionId());
                        log.add(entry.extensionId(), entry.ownerModId(), entry.hookId(), mode,
                                MechanicExecutionPhase.CONTRIBUTION, MechanicStatus.REPLACED, "legacy_append_replace", false,
                                System.nanoTime() - start);
                        terminal = new Partial(MechanicStatus.REPLACED, MechanicDecision.REPLACE, value,
                                entry.extensionId(), entry.hookId(), false, false, false, false);
                        break;
                    }
                    if (result.hasValue() || !Objects.equals(valueBefore, context.value())) {
                        if (result.hasValue()) {
                            context.setValue(result.value());
                        }
                        if (!Objects.equals(valueBefore, context.value()) || result.hasValue()) {
                            context.addModifier(entry.extensionId());
                            modified = true;
                        }
                        log.add(entry.extensionId(), entry.ownerModId(), entry.hookId(), mode,
                                MechanicExecutionPhase.CONTRIBUTION, MechanicStatus.MODIFIED, "legacy_append_modified", false,
                                System.nanoTime() - start);
                    } else {
                        log.add(entry.extensionId(), entry.ownerModId(), entry.hookId(), mode,
                                MechanicExecutionPhase.CONTRIBUTION, MechanicStatus.SUCCESS, "append_pass", false,
                                System.nanoTime() - start);
                    }
                } else {
                    if (result.hasValue()) {
                        context.setValue(result.value());
                        context.addModifier(entry.extensionId());
                        modified = true;
                        log.add(entry.extensionId(), entry.ownerModId(), entry.hookId(), mode,
                                MechanicExecutionPhase.CONTRIBUTION, MechanicStatus.MODIFIED, "append_modified", false,
                                System.nanoTime() - start);
                    } else if (!Objects.equals(valueBefore, context.value())) {
                        context.addModifier(entry.extensionId());
                        modified = true;
                        log.add(entry.extensionId(), entry.ownerModId(), entry.hookId(), mode,
                                MechanicExecutionPhase.CONTRIBUTION, MechanicStatus.MODIFIED, "append_context_modified", false,
                                System.nanoTime() - start);
                    } else {
                        log.add(entry.extensionId(), entry.ownerModId(), entry.hookId(), mode,
                                MechanicExecutionPhase.CONTRIBUTION, MechanicStatus.SUCCESS, "append_pass", false,
                                System.nanoTime() - start);
                    }
                }
            } else if (mode == ExtensionMode.MODIFY) {
                if (result.hasValue()) {
                    context.setValue(result.value());
                    context.addModifier(entry.extensionId());
                    modified = true;
                    log.add(entry.extensionId(), entry.ownerModId(), entry.hookId(), mode,
                            MechanicExecutionPhase.CONTRIBUTION, MechanicStatus.MODIFIED, "modify_value", false,
                            System.nanoTime() - start);
                } else if (!Objects.equals(valueBefore, context.value())) {
                    context.addModifier(entry.extensionId());
                    modified = true;
                    log.add(entry.extensionId(), entry.ownerModId(), entry.hookId(), mode,
                            MechanicExecutionPhase.CONTRIBUTION, MechanicStatus.MODIFIED, "modify_context", false,
                            System.nanoTime() - start);
                } else {
                    log.add(entry.extensionId(), entry.ownerModId(), entry.hookId(), mode,
                            MechanicExecutionPhase.CONTRIBUTION, MechanicStatus.SUCCESS, "modify_pass", false,
                            System.nanoTime() - start);
                }
            } else if (mode == ExtensionMode.REPLACE) {
                Object value = result.hasValue() ? result.value() : context.value();
                boolean explicitValue = result.hasValue();
                if (!explicitValue && value == null && !original.invoked && original.lazy) {
                    if (original.ensure(context, log)) {
                        value = context.value();
                    } else {
                        originalFailed = true;
                        hadFailure = true;
                        terminalFailure = true;
                    }
                }
                context.setValue(value);
                context.addModifier(entry.extensionId());
                boolean resolvedExplicitly = explicitValue || value != null;
                if (originalFailed && !resolvedExplicitly) {
                    terminal = new Partial(MechanicStatus.FAILED, MechanicDecision.PASS, value,
                            entry.extensionId(), entry.hookId(), false, false, true, true);
                } else {
                    log.add(entry.extensionId(), entry.ownerModId(), entry.hookId(), mode,
                            MechanicExecutionPhase.CONTRIBUTION, MechanicStatus.REPLACED, "replace_owns_default", false,
                            System.nanoTime() - start);
                    terminal = new Partial(MechanicStatus.REPLACED, MechanicDecision.REPLACE, value,
                            entry.extensionId(), entry.hookId(), false, false, false, false);
                }
                break;
            }
        }

        if (terminal == null && !hadFailure) {
            if (!original.ensure(context, log)) {
                originalFailed = true;
                hadFailure = true;
                terminalFailure = true;
            }
        }
        if (terminal == null && hadFailure) {
            fallbackAttempted = !fallbacks.isEmpty();
            Partial explicit = tryFallbackEntries(fallbacks, context, log);
            if (explicit != null) {
                terminal = explicit;
            } else if (terminalFailure && failClosedFailure) {
                log.add("genecore", "genecore", "failure-policy", null, MechanicExecutionPhase.COMPLETED,
                        MechanicStatus.FAILED, "failure_policy=FAIL_CLOSED", false, 0L);
                terminal = new Partial(MechanicStatus.FAILED, MechanicDecision.PASS, context.value(),
                        "genecore", "failure-policy", false, false, true, true);
            } else {
                boolean recovered;
                if (originalFailed) {
                    recovered = false;
                } else if (!original.lazy) {
                    recovered = original.ensure(context, log);
                } else if (original.invoked) {
                    recovered = original.succeeded;
                } else {
                    recovered = original.ensure(context, log);
                }
                if (recovered) {
                    Object value = context.value();
                    MechanicStatus status = terminalFailure ? MechanicStatus.FALLBACK : MechanicStatus.SUCCESS;
                    log.add("genecore", "genecore", "original", null, MechanicExecutionPhase.ORIGINAL,
                            status, terminalFailure ? "original_recovery" : "original_default", false, 0L);
                    terminal = new Partial(status, MechanicDecision.PASS, value,
                            terminalFailure ? "genecore:original" : "genecore:original", "original",
                            true, true, terminalFailure || fallbackAttempted, false);
                } else {
                    terminal = new Partial(MechanicStatus.FAILED, MechanicDecision.PASS, context.value(),
                            "genecore:original", "original", false, false, true, true);
                }
            }
        }
        if (terminal == null) {
            Object value = context.value();
            MechanicStatus status = modified ? MechanicStatus.MODIFIED : MechanicStatus.SUCCESS;
            String executor = ctxLastModifier(context, "genecore:original");
            terminal = new Partial(status, MechanicDecision.PASS, value, executor, "", true, true, false, false);
        }
        if (!Objects.equals(originalBefore, terminal.value)) {
            // value changed by APPEND/MODIFY or wrapper even if individual tracking missed it.
            if (terminal.status == MechanicStatus.SUCCESS) {
                terminal = new Partial(MechanicStatus.MODIFIED, terminal.decision, terminal.value,
                        terminal.executor, terminal.hookId, terminal.defaultCalled, terminal.allowLower,
                        terminal.fallbackTriggered, terminal.skipAfter);
            }
        }
        return applyWrappersAfter(context, log, wrappers, terminal);
    }

    private static MechanicOutcome applyWrappersAfter(ExecutionContext context, TraceLog log,
            List<MechanicWrapperBinding> wrappers, Partial terminal) {
        if (terminal.skipAfter || wrappers.isEmpty()
                || terminal.status == MechanicStatus.CANCELLED || terminal.status == MechanicStatus.DISABLED
                || terminal.status == MechanicStatus.FAILED) {
            return completePartial(context, log, terminal, wrappers, true);
        }
        Object finalValue = terminal.value;
        for (int i = wrappers.size() - 1; i >= 0; i--) {
            MechanicWrapperBinding wrapper = wrappers.get(i);
            context.setActor(wrapper.extensionId(), wrapper.ownerModId(), wrapper.hookId(), ExtensionMode.WRAP);
            context.setPhase(MechanicExecutionPhase.WRAPPER_AFTER);
            long start = System.nanoTime();
            Object before = finalValue;
            try {
                finalValue = wrapper.wrapper().after(hook(context), finalValue);
                context.addModifier(wrapper.extensionId());
                log.add(wrapper.extensionId(), wrapper.ownerModId(), wrapper.hookId(), ExtensionMode.WRAP,
                        MechanicExecutionPhase.WRAPPER_AFTER,
                        Objects.equals(before, finalValue) ? MechanicStatus.SUCCESS : MechanicStatus.MODIFIED,
                        "after", false, System.nanoTime() - start);
            } catch (Throwable ex) {
                rethrowIfFatal(ex);
                String error = exceptionText("WRAP_AFTER", null, ex) + "[" + wrapper.extensionId() + "]";
                context.addError(error);
                log.add(wrapper.extensionId(), wrapper.ownerModId(), wrapper.hookId(), ExtensionMode.WRAP,
                        MechanicExecutionPhase.WRAPPER_AFTER, MechanicStatus.FAILED, error, true,
                        System.nanoTime() - start);
            }
        }
        context.clearActor();
        Partial finalPartial = new Partial(terminal.status, terminal.decision, finalValue, terminal.executor,
                terminal.hookId, terminal.defaultCalled, terminal.allowLower, terminal.fallbackTriggered,
                terminal.skipAfter);
        return completePartial(context, log, finalPartial, wrappers, false);
    }

    // ------------------------------------------------------------------ fallback helpers

    private static Partial tryInlineFallback(MechanicContribution entry, ExecutionContext context, TraceLog log) {
        if (entry.fallback() == null) {
            return null;
        }
        context.setActor(entry.extensionId(), entry.ownerModId(), entry.hookId() + "#fallback", entry.mode());
        context.setPhase(MechanicExecutionPhase.FALLBACK);
        long start = System.nanoTime();
        try {
            MechanicResult fallback = normalize(entry.fallback().apply(hook(context)));
            if (fallback.status() == MechanicStatus.FAILED) {
                String error = fallback.error().isEmpty() ? "INLINE_FALLBACK_FAILED:" + entry.qualifiedHookId()
                        : fallback.error();
                context.addError(error);
                log.add(entry.extensionId(), entry.ownerModId(), entry.hookId() + "#fallback", entry.mode(),
                        MechanicExecutionPhase.FALLBACK, MechanicStatus.FAILED, error, true,
                        System.nanoTime() - start);
                return null;
            }
            if (context.cancelled() || fallback.cancelled()) {
                MechanicStatus status = fallback.status() == MechanicStatus.DISABLED ? MechanicStatus.DISABLED
                        : MechanicStatus.CANCELLED;
                log.add(entry.extensionId(), entry.ownerModId(), entry.hookId() + "#fallback", entry.mode(),
                        MechanicExecutionPhase.FALLBACK, status, "inline_fallback_" + status.name().toLowerCase(),
                        false, System.nanoTime() - start);
                return new Partial(status, MechanicDecision.CANCEL, null, entry.extensionId(),
                        entry.hookId() + "#fallback", false, false, true, true);
            }
            if (fallback.hasValue() || fallback.decision() == MechanicDecision.REPLACE) {
                Object value = fallback.hasValue() ? fallback.value() : context.value();
                context.setValue(value);
                context.addModifier(entry.extensionId());
                log.add(entry.extensionId(), entry.ownerModId(), entry.hookId() + "#fallback", entry.mode(),
                        MechanicExecutionPhase.FALLBACK, MechanicStatus.FALLBACK, "inline_fallback", false,
                        System.nanoTime() - start);
                return new Partial(MechanicStatus.FALLBACK,
                        fallback.decision() == MechanicDecision.REPLACE ? MechanicDecision.REPLACE
                                : MechanicDecision.PASS,
                        value, entry.extensionId(), entry.hookId() + "#fallback", false, false, true, false);
            }
            log.add(entry.extensionId(), entry.ownerModId(), entry.hookId() + "#fallback", entry.mode(),
                    MechanicExecutionPhase.FALLBACK, MechanicStatus.SUCCESS, "inline_fallback_pass", false,
                    System.nanoTime() - start);
            return null;
        } catch (Throwable ex) {
            rethrowIfFatal(ex);
            String error = exceptionText("INLINE_FALLBACK", entry, ex);
            context.addError(error);
            log.add(entry.extensionId(), entry.ownerModId(), entry.hookId() + "#fallback", entry.mode(),
                    MechanicExecutionPhase.FALLBACK, MechanicStatus.FAILED, error, true,
                    System.nanoTime() - start);
            return null;
        }
    }

    private static Partial tryFallbackEntries(List<MechanicContribution> fallbacks, ExecutionContext context,
            TraceLog log) {
        for (MechanicContribution fallbackEntry : fallbacks) {
            context.setActor(fallbackEntry.extensionId(), fallbackEntry.ownerModId(), fallbackEntry.hookId(),
                    ExtensionMode.FALLBACK);
            context.setPhase(MechanicExecutionPhase.FALLBACK);
            long start = System.nanoTime();
            MechanicResult result;
            try {
                result = normalize(fallbackEntry.hook() == null ? MechanicResult.pass()
                        : fallbackEntry.hook().apply(hook(context)));
            } catch (Throwable ex) {
                rethrowIfFatal(ex);
                String error = exceptionText("FALLBACK", fallbackEntry, ex);
                context.addError(error);
                log.add(fallbackEntry.extensionId(), fallbackEntry.ownerModId(), fallbackEntry.hookId(),
                        ExtensionMode.FALLBACK, MechanicExecutionPhase.FALLBACK, MechanicStatus.FAILED, error,
                        true, System.nanoTime() - start);
                continue;
            }
            if (result.status() == MechanicStatus.FAILED) {
                String error = result.error().isEmpty() ? "FALLBACK_FAILED:" + fallbackEntry.qualifiedHookId()
                        : result.error();
                context.addError(error);
                log.add(fallbackEntry.extensionId(), fallbackEntry.ownerModId(), fallbackEntry.hookId(),
                        ExtensionMode.FALLBACK, MechanicExecutionPhase.FALLBACK, MechanicStatus.FAILED, error,
                        true, System.nanoTime() - start);
                continue;
            }
            if (context.cancelled() || result.cancelled()) {
                MechanicStatus status = result.status() == MechanicStatus.DISABLED ? MechanicStatus.DISABLED
                        : MechanicStatus.CANCELLED;
                log.add(fallbackEntry.extensionId(), fallbackEntry.ownerModId(), fallbackEntry.hookId(),
                        ExtensionMode.FALLBACK, MechanicExecutionPhase.FALLBACK, status,
                        "fallback_" + status.name().toLowerCase(), false, System.nanoTime() - start);
                return new Partial(status, MechanicDecision.CANCEL, null, fallbackEntry.extensionId(),
                        fallbackEntry.hookId(), false, false, true, true);
            }
            if (result.hasValue() || result.decision() == MechanicDecision.REPLACE) {
                Object value = result.hasValue() ? result.value() : context.value();
                context.setValue(value);
                context.addModifier(fallbackEntry.extensionId());
                log.add(fallbackEntry.extensionId(), fallbackEntry.ownerModId(), fallbackEntry.hookId(),
                        ExtensionMode.FALLBACK, MechanicExecutionPhase.FALLBACK, MechanicStatus.FALLBACK,
                        "explicit_fallback", false, System.nanoTime() - start);
                return new Partial(MechanicStatus.FALLBACK, MechanicDecision.REPLACE, value,
                        fallbackEntry.extensionId(), fallbackEntry.hookId(), false, false, true, false);
            }
            log.add(fallbackEntry.extensionId(), fallbackEntry.ownerModId(), fallbackEntry.hookId(),
                    ExtensionMode.FALLBACK, MechanicExecutionPhase.FALLBACK, MechanicStatus.SUCCESS,
                    "fallback_pass", false, System.nanoTime() - start);
        }
        return null;
    }

    // ------------------------------------------------------------------ original / completion helpers

    private static final class OriginalAccess {
        private final boolean lazy;
        private final Supplier<Object> supplier;
        private boolean invoked;
        private boolean succeeded;
        private boolean logged;

        private OriginalAccess(boolean lazy, Supplier<Object> supplier) {
            this.lazy = lazy;
            this.supplier = supplier;
            this.invoked = !lazy;
            this.succeeded = true;
        }

        private boolean ensure(ExecutionContext context, TraceLog log) {
            if (!this.lazy) {
                context.markOriginalCalled();
                if (!this.logged) {
                    this.logged = true;
                    log.add("genecore", "genecore", "original", null, MechanicExecutionPhase.ORIGINAL,
                            MechanicStatus.SUCCESS, "original_default", false, 0L);
                }
                return true;
            }
            if (this.invoked) {
                return this.succeeded;
            }
            this.invoked = true;
            context.setPhase(MechanicExecutionPhase.ORIGINAL);
            context.clearActor();
            context.setActor("genecore", "genecore", "original", null);
            long start = System.nanoTime();
            try {
                Object value = this.supplier == null ? context.value() : this.supplier.get();
                context.provideOriginal(value);
                context.markOriginalCalled();
                this.succeeded = true;
                this.logged = true;
                log.add("genecore", "genecore", "original", null, MechanicExecutionPhase.ORIGINAL,
                        MechanicStatus.SUCCESS, "original_invoked", false, System.nanoTime() - start);
                return true;
            } catch (Throwable ex) {
                rethrowIfFatal(ex);
                this.succeeded = false;
                String error = "ORIGINAL_EXCEPTION " + ex.getClass().getSimpleName() + ": " + ex.getMessage();
                context.addError(error);
                this.logged = true;
                log.add("genecore", "genecore", "original", null, MechanicExecutionPhase.ORIGINAL,
                        MechanicStatus.FAILED, error, true, System.nanoTime() - start);
                return false;
            } finally {
                context.clearActor();
            }
        }
    }

    private static final class TraceLog {
        private final MechanicPoint point;
        private final String targetId;
        private final ArrayList<MechanicTraceStep> steps = new ArrayList<>();
        private final ArrayList<String> conflicts = new ArrayList<>();

        private TraceLog(MechanicPoint point, String targetId) {
            this.point = point;
            this.targetId = targetId == null ? "" : targetId;
        }

        private void add(String extensionId, String ownerModId, String hookId, ExtensionMode mode,
                MechanicExecutionPhase phase, MechanicStatus status, String detail, boolean error, long elapsedNanos) {
            this.steps.add(new MechanicTraceStep(this.steps.size(), this.point, this.targetId, extensionId,
                    ownerModId, hookId, mode, phase, status, detail, error, elapsedNanos));
        }

        private void recordConflict(String conflict) {
            if (conflict != null && !conflict.isBlank()) {
                this.conflicts.add(conflict);
            }
        }
    }

    private static final class Partial {
        private final MechanicStatus status;
        private final MechanicDecision decision;
        private final Object value;
        private final String executor;
        private final String hookId;
        private final boolean defaultCalled;
        private final boolean allowLower;
        private final boolean fallbackTriggered;
        private final boolean skipAfter;

        private Partial(MechanicStatus status, MechanicDecision decision, Object value, String executor,
                String hookId, boolean defaultCalled, boolean allowLower, boolean fallbackTriggered,
                boolean skipAfter) {
            this.status = status;
            this.decision = decision;
            this.value = value;
            this.executor = executor;
            this.hookId = hookId;
            this.defaultCalled = defaultCalled;
            this.allowLower = allowLower;
            this.fallbackTriggered = fallbackTriggered;
            this.skipAfter = skipAfter;
        }
    }

    private static MechanicOutcome completePartial(ExecutionContext context, TraceLog log, Partial partial,
            List<MechanicWrapperBinding> wrappers, boolean skipWrappers) {
        return complete(context, log, partial.status, partial.decision, partial.value, partial.executor,
                partial.hookId, partial.defaultCalled, partial.allowLower, partial.fallbackTriggered);
    }

    private static MechanicOutcome complete(ExecutionContext context, TraceLog log, MechanicStatus status,
            MechanicDecision decision, Object value, String executor, String hookId, boolean defaultCalled,
            boolean allowLower, boolean fallbackTriggered) {
        context.setPhase(MechanicExecutionPhase.COMPLETED);
        log.add(executor, context.completionOwnerModId(), hookId, null, MechanicExecutionPhase.COMPLETED,
                status, "", false, 0L);
        context.setTrace(log.steps);
        List<String> errors = context.errors();
        String firstError = errors.isEmpty() ? "" : errors.get(0);
        return new MechanicOutcome(decision, status, value, executor, hookId, context.modifiers(),
                defaultCalled, allowLower, fallbackTriggered, firstError, errors, List.copyOf(log.steps));
    }

    private static String ctxLastModifier(ExecutionContext context, String fallback) {
        List<String> modifiers = context.modifiers();
        return modifiers.isEmpty() ? fallback : modifiers.get(modifiers.size() - 1);
    }

    private static MechanicResult normalize(MechanicResult result) {
        return result == null ? MechanicResult.pass() : result;
    }

    private static String exceptionText(String phase, MechanicContribution entry, Throwable ex) {
        String prefix = phase == null ? "HOOK_EXCEPTION" : phase + "_EXCEPTION";
        if (entry != null) {
            prefix += "[" + entry.extensionId() + "#" + entry.hookId() + "]";
        }
        return prefix + " " + ex.getClass().getSimpleName() + ": " + ex.getMessage();
    }

    private static void rethrowIfFatal(Throwable throwable) {
        if (throwable instanceof VirtualMachineError error) {
            throw error;
        }
    }
}
