package com.genecore.extension;

import com.genecore.api.ExtensionDescriptor;
import com.genecore.api.ExtensionMode;
import com.genecore.api.ExtensionReplacementPolicy;
import com.genecore.api.ExtensionOverrides;
import com.genecore.api.MechanicContext;
import com.genecore.api.MechanicDecision;
import com.genecore.api.MechanicHook;
import com.genecore.api.MechanicOutcome;
import com.genecore.api.MechanicPoint;
import com.genecore.api.MechanicResult;
import com.genecore.api.MechanicWrapper;
import com.genecore.api.TextureTarget;
import com.genecore.foundation.expression.ExpressionCache;
import com.genecore.foundation.extension.ExtensionRegistry;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Runtime registry behind {@link ExtensionOverrides}. Pure Java so all override rules can be
 * verified without launching Minecraft. Thread-safe: tables are guarded by the class monitor and
 * mechanic hooks are invoked on an immutable snapshot.
 *
 * <p>Stage 03 keeps the original {@code mechanic}/{@code replaceMechanic} API fully working and
 * adds typed {@link ExtensionMode} controls (APPEND/MODIFY/REPLACE/TAKEOVER/CANCEL/DISABLE/WRAP/
 * FALLBACK). All decisions are traced for diagnostics; exceptions never pretend success and are
 * counted as failures, falling through to lower entries and finally to the core default.</p>
 */
public final class OverrideRegistry {
    private static final int EXTERNAL_ORDER = 1_000_000;
    private static final AtomicLong SEQUENCE = new AtomicLong();
    private static final AtomicLong EXTERNAL_ORDER_SEQUENCE = new AtomicLong(2_000_000L);
    private static final Map<TextureTarget, Map<String, TextureEntry>> TEXTURES = new EnumMap<>(TextureTarget.class);
    private static final Map<String, DescriptionEntry> DESCRIPTIONS = new HashMap<>();
    private static final Map<MechanicPoint, List<MechanicEntry>> MECHANICS = new EnumMap<>(MechanicPoint.class);
    private static final Map<MechanicPoint, List<WrapperEntry>> WRAPPERS = new EnumMap<>(MechanicPoint.class);
    private static final java.util.ArrayDeque<MechanicTrace> TRACE = new java.util.ArrayDeque<>();
    private static final int TRACE_LIMIT = 256;
    private static int hookErrors;
    private static long mechanicVersion = 1L;

    private OverrideRegistry() {
    }

    /** Diagnostic record of one hook invocation (bounded ring buffer). */
    public record MechanicTrace(MechanicPoint point, String targetId, String owner, String hookId,
            String decision, String note) {
    }

    public record TextureEntry(String owner, int order, long sequence, int priority, String replacement) {
    }

    public record DescriptionEntry(String owner, int order, long sequence, int priority, String text) {
    }

    /**
     * One mechanic binding. Legacy entries have {@code structured=false} and preserve the
     * historical load-order tie break. Structured entries carry the source descriptor extension id
     * and use deterministic priority -> extensionId ordering.
     */
    public record MechanicEntry(String owner, int order, long sequence, String hookId, int priority,
            boolean replacesDefault, MechanicHook hook, String extensionId, ExtensionMode mode,
            MechanicHook fallback, boolean structured) {
    }

    public record WrapperEntry(String owner, int order, long sequence, String extensionId, int priority,
            MechanicWrapper wrapper) {
    }

    /** Deterministic conflict report for two extensions claiming the same terminal mechanism slot. */
    public record MechanicConflict(MechanicPoint point, String firstExtensionId, String secondExtensionId,
            String winnerExtensionId, String reason) {
    }

    private static final Comparator<TextureEntry> TEXTURE_COMPARATOR = Comparator
            .comparingInt(TextureEntry::priority).reversed()
            .thenComparing(Comparator.comparingInt(TextureEntry::order).reversed())
            .thenComparing(Comparator.comparingLong(TextureEntry::sequence).reversed());

    private static final Comparator<DescriptionEntry> DESCRIPTION_COMPARATOR = Comparator
            .comparingInt(DescriptionEntry::priority).reversed()
            .thenComparing(Comparator.comparingInt(DescriptionEntry::order).reversed())
            .thenComparing(Comparator.comparingLong(DescriptionEntry::sequence).reversed());

    private static final Comparator<MechanicEntry> MECHANIC_COMPARATOR = (a, b) -> {
        int priority = Integer.compare(b.priority(), a.priority());
        if (priority != 0) {
            return priority;
        }
        if (a.structured() != b.structured()) {
            return a.structured() ? -1 : 1;
        }
        if (a.structured()) {
            int id = a.extensionId().compareTo(b.extensionId());
            if (id != 0) {
                return id;
            }
            int seq = Long.compare(a.sequence(), b.sequence());
            if (seq != 0) {
                return seq;
            }
            return a.hookId().compareTo(b.hookId());
        }
        int order = Integer.compare(b.order(), a.order());
        if (order != 0) {
            return order;
        }
        int seq = Long.compare(b.sequence(), a.sequence());
        if (seq != 0) {
            return seq;
        }
        return a.hookId().compareTo(b.hookId());
    };

    private static final Comparator<WrapperEntry> WRAPPER_COMPARATOR = (a, b) -> {
        int priority = Integer.compare(b.priority(), a.priority());
        if (priority != 0) {
            return priority;
        }
        int id = a.extensionId().compareTo(b.extensionId());
        if (id != 0) {
            return id;
        }
        int seq = Long.compare(a.sequence(), b.sequence());
        if (seq != 0) {
            return seq;
        }
        return a.owner().compareTo(b.owner());
    };

    // ------------------------------------------------------------------ mutation (addons / API)

    static synchronized void registerTexture(String owner, int order, TextureTarget target, String targetKey,
            String replacement, int priority) {
        if (target == null || targetKey == null || targetKey.isBlank() || replacement == null
                || replacement.isBlank()) {
            return;
        }
        TextureEntry candidate = new TextureEntry(owner == null ? "" : owner, order,
                SEQUENCE.incrementAndGet(), priority, replacement);
        Map<String, TextureEntry> byKey = TEXTURES.computeIfAbsent(target, ignored -> new HashMap<>());
        TextureEntry existing = byKey.get(targetKey);
        if (existing == null || TEXTURE_COMPARATOR.compare(candidate, existing) <= 0) {
            byKey.put(targetKey, candidate);
        }
    }

    static synchronized void registerDescription(String owner, int order, String translationKey, String text,
            int priority) {
        if (translationKey == null || translationKey.isBlank() || text == null) {
            return;
        }
        DescriptionEntry candidate = new DescriptionEntry(owner == null ? "" : owner, order,
                SEQUENCE.incrementAndGet(), priority, text);
        DescriptionEntry existing = DESCRIPTIONS.get(translationKey);
        if (existing == null || DESCRIPTION_COMPARATOR.compare(candidate, existing) <= 0) {
            DESCRIPTIONS.put(translationKey, candidate);
        }
    }

    static synchronized void registerMechanic(String owner, int order, MechanicPoint point, String hookId,
            int priority, boolean replacesDefault, MechanicHook hook) {
        if (point == null || hookId == null || hookId.isBlank() || hook == null) {
            return;
        }
        ExtensionMode mode = replacesDefault ? ExtensionMode.REPLACE : ExtensionMode.APPEND;
        MechanicEntry entry = new MechanicEntry(owner == null ? "" : owner, order,
                SEQUENCE.incrementAndGet(), hookId, priority, replacesDefault, hook, hookId, mode, null, false);
        List<MechanicEntry> list = MECHANICS.computeIfAbsent(point, ignored -> new ArrayList<>());
        list.add(entry);
        list.sort(MECHANIC_COMPARATOR);
        touchMechanics();
    }

    /**
     * Stage 03: registers a typed structured control. Returns false for invalid arguments, a
     * descriptor with ADDITIVE_ONLY policy requesting a non-additive mode, or a disallowed mode.
     */
    public static synchronized boolean registerControl(ExtensionDescriptor descriptor, int order,
            MechanicPoint point, ExtensionMode mode, MechanicHook hook, MechanicHook fallback) {
        if (descriptor == null || point == null || mode == null) {
            return false;
        }
        if (descriptor.replacementPolicy() == ExtensionReplacementPolicy.ADDITIVE_ONLY
                && !mode.isAdditiveOnly()) {
            return false;
        }
        boolean hookRequired = mode == ExtensionMode.APPEND || mode == ExtensionMode.MODIFY
                || mode == ExtensionMode.REPLACE || mode == ExtensionMode.TAKEOVER
                || mode == ExtensionMode.FALLBACK;
        MechanicHook effectiveHook = hook != null ? hook : (mode == ExtensionMode.FALLBACK ? fallback : null);
        if (hookRequired && effectiveHook == null) {
            return false;
        }
        MechanicEntry entry = new MechanicEntry(descriptor.ownerModId(), order, SEQUENCE.incrementAndGet(),
                descriptor.extensionId(), descriptor.priority(), mode == ExtensionMode.REPLACE
                        || mode == ExtensionMode.TAKEOVER, effectiveHook, descriptor.extensionId(), mode,
                fallback, true);
        List<MechanicEntry> list = MECHANICS.computeIfAbsent(point, ignored -> new ArrayList<>());
        list.removeIf(existing -> existing.structured()
                && existing.extensionId().equals(descriptor.extensionId()));
        list.add(entry);
        list.sort(MECHANIC_COMPARATOR);
        touchMechanics();
        return true;
    }

    public static synchronized boolean registerWrapper(ExtensionDescriptor descriptor, int order,
            MechanicPoint point, MechanicWrapper wrapper) {
        if (descriptor == null || point == null || wrapper == null) {
            return false;
        }
        if (descriptor.replacementPolicy() == ExtensionReplacementPolicy.ADDITIVE_ONLY
                && !ExtensionMode.WRAP.isAdditiveOnly()) {
            return false;
        }
        WrapperEntry entry = new WrapperEntry(descriptor.ownerModId(), order, SEQUENCE.incrementAndGet(),
                descriptor.extensionId(), descriptor.priority(), wrapper);
        List<WrapperEntry> list = WRAPPERS.computeIfAbsent(point, ignored -> new ArrayList<>());
        list.removeIf(existing -> existing.extensionId().equals(descriptor.extensionId()));
        list.add(entry);
        list.sort(WRAPPER_COMPARATOR);
        touchMechanics();
        return true;
    }

    private static void touchMechanics() {
        mechanicVersion++;
        ExpressionCache.shared().clear();
    }

    /** Called when an extension is enabled/disabled/uninstalled outside this registry. */
    public static synchronized void notifyExtensionStateChanged() {
        touchMechanics();
    }

    public static synchronized void clear() {
        TEXTURES.clear();
        DESCRIPTIONS.clear();
        MECHANICS.clear();
        WRAPPERS.clear();
        TRACE.clear();
        SEQUENCE.set(0L);
        hookErrors = 0;
        touchMechanics();
    }

    /** Immutable copy of override tables and counters used by atomic commit rollback. */
    static final class Snapshot {
        private final Map<TextureTarget, Map<String, TextureEntry>> textures;
        private final Map<String, DescriptionEntry> descriptions;
        private final Map<MechanicPoint, List<MechanicEntry>> mechanics;
        private final Map<MechanicPoint, List<WrapperEntry>> wrappers;
        private final List<MechanicTrace> trace;
        private final int hookErrors;
        private final long mechanicVersion;
        private final long sequence;
        private final long externalOrderSequence;

        private Snapshot(Map<TextureTarget, Map<String, TextureEntry>> textures,
                Map<String, DescriptionEntry> descriptions, Map<MechanicPoint, List<MechanicEntry>> mechanics,
                Map<MechanicPoint, List<WrapperEntry>> wrappers, List<MechanicTrace> trace, int hookErrors,
                long mechanicVersion, long sequence, long externalOrderSequence) {
            this.textures = new EnumMap<>(TextureTarget.class);
            for (Map.Entry<TextureTarget, Map<String, TextureEntry>> entry : textures.entrySet()) {
                this.textures.put(entry.getKey(), new HashMap<>(entry.getValue()));
            }
            this.descriptions = new HashMap<>(descriptions);
            this.mechanics = new EnumMap<>(MechanicPoint.class);
            for (Map.Entry<MechanicPoint, List<MechanicEntry>> entry : mechanics.entrySet()) {
                this.mechanics.put(entry.getKey(), new ArrayList<>(entry.getValue()));
            }
            this.wrappers = new EnumMap<>(MechanicPoint.class);
            for (Map.Entry<MechanicPoint, List<WrapperEntry>> entry : wrappers.entrySet()) {
                this.wrappers.put(entry.getKey(), new ArrayList<>(entry.getValue()));
            }
            this.trace = new ArrayList<>(trace);
            this.hookErrors = hookErrors;
            this.mechanicVersion = mechanicVersion;
            this.sequence = sequence;
            this.externalOrderSequence = externalOrderSequence;
        }
    }

    static synchronized Snapshot snapshotState() {
        return new Snapshot(TEXTURES, DESCRIPTIONS, MECHANICS, WRAPPERS, List.copyOf(TRACE), hookErrors,
                mechanicVersion, SEQUENCE.get(), EXTERNAL_ORDER_SEQUENCE.get());
    }

    static synchronized void restoreState(Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        TEXTURES.clear();
        for (Map.Entry<TextureTarget, Map<String, TextureEntry>> entry : snapshot.textures.entrySet()) {
            TEXTURES.put(entry.getKey(), new HashMap<>(entry.getValue()));
        }
        DESCRIPTIONS.clear();
        DESCRIPTIONS.putAll(snapshot.descriptions);
        MECHANICS.clear();
        for (Map.Entry<MechanicPoint, List<MechanicEntry>> entry : snapshot.mechanics.entrySet()) {
            MECHANICS.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        }
        WRAPPERS.clear();
        for (Map.Entry<MechanicPoint, List<WrapperEntry>> entry : snapshot.wrappers.entrySet()) {
            WRAPPERS.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        }
        TRACE.clear();
        TRACE.addAll(snapshot.trace);
        hookErrors = snapshot.hookErrors;
        mechanicVersion = snapshot.mechanicVersion;
        SEQUENCE.set(snapshot.sequence);
        EXTERNAL_ORDER_SEQUENCE.set(snapshot.externalOrderSequence);
        ExpressionCache.shared().clear();
    }

    /** Monotonic version incremented whenever a mechanic hook is registered, toggled or cleared. */
    public static synchronized long mechanicVersion() {
        return mechanicVersion;
    }

    /** Recent hook decisions for diagnostics (oldest first, bounded). */
    public static synchronized List<MechanicTrace> trace() {
        return List.copyOf(TRACE);
    }

    private static void trace(MechanicEntry entry, MechanicPoint point, String targetId, String decision,
            String note) {
        synchronized (OverrideRegistry.class) {
            TRACE.addLast(new MechanicTrace(point, targetId == null ? "" : targetId, entry.owner(),
                    entry.hookId(), decision, note == null ? "" : note));
            while (TRACE.size() > TRACE_LIMIT) {
                TRACE.removeFirst();
            }
        }
    }

    private static void traceWrapper(WrapperEntry entry, MechanicPoint point, String targetId, String decision,
            String note) {
        synchronized (OverrideRegistry.class) {
            TRACE.addLast(new MechanicTrace(point, targetId == null ? "" : targetId, entry.owner(),
                    entry.extensionId(), decision, note == null ? "" : note));
            while (TRACE.size() > TRACE_LIMIT) {
                TRACE.removeFirst();
            }
        }
    }

    private static boolean active(MechanicEntry entry) {
        return !entry.structured() || ExtensionRegistry.isActive(entry.extensionId());
    }

    private static boolean active(WrapperEntry entry) {
        return ExtensionRegistry.isActive(entry.extensionId());
    }

    // ------------------------------------------------------------------ resolution

    public static synchronized String resolveTexture(TextureTarget target, String targetKey, String fallback) {
        if (target == null || targetKey == null) {
            return fallback;
        }
        Map<String, TextureEntry> byKey = TEXTURES.get(target);
        if (byKey == null) {
            return fallback;
        }
        TextureEntry entry = byKey.get(targetKey);
        return entry == null ? fallback : entry.replacement();
    }

    public static synchronized String resolveDescription(String translationKey) {
        if (translationKey == null) {
            return null;
        }
        DescriptionEntry entry = DESCRIPTIONS.get(translationKey);
        return entry == null ? null : entry.text();
    }

    /**
     * Runs the unified mechanism pipeline. Legacy entries keep their exact historical semantics;
     * structured entries follow {@link ExtensionMode} rules and deterministic ordering.
     */
    public static MechanicOutcome runMechanic(MechanicPoint point, String targetId, Map<String, Object> data,
            Object baseValue) {
        if (point == null) {
            return new MechanicOutcome(MechanicDecision.PASS, baseValue);
        }
        List<MechanicEntry> allEntries;
        List<WrapperEntry> wrappers;
        synchronized (OverrideRegistry.class) {
            List<MechanicEntry> registered = MECHANICS.get(point);
            allEntries = registered == null || registered.isEmpty() ? List.of() : List.copyOf(registered);
            List<WrapperEntry> registeredWrappers = WRAPPERS.get(point);
            wrappers = registeredWrappers == null || registeredWrappers.isEmpty()
                    ? List.of() : List.copyOf(registeredWrappers);
        }
        List<MechanicEntry> entries = new ArrayList<>();
        List<MechanicEntry> fallbacks = new ArrayList<>();
        List<MechanicEntry> disableEntries = new ArrayList<>();
        for (MechanicEntry entry : allEntries) {
            if (!active(entry)) {
                continue;
            }
            if (entry.mode() == ExtensionMode.FALLBACK) {
                fallbacks.add(entry);
            } else if (entry.mode() == ExtensionMode.DISABLE || entry.mode() == ExtensionMode.CANCEL) {
                disableEntries.add(entry);
            } else {
                entries.add(entry);
            }
        }
        List<WrapperEntry> activeWrappers = new ArrayList<>();
        for (WrapperEntry wrapper : wrappers) {
            if (active(wrapper)) {
                activeWrappers.add(wrapper);
            }
        }
        MechanicContext context = new MechanicContext(point, targetId, data, baseValue);
        // DISABLE/CANCEL entries are evaluated first in priority order. A null hook is an
        // unconditional kill switch; a supplied hook acts as a predicate.
        for (MechanicEntry entry : disableEntries) {
            try {
                if (entry.hook() == null) {
                    trace(entry, point, targetId, "CANCEL", entry.mode().id());
                    return new MechanicOutcome(MechanicDecision.CANCEL, null);
                }
                MechanicResult result = entry.hook().apply(context);
                if (result != null && result.decision() == MechanicDecision.CANCEL) {
                    trace(entry, point, targetId, "CANCEL", entry.mode().id());
                    return new MechanicOutcome(MechanicDecision.CANCEL, null);
                }
                if (result != null && result.decision() == MechanicDecision.REPLACE) {
                    Object value = result.value() != null ? result.value() : context.value();
                    trace(entry, point, targetId, "REPLACE", entry.mode().id());
                    return new MechanicOutcome(MechanicDecision.REPLACE, value);
                }
                if (result != null) {
                    trace(entry, point, targetId, "PASS", entry.mode().id());
                }
            } catch (RuntimeException ex) {
                synchronized (OverrideRegistry.class) {
                    hookErrors++;
                }
                trace(entry, point, targetId, "ERROR", ex.getClass().getSimpleName() + ": " + ex.getMessage());
            }
        }
        // Wrapper before phase (highest priority outermost).
        for (WrapperEntry wrapper : activeWrappers) {
            try {
                MechanicResult before = wrapper.wrapper().before(context);
                if (before != null && before.decision() == MechanicDecision.CANCEL) {
                    traceWrapper(wrapper, point, targetId, "WRAP_CANCEL", "before");
                    return new MechanicOutcome(MechanicDecision.CANCEL, null);
                }
                if (before != null && before.decision() == MechanicDecision.REPLACE) {
                    context.setValue(before.value() != null ? before.value() : context.value());
                    traceWrapper(wrapper, point, targetId, "WRAP_BEFORE_REPLACE", "");
                } else if (before != null) {
                    traceWrapper(wrapper, point, targetId, "WRAP_BEFORE_PASS", "");
                }
            } catch (RuntimeException ex) {
                synchronized (OverrideRegistry.class) {
                    hookErrors++;
                }
                traceWrapper(wrapper, point, targetId, "ERROR", ex.getClass().getSimpleName() + ": " + ex.getMessage());
            }
        }
        boolean hadError = false;
        boolean terminal = false;
        MechanicOutcome resultOutcome = null;
        for (MechanicEntry entry : entries) {
            MechanicResult result;
            try {
                result = entry.hook() == null ? MechanicResult.pass() : entry.hook().apply(context);
            } catch (RuntimeException ex) {
                synchronized (OverrideRegistry.class) {
                    hookErrors++;
                }
                trace(entry, point, targetId, "ERROR", ex.getClass().getSimpleName() + ": " + ex.getMessage());
                hadError = true;
                if (entry.fallback() != null && entry.mode() != ExtensionMode.FALLBACK) {
                    try {
                        MechanicResult fallbackResult = entry.fallback().apply(context);
                        if (fallbackResult != null && fallbackResult.decision() == MechanicDecision.CANCEL) {
                            trace(entry, point, targetId, "FALLBACK_CANCEL", "inline-fallback");
                            resultOutcome = new MechanicOutcome(MechanicDecision.CANCEL, null);
                            terminal = true;
                            break;
                        }
                        if (fallbackResult != null && fallbackResult.decision() == MechanicDecision.REPLACE) {
                            context.setValue(fallbackResult.value() != null ? fallbackResult.value() : context.value());
                            trace(entry, point, targetId, "FALLBACK_REPLACE", "inline-fallback");
                            resultOutcome = new MechanicOutcome(MechanicDecision.REPLACE, context.value());
                            terminal = true;
                            break;
                        }
                    } catch (RuntimeException fallbackError) {
                        synchronized (OverrideRegistry.class) {
                            hookErrors++;
                        }
                        trace(entry, point, targetId, "ERROR", "inline-fallback: "
                                + fallbackError.getClass().getSimpleName() + ": " + fallbackError.getMessage());
                    }
                }
                continue;
            }
            if (result == null) {
                result = MechanicResult.pass();
            }
            MechanicDecision decision = result.decision();
            ExtensionMode mode = entry.mode() == null ? ExtensionMode.APPEND : entry.mode();
            if (decision == MechanicDecision.CANCEL) {
                trace(entry, point, targetId, "CANCEL", mode.id());
                resultOutcome = new MechanicOutcome(MechanicDecision.CANCEL, null);
                terminal = true;
                break;
            }
            switch (mode) {
                case MODIFY -> {
                    if (decision == MechanicDecision.REPLACE) {
                        context.setValue(result.value() != null ? result.value() : context.value());
                    }
                    trace(entry, point, targetId, decision == MechanicDecision.REPLACE ? "MODIFY" : "PASS", mode.id());
                }
                case REPLACE, TAKEOVER -> {
                    if (decision == MechanicDecision.REPLACE && result.value() != null) {
                        context.setValue(result.value());
                    }
                    trace(entry, point, targetId, mode == ExtensionMode.TAKEOVER ? "TAKEOVER" : "REPLACE", mode.id());
                    resultOutcome = new MechanicOutcome(MechanicDecision.REPLACE, context.value());
                    terminal = true;
                    break;
                }
                case APPEND -> {
                    if (decision == MechanicDecision.REPLACE) {
                        context.setValue(result.value() != null ? result.value() : context.value());
                        trace(entry, point, targetId, "REPLACE", mode.id());
                        resultOutcome = new MechanicOutcome(MechanicDecision.REPLACE, context.value());
                        terminal = true;
                    } else {
                        trace(entry, point, targetId, "PASS", mode.id());
                    }
                }
                default -> {
                    if (decision == MechanicDecision.REPLACE) {
                        context.setValue(result.value() != null ? result.value() : context.value());
                        trace(entry, point, targetId, "REPLACE", mode.id());
                        resultOutcome = new MechanicOutcome(MechanicDecision.REPLACE, context.value());
                        terminal = true;
                    } else {
                        trace(entry, point, targetId, "PASS", mode.id());
                    }
                }
            }
            if (terminal) {
                break;
            }
        }
        if (resultOutcome == null) {
            if (hadError) {
                for (MechanicEntry fallback : fallbacks) {
                    try {
                        MechanicResult result = fallback.hook() == null ? null : fallback.hook().apply(context);
                        if (result == null) {
                            continue;
                        }
                        if (result.decision() == MechanicDecision.CANCEL) {
                            trace(fallback, point, targetId, "FALLBACK_CANCEL", "fallback");
                            resultOutcome = new MechanicOutcome(MechanicDecision.CANCEL, null);
                            break;
                        }
                        if (result.decision() == MechanicDecision.REPLACE) {
                            context.setValue(result.value() != null ? result.value() : context.value());
                            trace(fallback, point, targetId, "FALLBACK", "fallback");
                            resultOutcome = new MechanicOutcome(MechanicDecision.REPLACE, context.value());
                            break;
                        }
                        trace(fallback, point, targetId, "FALLBACK_PASS", "fallback");
                    } catch (RuntimeException ex) {
                        synchronized (OverrideRegistry.class) {
                            hookErrors++;
                        }
                        trace(fallback, point, targetId, "ERROR", "fallback: "
                                + ex.getClass().getSimpleName() + ": " + ex.getMessage());
                    }
                }
            }
            if (resultOutcome == null) {
                resultOutcome = new MechanicOutcome(MechanicDecision.PASS, context.value());
            }
        }
        // Wrapper after phase in reverse order (onion model).
        Object finalValue = resultOutcome.value();
        for (int i = activeWrappers.size() - 1; i >= 0; i--) {
            WrapperEntry wrapper = activeWrappers.get(i);
            try {
                finalValue = wrapper.wrapper().after(context, finalValue);
                traceWrapper(wrapper, point, targetId, "WRAP_AFTER", "");
            } catch (RuntimeException ex) {
                synchronized (OverrideRegistry.class) {
                    hookErrors++;
                }
                traceWrapper(wrapper, point, targetId, "ERROR", ex.getClass().getSimpleName() + ": " + ex.getMessage());
            }
        }
        if (resultOutcome.cancelled()) {
            return resultOutcome;
        }
        return new MechanicOutcome(resultOutcome.decision(), finalValue);
    }

    /** Deterministic conflict report for structured entries claiming the same point. */
    public static synchronized List<MechanicConflict> conflicts() {
        ArrayList<MechanicConflict> out = new ArrayList<>();
        for (Map.Entry<MechanicPoint, List<MechanicEntry>> entry : MECHANICS.entrySet()) {
            List<MechanicEntry> list = entry.getValue();
            for (int i = 0; i < list.size(); i++) {
                MechanicEntry a = list.get(i);
                if (!a.structured() || a.mode() == null) {
                    continue;
                }
                boolean aTerminal = a.mode() == ExtensionMode.REPLACE || a.mode() == ExtensionMode.TAKEOVER
                        || a.mode() == ExtensionMode.CANCEL || a.mode() == ExtensionMode.DISABLE;
                if (!aTerminal) {
                    continue;
                }
                for (int j = i + 1; j < list.size(); j++) {
                    MechanicEntry b = list.get(j);
                    if (!b.structured() || b.mode() == null) {
                        continue;
                    }
                    boolean bTerminal = b.mode() == ExtensionMode.REPLACE || b.mode() == ExtensionMode.TAKEOVER
                            || b.mode() == ExtensionMode.CANCEL || b.mode() == ExtensionMode.DISABLE;
                    if (!bTerminal) {
                        continue;
                    }
                    if (a.extensionId().equals(b.extensionId())) {
                        continue;
                    }
                    if (a.priority() == b.priority()) {
                        String winner = MECHANIC_COMPARATOR.compare(a, b) <= 0 ? a.extensionId() : b.extensionId();
                        out.add(new MechanicConflict(entry.getKey(), a.extensionId(), b.extensionId(), winner,
                                "same_priority_terminal_claim"));
                    } else if (a.mode() == ExtensionMode.TAKEOVER || b.mode() == ExtensionMode.TAKEOVER) {
                        String winner = MECHANIC_COMPARATOR.compare(a, b) <= 0 ? a.extensionId() : b.extensionId();
                        out.add(new MechanicConflict(entry.getKey(), a.extensionId(), b.extensionId(), winner,
                                "terminal_claim_shadowed"));
                    }
                }
            }
        }
        return out;
    }

    public static synchronized List<MechanicEntry> entries(MechanicPoint point) {
        List<MechanicEntry> list = MECHANICS.get(point);
        return list == null ? List.of() : List.copyOf(list);
    }

    public static synchronized int hookErrorCount() {
        return hookErrors;
    }

    public static synchronized String summary() {
        int textureCount = TEXTURES.values().stream().mapToInt(Map::size).sum();
        int mechanicCount = MECHANICS.values().stream().mapToInt(List::size).sum();
        int wrapperCount = WRAPPERS.values().stream().mapToInt(List::size).sum();
        return "texture_overrides=" + textureCount + ", description_overrides=" + DESCRIPTIONS.size()
                + ", mechanic_hooks=" + mechanicCount + ", wrappers=" + wrapperCount
                + ", hook_errors=" + hookErrors;
    }

    /** Always-available global bus exposed through {@code GeneCoreApi.extensions()}. */
    public static ExtensionOverrides externalOverrides() {
        return ExternalOverrides.INSTANCE;
    }

    private enum ExternalOverrides implements ExtensionOverrides {
        INSTANCE;

        @Override
        public String owner() {
            return "genecore:api";
        }

        @Override
        public void texture(TextureTarget target, String targetKey, String replacementKey, int priority) {
            if (target == null || targetKey == null || !ExtensionPlatform.isNamespacedId(targetKey)) {
                throw new IllegalArgumentException("invalid texture target key: " + targetKey);
            }
            if (replacementKey == null || !ExtensionPlatform.isNamespacedId(replacementKey)) {
                throw new IllegalArgumentException("invalid replacement texture key: " + replacementKey);
            }
            EXTERNAL_ORDER_SEQUENCE.incrementAndGet();
            registerTexture(this.owner(), EXTERNAL_ORDER, target, targetKey.trim(), replacementKey.trim(), priority);
        }

        @Override
        public void description(String translationKey, String text, int priority) {
            if (translationKey == null || translationKey.isBlank() || text == null) {
                throw new IllegalArgumentException("description key and text are required");
            }
            registerDescription(this.owner(), EXTERNAL_ORDER, translationKey.trim(), text, priority);
        }

        @Override
        public void mechanic(MechanicPoint point, String hookId, int priority, MechanicHook hook,
                boolean replacesDefault) {
            if (point == null || hookId == null || hookId.isBlank() || hook == null) {
                throw new IllegalArgumentException("mechanic point, hook id and hook are required");
            }
            registerMechanic(this.owner(), EXTERNAL_ORDER, point, hookId.trim(), priority, replacesDefault, hook);
        }

        @Override
        public boolean declare(ExtensionDescriptor descriptor) {
            return ExtensionRegistry.register(descriptor);
        }

        @Override
        public boolean control(ExtensionDescriptor descriptor, MechanicPoint point, ExtensionMode mode,
                MechanicHook hook, MechanicHook fallback) {
            if (descriptor == null || point == null || mode == null) {
                return false;
            }
            if (!ExtensionRegistry.isRegistered(descriptor.extensionId())
                    && !ExtensionRegistry.register(descriptor)) {
                return false;
            }
            boolean ok = registerControl(descriptor, EXTERNAL_ORDER, point, mode, hook, fallback);
            if (ok) {
                ExtensionRegistry.markActive(descriptor.extensionId());
            }
            return ok;
        }

        @Override
        public boolean wrap(ExtensionDescriptor descriptor, MechanicPoint point, MechanicWrapper wrapper) {
            if (descriptor == null || point == null || wrapper == null) {
                return false;
            }
            if (!ExtensionRegistry.isRegistered(descriptor.extensionId())
                    && !ExtensionRegistry.register(descriptor)) {
                return false;
            }
            boolean ok = registerWrapper(descriptor, EXTERNAL_ORDER, point, wrapper);
            if (ok) {
                ExtensionRegistry.markActive(descriptor.extensionId());
            }
            return ok;
        }

        @Override
        public boolean setEnabled(String extensionId, boolean enabled) {
            boolean changed = ExtensionRegistry.setEnabled(extensionId, enabled);
            if (changed) {
                notifyExtensionStateChanged();
            }
            return changed;
        }

        @Override
        public java.util.List<com.genecore.api.ExtensionStatus> extensionStatuses() {
            return ExtensionRegistry.all();
        }

        @Override
        public boolean replaceGene(ExtensionDescriptor descriptor, com.genecore.api.GeneSpec replacement) {
            return GeneOverrides.applyReplaceExternal(descriptor, replacement);
        }

        @Override
        public boolean patchGene(ExtensionDescriptor descriptor, com.genecore.api.GenePatch patch) {
            return GeneOverrides.applyPatchExternal(descriptor, patch);
        }

        @Override
        public boolean disableGene(ExtensionDescriptor descriptor, String geneId) {
            return GeneOverrides.applyDisableExternal(descriptor, geneId);
        }
    }
}
