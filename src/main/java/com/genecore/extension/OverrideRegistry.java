package com.genecore.extension;

import com.genecore.api.ExtensionDescriptor;
import com.genecore.api.ExtensionMode;
import com.genecore.api.ExtensionReplacementPolicy;
import com.genecore.api.ExtensionOverrides;
import com.genecore.api.MechanicContext;
import com.genecore.api.MechanicControlOptions;
import com.genecore.api.MechanicControlState;
import com.genecore.api.MechanicControllerInfo;
import com.genecore.api.MechanicDecision;
import com.genecore.api.MechanicDiagnostic;
import com.genecore.api.MechanicHook;
import com.genecore.api.MechanicOutcome;
import com.genecore.api.MechanicPoint;
import com.genecore.api.MechanicResult;
import com.genecore.api.MechanicStatus;
import com.genecore.api.MechanicTraceStep;
import com.genecore.api.MechanicWrapper;
import com.genecore.api.TextureTarget;
import com.genecore.foundation.expression.ExpressionCache;
import com.genecore.foundation.extension.ContributionRegistry;
import com.genecore.foundation.extension.ExtensionRegistry;
import com.genecore.foundation.mechanic.MechanicCompiler;
import com.genecore.foundation.mechanic.MechanicConflictDetail;
import com.genecore.foundation.mechanic.MechanicContribution;
import com.genecore.foundation.mechanic.MechanicPipeline;
import com.genecore.foundation.mechanic.MechanicSuppressed;
import com.genecore.foundation.mechanic.MechanicWrapperBinding;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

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
    private static final Map<TextureTarget, Map<String, List<TextureEntry>>> TEXTURES = new EnumMap<>(TextureTarget.class);
    private static final Map<String, List<DescriptionEntry>> DESCRIPTIONS = new HashMap<>();
    private static final Map<MechanicPoint, List<MechanicEntry>> MECHANICS = new EnumMap<>(MechanicPoint.class);
    private static final Map<MechanicPoint, List<WrapperEntry>> WRAPPERS = new EnumMap<>(MechanicPoint.class);
    private static final Map<MechanicPoint, CompiledPoint> COMPILED = new EnumMap<>(MechanicPoint.class);
    private static final java.util.ArrayDeque<MechanicTrace> TRACE = new java.util.ArrayDeque<>();
    private static final java.util.ArrayDeque<MechanicTraceStep> TRACE_STEPS = new java.util.ArrayDeque<>();
    private static final java.util.ArrayDeque<MechanicDiagnostic> DIAGNOSTICS = new java.util.ArrayDeque<>();
    private static final int TRACE_LIMIT = 256;
    private static final int DIAGNOSTIC_LIMIT = 128;
    private static final AtomicLong DIAGNOSTIC_SEQUENCE = new AtomicLong();
    private static long compiledCount;
    private static long compiledBuildNanos;
    private static int hookErrors;
    private static long mechanicVersion = 1L;

    private record CompiledPoint(long mechanicVersion, long contributionVersion, long extensionVersion,
            MechanicCompiler.CompiledPoint compiled) {
    }

    static {
        ContributionRegistry.registerCleanupHook(OverrideRegistry::removeExtension);
        ContributionRegistry.registerContributionCleanupHook(OverrideRegistry::removeContribution);
        ContributionRegistry.registerChangeListener(OverrideRegistry::notifyExtensionStateChanged);
    }

    private OverrideRegistry() {
    }

    /** Diagnostic record of one hook invocation (bounded ring buffer). */
    public record MechanicTrace(MechanicPoint point, String targetId, String owner, String hookId,
            String decision, String note) {
    }

    public record TextureEntry(String owner, int order, long sequence, int priority, String replacement,
            String extensionId, String contributionId, boolean structured) {
        public TextureEntry(String owner, int order, long sequence, int priority, String replacement) {
            this(owner, order, sequence, priority, replacement, "", "", false);
        }
    }

    public record DescriptionEntry(String owner, int order, long sequence, int priority, String text,
            String extensionId, String contributionId, boolean structured) {
        public DescriptionEntry(String owner, int order, long sequence, int priority, String text) {
            this(owner, order, sequence, priority, text, "", "", false);
        }
    }

    /**
     * One mechanic binding. Legacy entries have {@code structured=false} and preserve the
     * historical load-order tie break. Structured entries carry the source descriptor extension id
     * and use deterministic priority -> extensionId ordering.
     */
    public record MechanicEntry(String owner, int order, long sequence, String hookId, int priority,
            boolean replacesDefault, MechanicHook hook, String extensionId, ExtensionMode mode,
            MechanicHook fallback, boolean structured, String contributionId, MechanicControlOptions options) {
        public MechanicEntry(String owner, int order, long sequence, String hookId, int priority,
                boolean replacesDefault, MechanicHook hook, String extensionId, ExtensionMode mode,
                MechanicHook fallback, boolean structured, String contributionId) {
            this(owner, order, sequence, hookId, priority, replacesDefault, hook, extensionId, mode,
                    fallback, structured, contributionId, MechanicControlOptions.defaults());
        }

        public MechanicEntry(String owner, int order, long sequence, String hookId, int priority,
                boolean replacesDefault, MechanicHook hook, String extensionId, ExtensionMode mode,
                MechanicHook fallback, boolean structured) {
            this(owner, order, sequence, hookId, priority, replacesDefault, hook, extensionId, mode,
                    fallback, structured, "", MechanicControlOptions.defaults());
        }
    }

    public record WrapperEntry(String owner, int order, long sequence, String extensionId, int priority,
            MechanicWrapper wrapper, String contributionId, MechanicControlOptions options) {
        public WrapperEntry(String owner, int order, long sequence, String extensionId, int priority,
                MechanicWrapper wrapper, String contributionId) {
            this(owner, order, sequence, extensionId, priority, wrapper, contributionId,
                    MechanicControlOptions.defaults());
        }

        public WrapperEntry(String owner, int order, long sequence, String extensionId, int priority,
                MechanicWrapper wrapper) {
            this(owner, order, sequence, extensionId, priority, wrapper, "",
                    MechanicControlOptions.defaults());
        }
    }

    /** Deterministic conflict report for two extensions claiming the same terminal mechanism slot. */
    public record MechanicConflict(MechanicPoint point, String firstExtensionId, String secondExtensionId,
            String winnerExtensionId, String reason) {
    }

    private static final Comparator<TextureEntry> TEXTURE_COMPARATOR = (a, b) -> {
        int priority = Integer.compare(b.priority(), a.priority());
        if (priority != 0) {
            return priority;
        }
        if (a.structured() && b.structured()) {
            int ext = a.extensionId().compareTo(b.extensionId());
            if (ext != 0) {
                return ext;
            }
            return Long.compare(a.sequence(), b.sequence());
        }
        if (a.structured() != b.structured()) {
            return a.structured() ? -1 : 1;
        }
        int order = Integer.compare(b.order(), a.order());
        if (order != 0) {
            return order;
        }
        return Long.compare(b.sequence(), a.sequence());
    };

    private static final Comparator<DescriptionEntry> DESCRIPTION_COMPARATOR = (a, b) -> {
        int priority = Integer.compare(b.priority(), a.priority());
        if (priority != 0) {
            return priority;
        }
        if (a.structured() && b.structured()) {
            int ext = a.extensionId().compareTo(b.extensionId());
            if (ext != 0) {
                return ext;
            }
            return Long.compare(a.sequence(), b.sequence());
        }
        if (a.structured() != b.structured()) {
            return a.structured() ? -1 : 1;
        }
        int order = Integer.compare(b.order(), a.order());
        if (order != 0) {
            return order;
        }
        return Long.compare(b.sequence(), a.sequence());
    };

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
        addTextureEntry(new TextureEntry(owner == null ? "" : owner, order, SEQUENCE.incrementAndGet(),
                priority, replacement, "", "", false), target, targetKey);
    }

    static synchronized void registerTrackedTexture(String owner, int order, TextureTarget target,
            String targetKey, String replacement, int priority, String extensionId, String contributionId) {
        registerTrackedTexture(owner, order, target, targetKey, replacement, priority, extensionId,
                contributionId, true);
    }

    static synchronized void registerTrackedTexture(String owner, int order, TextureTarget target,
            String targetKey, String replacement, int priority, String extensionId, String contributionId,
            boolean structured) {
        if (target == null || targetKey == null || targetKey.isBlank() || replacement == null
                || replacement.isBlank()) {
            return;
        }
        Map<String, List<TextureEntry>> byKey = TEXTURES.computeIfAbsent(target, ignored -> new HashMap<>());
        List<TextureEntry> entries = byKey.computeIfAbsent(targetKey, ignored -> new ArrayList<>());
        ArrayList<String> stale = new ArrayList<>();
        entries.removeIf(existing -> {
            if (existing.extensionId().equals(extensionId)) {
                if (!existing.contributionId().isEmpty() && !existing.contributionId().equals(contributionId)) {
                    stale.add(existing.contributionId());
                }
                return true;
            }
            return false;
        });
        addTextureEntry(new TextureEntry(owner == null ? "" : owner, order, SEQUENCE.incrementAndGet(),
                priority, replacement, extensionId == null ? "" : extensionId,
                contributionId == null ? "" : contributionId, structured), target, targetKey);
        for (String staleId : stale) {
            ContributionRegistry.uninstallContribution(staleId);
        }
    }

    private static void addTextureEntry(TextureEntry candidate, TextureTarget target, String targetKey) {
        if (target == null || targetKey == null || targetKey.isBlank() || candidate.replacement() == null
                || candidate.replacement().isBlank()) {
            return;
        }
        Map<String, List<TextureEntry>> byKey = TEXTURES.computeIfAbsent(target, ignored -> new HashMap<>());
        List<TextureEntry> entries = byKey.computeIfAbsent(targetKey, ignored -> new ArrayList<>());
        entries.add(candidate);
        entries.sort(TEXTURE_COMPARATOR);
    }

    static synchronized boolean registerStructuredTexture(ExtensionDescriptor descriptor, int order,
            TextureTarget target, String targetKey, String replacement, int priority) {
        if (descriptor == null || target == null || targetKey == null || targetKey.isBlank()
                || replacement == null || replacement.isBlank()) {
            return false;
        }
        // Register the new contribution first: if registration fails (for example the extension is no
        // longer registered), the existing physical entry and its ledger row stay untouched.
        String contributionId = ContributionRegistry.register(descriptor, "texture",
                "texture_override", target.name() + ":" + targetKey, priority);
        if (contributionId.isEmpty()) {
            return false;
        }
        registerTrackedTexture(descriptor.ownerModId(), order, target, targetKey, replacement,
                priority, descriptor.extensionId(), contributionId, true);
        return true;
    }

    static synchronized void registerDescription(String owner, int order, String translationKey, String text,
            int priority) {
        addDescriptionEntry(new DescriptionEntry(owner == null ? "" : owner, order,
                SEQUENCE.incrementAndGet(), priority, text, "", "", false), translationKey);
    }

    static synchronized void registerTrackedDescription(String owner, int order, String translationKey,
            String text, int priority, String extensionId, String contributionId) {
        registerTrackedDescription(owner, order, translationKey, text, priority, extensionId,
                contributionId, true);
    }

    static synchronized void registerTrackedDescription(String owner, int order, String translationKey,
            String text, int priority, String extensionId, String contributionId, boolean structured) {
        if (translationKey == null || translationKey.isBlank() || text == null) {
            return;
        }
        List<DescriptionEntry> entries = DESCRIPTIONS.computeIfAbsent(translationKey,
                ignored -> new ArrayList<>());
        ArrayList<String> stale = new ArrayList<>();
        entries.removeIf(existing -> {
            if (existing.extensionId().equals(extensionId)) {
                if (!existing.contributionId().isEmpty() && !existing.contributionId().equals(contributionId)) {
                    stale.add(existing.contributionId());
                }
                return true;
            }
            return false;
        });
        addDescriptionEntry(new DescriptionEntry(owner == null ? "" : owner, order,
                SEQUENCE.incrementAndGet(), priority, text, extensionId == null ? "" : extensionId,
                contributionId == null ? "" : contributionId, structured), translationKey);
        for (String staleId : stale) {
            ContributionRegistry.uninstallContribution(staleId);
        }
    }

    private static void addDescriptionEntry(DescriptionEntry candidate, String translationKey) {
        if (translationKey == null || translationKey.isBlank() || candidate.text() == null) {
            return;
        }
        List<DescriptionEntry> entries = DESCRIPTIONS.computeIfAbsent(translationKey,
                ignored -> new ArrayList<>());
        entries.add(candidate);
        entries.sort(DESCRIPTION_COMPARATOR);
    }

    static synchronized boolean registerStructuredDescription(ExtensionDescriptor descriptor, int order,
            String translationKey, String text, int priority) {
        if (descriptor == null || translationKey == null || translationKey.isBlank() || text == null) {
            return false;
        }
        // Register the new contribution first so a rejected registration cannot delete the old entry/row.
        String contributionId = ContributionRegistry.register(descriptor, "description",
                "description_override", translationKey, priority);
        if (contributionId.isEmpty()) {
            return false;
        }
        registerTrackedDescription(descriptor.ownerModId(), order, translationKey, text,
                priority, descriptor.extensionId(), contributionId, true);
        return true;
    }

    static synchronized void registerMechanic(String owner, int order, MechanicPoint point, String hookId,
            int priority, boolean replacesDefault, MechanicHook hook) {
        registerMechanic(owner, order, point, hookId, priority, replacesDefault, hook, "", "");
    }

    static synchronized void registerTrackedMechanic(String owner, int order, MechanicPoint point,
            String hookId, int priority, boolean replacesDefault, MechanicHook hook,
            String extensionId, String contributionId) {
        registerMechanic(owner, order, point, hookId, priority, replacesDefault, hook,
                extensionId, contributionId);
    }

    private static void registerMechanic(String owner, int order, MechanicPoint point, String hookId,
            int priority, boolean replacesDefault, MechanicHook hook, String extensionId,
            String contributionId) {
        if (point == null || hookId == null || hookId.isBlank() || hook == null) {
            return;
        }
        ExtensionMode mode = replacesDefault ? ExtensionMode.REPLACE : ExtensionMode.APPEND;
        String ownerValue = owner == null ? "" : owner;
        String ext = extensionId == null ? "" : extensionId;
        MechanicEntry entry = new MechanicEntry(ownerValue, order, SEQUENCE.incrementAndGet(), hookId,
                priority, replacesDefault, hook, ext.isEmpty() ? hookId : ext, mode, null, false,
                contributionId == null ? "" : contributionId);
        List<MechanicEntry> list = MECHANICS.computeIfAbsent(point, ignored -> new ArrayList<>());
        ArrayList<String> stale = new ArrayList<>();
        if (!ext.isEmpty()) {
            list.removeIf(existing -> {
                if (existing.extensionId().equals(ext) && !existing.structured()) {
                    if (!existing.contributionId().isEmpty() && !existing.contributionId().equals(contributionId)) {
                        stale.add(existing.contributionId());
                    }
                    return true;
                }
                return false;
            });
        }
        list.add(entry);
        list.sort(MECHANIC_COMPARATOR);
        touchMechanics();
        for (String staleId : stale) {
            ContributionRegistry.uninstallContribution(staleId);
        }
    }

    /**
     * Stage 03: registers a typed structured control. Returns false for invalid arguments, a
     * descriptor with ADDITIVE_ONLY policy requesting a non-additive mode, or a disallowed mode.
     */
    public static synchronized boolean registerControl(ExtensionDescriptor descriptor, int order,
            MechanicPoint point, ExtensionMode mode, MechanicHook hook, MechanicHook fallback) {
        return registerControl(descriptor, order, point, mode, MechanicControlOptions.defaults(), hook, fallback);
    }

    public static synchronized boolean registerControl(ExtensionDescriptor descriptor, int order,
            MechanicPoint point, ExtensionMode mode, MechanicControlOptions options, MechanicHook hook,
            MechanicHook fallback) {
        MechanicControlOptions effectiveOptions = options == null ? MechanicControlOptions.defaults() : options;
        if (descriptor == null || point == null || mode == null) {
            recordDiagnostic("INVALID_MECHANIC_CONTROL", point, descriptor == null ? "" : descriptor.extensionId(),
                    "descriptor, mechanic point and mode are required");
            return false;
        }
        if (mode == ExtensionMode.WRAP) {
            recordDiagnostic("INVALID_MECHANIC_CONTROL", point, descriptor.extensionId(),
                    "mode wrap must be registered via wrap()");
            return false;
        }
        if (!validOptions(descriptor, effectiveOptions)) {
            return false;
        }
        if (descriptor.replacementPolicy() == ExtensionReplacementPolicy.ADDITIVE_ONLY
                && !mode.isAdditiveOnly()) {
            recordDiagnostic("EXTENSION_POLICY_DENIED", point, descriptor.extensionId(),
                    "ADDITIVE_ONLY extension cannot use mode " + mode.id());
            return false;
        }
        boolean hookRequired = mode == ExtensionMode.APPEND || mode == ExtensionMode.MODIFY
                || mode == ExtensionMode.REPLACE || mode == ExtensionMode.TAKEOVER
                || mode == ExtensionMode.FALLBACK;
        MechanicHook effectiveHook = hook != null ? hook : (mode == ExtensionMode.FALLBACK ? fallback : null);
        if (hookRequired && effectiveHook == null) {
            recordDiagnostic("INVALID_MECHANIC_CONTROL", point, descriptor.extensionId(),
                    "mode " + mode.id() + " requires a hook");
            return false;
        }
        List<MechanicEntry> list = MECHANICS.computeIfAbsent(point, ignored -> new ArrayList<>());
        ArrayList<MechanicEntry> replaced = new ArrayList<>();
        ArrayList<String> stale = new ArrayList<>();
        list.removeIf(existing -> {
            if (existing.structured() && existing.extensionId().equals(descriptor.extensionId())) {
                replaced.add(existing);
                if (!existing.contributionId().isEmpty()) {
                    stale.add(existing.contributionId());
                }
                return true;
            }
            return false;
        });
        int effectivePriority = effectiveOptions.effectivePriority(descriptor.priority());
        String contributionId = ContributionRegistry.register(descriptor, "mechanic", "mechanic_control",
                point.id(), effectivePriority);
        if (contributionId.isEmpty()) {
            // Auto-declared descriptor failed (for example owner extension was unregistered/uninstalled mid-call):
            // restore previous entries rather than silently leaving a gap.
            for (MechanicEntry previous : replaced) {
                if (!list.contains(previous)) {
                    list.add(previous);
                }
            }
            list.sort(MECHANIC_COMPARATOR);
            return false;
        }
        MechanicEntry entry = new MechanicEntry(descriptor.ownerModId(), order, SEQUENCE.incrementAndGet(),
                descriptor.extensionId(), effectivePriority, mode == ExtensionMode.REPLACE
                        || mode == ExtensionMode.TAKEOVER, effectiveHook, descriptor.extensionId(), mode,
                fallback, true, contributionId, effectiveOptions);
        list.add(entry);
        list.sort(MECHANIC_COMPARATOR);
        for (String staleId : stale) {
            ContributionRegistry.uninstallContribution(staleId);
        }
        touchMechanics();
        return true;
    }

    public static synchronized boolean registerWrapper(ExtensionDescriptor descriptor, int order,
            MechanicPoint point, MechanicWrapper wrapper) {
        return registerWrapper(descriptor, order, point, MechanicControlOptions.defaults(), wrapper);
    }

    public static synchronized boolean registerWrapper(ExtensionDescriptor descriptor, int order,
            MechanicPoint point, MechanicControlOptions options, MechanicWrapper wrapper) {
        MechanicControlOptions effectiveOptions = options == null ? MechanicControlOptions.defaults() : options;
        if (descriptor == null || point == null || wrapper == null) {
            recordDiagnostic("INVALID_MECHANIC_WRAPPER", point, descriptor == null ? "" : descriptor.extensionId(),
                    "descriptor, mechanic point and wrapper are required");
            return false;
        }
        if (!validOptions(descriptor, effectiveOptions)) {
            return false;
        }
        if (descriptor.replacementPolicy() == ExtensionReplacementPolicy.ADDITIVE_ONLY
                && !ExtensionMode.WRAP.isAdditiveOnly()) {
            recordDiagnostic("EXTENSION_POLICY_DENIED", point, descriptor.extensionId(),
                    "ADDITIVE_ONLY extension cannot register WRAP");
            return false;
        }
        List<WrapperEntry> list = WRAPPERS.computeIfAbsent(point, ignored -> new ArrayList<>());
        ArrayList<WrapperEntry> replaced = new ArrayList<>();
        ArrayList<String> stale = new ArrayList<>();
        list.removeIf(existing -> {
            if (existing.extensionId().equals(descriptor.extensionId())) {
                replaced.add(existing);
                if (!existing.contributionId().isEmpty()) {
                    stale.add(existing.contributionId());
                }
                return true;
            }
            return false;
        });
        int effectivePriority = effectiveOptions.effectivePriority(descriptor.priority());
        String contributionId = ContributionRegistry.register(descriptor, "mechanic", "mechanic_wrapper",
                point.id(), effectivePriority);
        if (contributionId.isEmpty()) {
            for (WrapperEntry previous : replaced) {
                if (!list.contains(previous)) {
                    list.add(previous);
                }
            }
            list.sort(WRAPPER_COMPARATOR);
            return false;
        }
        WrapperEntry entry = new WrapperEntry(descriptor.ownerModId(), order, SEQUENCE.incrementAndGet(),
                descriptor.extensionId(), effectivePriority, wrapper, contributionId, effectiveOptions);
        list.add(entry);
        list.sort(WRAPPER_COMPARATOR);
        for (String staleId : stale) {
            ContributionRegistry.uninstallContribution(staleId);
        }
        touchMechanics();
        return true;
    }

    private static boolean validOptions(ExtensionDescriptor descriptor, MechanicControlOptions options) {
        String self = descriptor.extensionId();
        if (!options.replacesExtensionId().isEmpty() && options.replacesExtensionId().equals(self)) {
            recordDiagnostic("INVALID_MECHANIC_OPTIONS", null, self, "contribution cannot replace itself");
            return false;
        }
        if (options.dependsOn().contains(self)) {
            recordDiagnostic("INVALID_MECHANIC_OPTIONS", null, self, "contribution cannot depend on itself");
            return false;
        }
        if (options.conflictsWith().contains(self)) {
            recordDiagnostic("INVALID_MECHANIC_OPTIONS", null, self, "contribution cannot conflict with itself");
            return false;
        }
        return true;
    }

    private static boolean textureActive(TextureEntry entry) {
        if (!entry.contributionId().isEmpty()) {
            return ContributionRegistry.isActive(entry.contributionId());
        }
        return !entry.structured() || ExtensionRegistry.isActive(entry.extensionId());
    }

    private static boolean descriptionActive(DescriptionEntry entry) {
        if (!entry.contributionId().isEmpty()) {
            return ContributionRegistry.isActive(entry.contributionId());
        }
        return !entry.structured() || ExtensionRegistry.isActive(entry.extensionId());
    }

    /** Physical cleanup for uninstall: removes every texture/description/hook/wrapper of one extension. */
    public static synchronized void removeExtension(String extensionId) {
        if (extensionId == null || extensionId.isEmpty()) {
            return;
        }
        boolean changed = false;
        for (Map<String, List<TextureEntry>> byKey : TEXTURES.values()) {
            for (java.util.Iterator<List<TextureEntry>> it = byKey.values().iterator(); it.hasNext();) {
                List<TextureEntry> list = it.next();
                if (list.removeIf(entry -> extensionId.equals(entry.extensionId()))) {
                    changed = true;
                }
                if (list.isEmpty()) {
                    it.remove();
                }
            }
        }
        for (java.util.Iterator<Map.Entry<String, List<DescriptionEntry>>> it = DESCRIPTIONS.entrySet().iterator();
                it.hasNext();) {
            List<DescriptionEntry> list = it.next().getValue();
            if (list.removeIf(entry -> extensionId.equals(entry.extensionId()))) {
                changed = true;
            }
            if (list.isEmpty()) {
                it.remove();
            }
        }
        for (List<MechanicEntry> list : MECHANICS.values()) {
            if (list.removeIf(entry -> extensionId.equals(entry.extensionId()))) {
                changed = true;
            }
        }
        for (List<WrapperEntry> list : WRAPPERS.values()) {
            if (list.removeIf(entry -> extensionId.equals(entry.extensionId()))) {
                changed = true;
            }
        }
        if (changed) {
            touchMechanics();
        }
    }

    /** Physical cleanup when one contribution is uninstalled. */
    public static synchronized void removeContribution(String contributionId) {
        if (contributionId == null || contributionId.isEmpty()) {
            return;
        }
        boolean changed = false;
        for (Map<String, List<TextureEntry>> byKey : TEXTURES.values()) {
            for (java.util.Iterator<List<TextureEntry>> it = byKey.values().iterator(); it.hasNext();) {
                List<TextureEntry> list = it.next();
                if (list.removeIf(entry -> contributionId.equals(entry.contributionId()))) {
                    changed = true;
                }
                if (list.isEmpty()) {
                    it.remove();
                }
            }
        }
        for (java.util.Iterator<Map.Entry<String, List<DescriptionEntry>>> it = DESCRIPTIONS.entrySet().iterator();
                it.hasNext();) {
            List<DescriptionEntry> list = it.next().getValue();
            if (list.removeIf(entry -> contributionId.equals(entry.contributionId()))) {
                changed = true;
            }
            if (list.isEmpty()) {
                it.remove();
            }
        }
        for (List<MechanicEntry> list : MECHANICS.values()) {
            if (list.removeIf(entry -> contributionId.equals(entry.contributionId()))) {
                changed = true;
            }
        }
        for (List<WrapperEntry> list : WRAPPERS.values()) {
            if (list.removeIf(entry -> contributionId.equals(entry.contributionId()))) {
                changed = true;
            }
        }
        if (changed) {
            touchMechanics();
        }
    }

    private static void touchMechanics() {
        mechanicVersion++;
        COMPILED.clear();
        ExpressionCache.shared().clear();
    }

    private static synchronized void recordDiagnostic(String code, MechanicPoint point, String extensionId,
            String detail) {
        DIAGNOSTICS.addLast(new MechanicDiagnostic(code, point, extensionId, detail,
                DIAGNOSTIC_SEQUENCE.incrementAndGet()));
        while (DIAGNOSTICS.size() > DIAGNOSTIC_LIMIT) {
            DIAGNOSTICS.removeFirst();
        }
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
        COMPILED.clear();
        TRACE.clear();
        TRACE_STEPS.clear();
        DIAGNOSTICS.clear();
        SEQUENCE.set(0L);
        compiledCount = 0L;
        compiledBuildNanos = 0L;
        hookErrors = 0;
        touchMechanics();
    }

    /** Immutable copy of override tables and counters used by atomic commit rollback. */
    static final class Snapshot {
        private final Map<TextureTarget, Map<String, List<TextureEntry>>> textures;
        private final Map<String, List<DescriptionEntry>> descriptions;
        private final Map<MechanicPoint, List<MechanicEntry>> mechanics;
        private final Map<MechanicPoint, List<WrapperEntry>> wrappers;
        private final List<MechanicTrace> trace;
        private final List<MechanicTraceStep> traceSteps;
        private final List<MechanicDiagnostic> diagnostics;
        private final int hookErrors;
        private final long mechanicVersion;
        private final long sequence;
        private final long externalOrderSequence;
        private final long compiledCount;
        private final long compiledBuildNanos;
        private final long diagnosticSequence;

        private Snapshot(Map<TextureTarget, Map<String, List<TextureEntry>>> textures,
                Map<String, List<DescriptionEntry>> descriptions, Map<MechanicPoint, List<MechanicEntry>> mechanics,
                Map<MechanicPoint, List<WrapperEntry>> wrappers, List<MechanicTrace> trace,
                List<MechanicTraceStep> traceSteps, List<MechanicDiagnostic> diagnostics, int hookErrors,
                long mechanicVersion, long sequence, long externalOrderSequence, long compiledCount,
                long compiledBuildNanos, long diagnosticSequence) {
            this.textures = new EnumMap<>(TextureTarget.class);
            for (Map.Entry<TextureTarget, Map<String, List<TextureEntry>>> entry : textures.entrySet()) {
                Map<String, List<TextureEntry>> copy = new HashMap<>();
                for (Map.Entry<String, List<TextureEntry>> keyEntry : entry.getValue().entrySet()) {
                    copy.put(keyEntry.getKey(), new ArrayList<>(keyEntry.getValue()));
                }
                this.textures.put(entry.getKey(), copy);
            }
            this.descriptions = new HashMap<>();
            for (Map.Entry<String, List<DescriptionEntry>> entry : descriptions.entrySet()) {
                this.descriptions.put(entry.getKey(), new ArrayList<>(entry.getValue()));
            }
            this.mechanics = new EnumMap<>(MechanicPoint.class);
            for (Map.Entry<MechanicPoint, List<MechanicEntry>> entry : mechanics.entrySet()) {
                this.mechanics.put(entry.getKey(), new ArrayList<>(entry.getValue()));
            }
            this.wrappers = new EnumMap<>(MechanicPoint.class);
            for (Map.Entry<MechanicPoint, List<WrapperEntry>> entry : wrappers.entrySet()) {
                this.wrappers.put(entry.getKey(), new ArrayList<>(entry.getValue()));
            }
            this.trace = new ArrayList<>(trace);
            this.traceSteps = new ArrayList<>(traceSteps);
            this.diagnostics = new ArrayList<>(diagnostics);
            this.hookErrors = hookErrors;
            this.mechanicVersion = mechanicVersion;
            this.sequence = sequence;
            this.externalOrderSequence = externalOrderSequence;
            this.compiledCount = compiledCount;
            this.compiledBuildNanos = compiledBuildNanos;
            this.diagnosticSequence = diagnosticSequence;
        }
    }

    static synchronized Snapshot snapshotState() {
        return new Snapshot(TEXTURES, DESCRIPTIONS, MECHANICS, WRAPPERS, List.copyOf(TRACE),
                List.copyOf(TRACE_STEPS), List.copyOf(DIAGNOSTICS), hookErrors, mechanicVersion,
                SEQUENCE.get(), EXTERNAL_ORDER_SEQUENCE.get(), compiledCount, compiledBuildNanos,
                DIAGNOSTIC_SEQUENCE.get());
    }

    static synchronized void restoreState(Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        TEXTURES.clear();
        for (Map.Entry<TextureTarget, Map<String, List<TextureEntry>>> entry : snapshot.textures.entrySet()) {
            Map<String, List<TextureEntry>> copy = new HashMap<>();
            for (Map.Entry<String, List<TextureEntry>> keyEntry : entry.getValue().entrySet()) {
                copy.put(keyEntry.getKey(), new ArrayList<>(keyEntry.getValue()));
            }
            TEXTURES.put(entry.getKey(), copy);
        }
        DESCRIPTIONS.clear();
        for (Map.Entry<String, List<DescriptionEntry>> entry : snapshot.descriptions.entrySet()) {
            DESCRIPTIONS.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        }
        MECHANICS.clear();
        for (Map.Entry<MechanicPoint, List<MechanicEntry>> entry : snapshot.mechanics.entrySet()) {
            MECHANICS.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        }
        WRAPPERS.clear();
        for (Map.Entry<MechanicPoint, List<WrapperEntry>> entry : snapshot.wrappers.entrySet()) {
            WRAPPERS.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        }
        COMPILED.clear();
        TRACE.clear();
        TRACE.addAll(snapshot.trace);
        TRACE_STEPS.clear();
        TRACE_STEPS.addAll(snapshot.traceSteps);
        DIAGNOSTICS.clear();
        DIAGNOSTICS.addAll(snapshot.diagnostics);
        hookErrors = snapshot.hookErrors;
        mechanicVersion = snapshot.mechanicVersion;
        SEQUENCE.set(snapshot.sequence);
        EXTERNAL_ORDER_SEQUENCE.set(snapshot.externalOrderSequence);
        compiledCount = snapshot.compiledCount;
        compiledBuildNanos = snapshot.compiledBuildNanos;
        DIAGNOSTIC_SEQUENCE.set(snapshot.diagnosticSequence);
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
        if (!entry.contributionId().isEmpty()) {
            return ContributionRegistry.isActive(entry.contributionId());
        }
        if (entry.structured()) {
            return ExtensionRegistry.isActive(entry.extensionId());
        }
        return true;
    }

    private static boolean active(WrapperEntry entry) {
        if (!entry.contributionId().isEmpty()) {
            return ContributionRegistry.isActive(entry.contributionId());
        }
        return ExtensionRegistry.isActive(entry.extensionId());
    }

    // ------------------------------------------------------------------ resolution

    public static synchronized String resolveTexture(TextureTarget target, String targetKey, String fallback) {
        if (target == null || targetKey == null) {
            return fallback;
        }
        Map<String, List<TextureEntry>> byKey = TEXTURES.get(target);
        if (byKey == null) {
            return fallback;
        }
        List<TextureEntry> entries = byKey.get(targetKey);
        if (entries == null) {
            return fallback;
        }
        for (TextureEntry entry : entries) {
            if (textureActive(entry)) {
                return entry.replacement();
            }
        }
        return fallback;
    }

    public static synchronized String resolveDescription(String translationKey) {
        if (translationKey == null) {
            return null;
        }
        List<DescriptionEntry> entries = DESCRIPTIONS.get(translationKey);
        if (entries == null) {
            return null;
        }
        for (DescriptionEntry entry : entries) {
            if (descriptionActive(entry)) {
                return entry.text();
            }
        }
        return null;
    }

    /**
     * Stage 05: runs the unified mechanic pipeline with an already-computed original value.
     * Eager callers keep their historical {@code baseValue} contract; the pipeline still records
     * whether the original/default result participates in the final outcome.
     */
    public static MechanicOutcome runMechanic(MechanicPoint point, String targetId, Map<String, Object> data,
            Object baseValue) {
        if (point == null) {
            return new MechanicOutcome(MechanicDecision.PASS, baseValue);
        }
        return execute(point, targetId, data, baseValue, false, null);
    }

    /**
     * Stage 05: lazy original-implementation overload. The supplier is invoked only when the
     * original/default path is actually needed (not for successful TAKEOVER/REPLACE/CANCEL/DISABLE).
     */
    public static MechanicOutcome runMechanicLazy(MechanicPoint point, String targetId,
            Map<String, Object> data, Supplier<Object> originalImplementation) {
        if (point == null) {
            Object value = null;
            if (originalImplementation != null) {
                value = originalImplementation.get();
            }
            return new MechanicOutcome(MechanicDecision.PASS, value);
        }
        return execute(point, targetId, data, null, true, originalImplementation);
    }

    private static MechanicOutcome execute(MechanicPoint point, String targetId, Map<String, Object> data,
            Object baseValue, boolean lazyOriginal, Supplier<Object> originalImplementation) {
        CompiledPoint compiledPoint = compiled(point);
        MechanicOutcome outcome = MechanicPipeline.execute(point, targetId, data, baseValue, lazyOriginal,
                originalImplementation, compiledPoint.compiled());
        appendTrace(outcome.trace());
        return outcome;
    }

    private static CompiledPoint compiled(MechanicPoint point) {
        synchronized (OverrideRegistry.class) {
            long mv = mechanicVersion;
            long cv = ContributionRegistry.version();
            long ev = ExtensionRegistry.version();
            CompiledPoint cached = COMPILED.get(point);
            if (cached != null && cached.mechanicVersion() == mv
                    && cached.contributionVersion() == cv && cached.extensionVersion() == ev) {
                return cached;
            }
            long start = System.nanoTime();
            ArrayList<MechanicContribution> activeContributions = new ArrayList<>();
            List<MechanicEntry> registered = MECHANICS.get(point);
            if (registered != null) {
                for (MechanicEntry entry : registered) {
                    if (active(entry)) {
                        activeContributions.add(toContribution(entry));
                    }
                }
            }
            ArrayList<MechanicWrapperBinding> activeWrappers = new ArrayList<>();
            List<WrapperEntry> registeredWrappers = WRAPPERS.get(point);
            if (registeredWrappers != null) {
                for (WrapperEntry wrapper : registeredWrappers) {
                    if (active(wrapper)) {
                        activeWrappers.add(toWrapper(wrapper));
                    }
                }
            }
            MechanicCompiler.CompiledPoint compiled = MechanicCompiler.compile(point, activeContributions,
                    activeWrappers, ExtensionRegistry::isActive);
            CompiledPoint built = new CompiledPoint(mv, cv, ev, compiled);
            COMPILED.put(point, built);
            compiledCount++;
            compiledBuildNanos += Math.max(0L, System.nanoTime() - start);
            for (MechanicConflictDetail detail : compiled.conflicts()) {
                recordDiagnostic("MECHANIC_CONFLICT", point, detail.winnerExtensionId().isEmpty()
                        ? detail.firstExtensionId() : detail.winnerExtensionId(),
                        detail.firstExtensionId() + "|" + detail.secondExtensionId() + ":" + detail.reason());
            }
            return built;
        }
    }

    private static MechanicContribution toContribution(MechanicEntry entry) {
        return new MechanicContribution(entry.extensionId(), entry.owner(), entry.hookId(),
                entry.mode() == null ? ExtensionMode.APPEND : entry.mode(), entry.priority(), entry.sequence(),
                !entry.structured(), entry.hook(), entry.fallback(), entry.contributionId(),
                entry.options() == null ? MechanicControlOptions.defaults() : entry.options());
    }

    private static MechanicWrapperBinding toWrapper(WrapperEntry entry) {
        return new MechanicWrapperBinding(entry.extensionId(), entry.owner(), entry.extensionId(), entry.priority(),
                entry.sequence(), entry.wrapper(), entry.contributionId(),
                entry.options() == null ? MechanicControlOptions.defaults() : entry.options());
    }

    private static void appendTrace(List<MechanicTraceStep> steps) {
        if (steps == null || steps.isEmpty()) {
            return;
        }
        synchronized (OverrideRegistry.class) {
            int errors = 0;
            for (MechanicTraceStep step : steps) {
                TRACE_STEPS.addLast(step);
                while (TRACE_STEPS.size() > TRACE_LIMIT) {
                    TRACE_STEPS.removeFirst();
                }
                TRACE.addLast(new MechanicTrace(step.point(), step.targetId(),
                        step.ownerModId().isEmpty() ? step.extensionId() : step.ownerModId(),
                        step.hookId(), step.status().name(), step.detail()));
                while (TRACE.size() > TRACE_LIMIT) {
                    TRACE.removeFirst();
                }
                if (step.error()) {
                    errors++;
                }
            }
            if (errors > 0) {
                hookErrors += errors;
            }
        }
    }

    /** Recent Stage 05 execution trace steps (oldest first, bounded). */
    public static synchronized List<MechanicTraceStep> traceSteps() {
        return List.copyOf(TRACE_STEPS);
    }

    /** Bounded Stage 05 mechanic diagnostics (registration rejections, conflict resolutions, failures). */
    public static synchronized List<MechanicDiagnostic> diagnostics() {
        return List.copyOf(DIAGNOSTICS);
    }

    public static synchronized long compilationCount() {
        return compiledCount;
    }

    public static synchronized long compilationNanos() {
        return compiledBuildNanos;
    }

    /** Deterministic conflict report across all points. */
    public static List<MechanicConflict> conflicts() {
        return conflicts(null);
    }

    /** Deterministic conflict report for one point (all points when {@code point == null}). */
    public static synchronized List<MechanicConflict> conflicts(MechanicPoint point) {
        ArrayList<MechanicConflict> out = new ArrayList<>();
        if (point != null) {
            for (MechanicConflictDetail detail : compiled(point).compiled().conflicts()) {
                out.add(toConflict(detail));
            }
            return out;
        }
        for (MechanicPoint candidate : MECHANICS.keySet()) {
            for (MechanicConflictDetail detail : compiled(candidate).compiled().conflicts()) {
                out.add(toConflict(detail));
            }
        }
        return out;
    }

    private static MechanicConflict toConflict(MechanicConflictDetail detail) {
        return new MechanicConflict(detail.point(), detail.firstExtensionId(), detail.secondExtensionId(),
                detail.winnerExtensionId(), detail.reason());
    }

    /** All registered controls and wrappers for a point with their live lifecycle/controller state. */
    public static synchronized List<MechanicControllerInfo> controllers(MechanicPoint point) {
        if (point == null) {
            return List.of();
        }
        CompiledPoint compiledPoint = compiled(point);
        MechanicCompiler.CompiledPoint cp = compiledPoint.compiled();
        ArrayList<MechanicControllerInfo> out = new ArrayList<>();
        String takeoverWinner = cp.takeoverWinnerExtensionId();
        MechanicContribution topController = null;
        for (MechanicContribution contribution : cp.contributions()) {
            if (contribution.mode() == ExtensionMode.TAKEOVER) {
                topController = contribution;
                break;
            }
        }
        if (topController == null) {
            for (MechanicContribution contribution : cp.contributions()) {
                if (contribution.mode() == ExtensionMode.REPLACE) {
                    topController = contribution;
                    break;
                }
            }
        }
        if (topController == null) {
            for (MechanicContribution contribution : cp.contributions()) {
                if (contribution.mode() != ExtensionMode.FALLBACK) {
                    topController = contribution;
                    break;
                }
            }
        }
        Map<String, MechanicSuppressed> suppressedByExtension = new LinkedHashMap<>();
        for (MechanicSuppressed suppressed : cp.suppressed()) {
            suppressedByExtension.put(suppressed.extensionId() + "#" + suppressed.hookId()
                    + "#" + suppressed.mode().name(), suppressed);
        }
        java.util.HashSet<String> effectiveKeys = new java.util.HashSet<>();
        for (MechanicContribution contribution : cp.contributions()) {
            effectiveKeys.add(contribution.extensionId() + "#" + contribution.hookId() + "#" + contribution.mode().name());
        }
        List<MechanicEntry> entries = MECHANICS.get(point);
        if (entries != null) {
            for (MechanicEntry entry : entries) {
                String key = entry.extensionId() + "#" + entry.hookId() + "#"
                        + (entry.mode() == null ? ExtensionMode.APPEND.name() : entry.mode().name());
                boolean active = active(entry);
                MechanicControlState state;
                String detail = "";
                boolean controller = false;
                if (!active) {
                    state = MechanicControlState.DISABLED;
                    detail = ContributionRegistry.isTracked(entry.contributionId())
                            ? "contribution_inactive" : "extension_inactive";
                } else if (suppressedByExtension.containsKey(key)) {
                    MechanicSuppressed suppressed = suppressedByExtension.get(key);
                    if (suppressed.reason().startsWith("DEPENDENCY_INACTIVE")) {
                        state = MechanicControlState.DEPENDENCY_INACTIVE;
                    } else {
                        boolean isConflict = suppressed.conflict()
                                && !suppressed.reason().startsWith("EXPLICIT_REPLACE:");
                        state = isConflict ? MechanicControlState.CONFLICT : MechanicControlState.SUPPRESSED;
                    }
                    detail = suppressed.reason();
                } else if (effectiveKeys.contains(key)) {
                    state = MechanicControlState.ACTIVE;
                    if (topController != null && topController.extensionId().equals(entry.extensionId())
                            && topController.hookId().equals(entry.hookId())) {
                        controller = true;
                        detail = topController.mode().id();
                    } else if (entry.mode() == ExtensionMode.FALLBACK) {
                        detail = "fallback_available";
                    } else {
                        detail = "participant";
                    }
                } else {
                    state = MechanicControlState.SUPPRESSED;
                    detail = takeoverWinner.isEmpty() ? "not_effective" : "TAKEOVER_ABSOLUTE:" + takeoverWinner;
                }
                out.add(new MechanicControllerInfo(point, entry.extensionId(), entry.owner(), entry.hookId(),
                        entry.mode(), entry.priority(), entry.sequence(), entry.contributionId(), active,
                        controller, state, detail));
            }
        }
        List<WrapperEntry> wrappers = WRAPPERS.get(point);
        if (wrappers != null) {
            for (WrapperEntry wrapper : wrappers) {
                boolean active = active(wrapper);
                MechanicControlState state;
                String detail;
                String wrapperKey = wrapper.extensionId() + "#" + wrapper.extensionId() + "#"
                        + ExtensionMode.WRAP.name();
                if (!active) {
                    state = MechanicControlState.DISABLED;
                    detail = "wrapper_inactive";
                } else if (suppressedByExtension.containsKey(wrapperKey)) {
                    MechanicSuppressed suppressed = suppressedByExtension.get(wrapperKey);
                    if (suppressed.reason().startsWith("DEPENDENCY_INACTIVE")) {
                        state = MechanicControlState.DEPENDENCY_INACTIVE;
                    } else {
                        state = suppressed.conflict() ? MechanicControlState.CONFLICT
                                : MechanicControlState.SUPPRESSED;
                    }
                    detail = suppressed.reason();
                } else if (!takeoverWinner.isEmpty()) {
                    state = MechanicControlState.SUPPRESSED;
                    detail = "TAKEOVER_ABSOLUTE:" + takeoverWinner;
                } else {
                    state = MechanicControlState.ACTIVE;
                    detail = "wrapper";
                }
                out.add(new MechanicControllerInfo(point, wrapper.extensionId(), wrapper.owner(),
                        wrapper.extensionId(), ExtensionMode.WRAP, wrapper.priority(), wrapper.sequence(),
                        wrapper.contributionId(), active, false, state, detail));
            }
        }
        return List.copyOf(out);
    }

    /** The current effective controller (winner TAKEOVER, else first active REPLACE, else top active participant). */
    public static synchronized java.util.Optional<MechanicControllerInfo> controller(MechanicPoint point) {
        for (MechanicControllerInfo info : controllers(point)) {
            if (info.controller()) {
                return java.util.Optional.of(info);
            }
        }
        return java.util.Optional.empty();
    }


    public static synchronized List<MechanicEntry> entries(MechanicPoint point) {
        List<MechanicEntry> list = MECHANICS.get(point);
        return list == null ? List.of() : List.copyOf(list);
    }

    public static synchronized int hookErrorCount() {
        return hookErrors;
    }

    public static synchronized String summary() {
        int textureCount = TEXTURES.values().stream()
                .mapToInt(byKey -> byKey.values().stream().mapToInt(List::size).sum()).sum();
        int descriptionCount = DESCRIPTIONS.values().stream().mapToInt(List::size).sum();
        int mechanicCount = MECHANICS.values().stream().mapToInt(List::size).sum();
        int wrapperCount = WRAPPERS.values().stream().mapToInt(List::size).sum();
        return "texture_overrides=" + textureCount + ", description_overrides=" + descriptionCount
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
        public boolean texture(ExtensionDescriptor descriptor, TextureTarget target, String targetKey,
                String replacementKey, int priority) {
            if (descriptor == null || target == null || targetKey == null || targetKey.isBlank()
                    || replacementKey == null || replacementKey.isBlank()) {
                return false;
            }
            if (!ExtensionRegistry.isRegistered(descriptor.extensionId())
                    && !ExtensionRegistry.register(descriptor)) {
                return false;
            }
            return registerStructuredTexture(descriptor, EXTERNAL_ORDER, target, targetKey.trim(),
                    replacementKey.trim(), priority);
        }

        @Override
        public boolean description(ExtensionDescriptor descriptor, String translationKey, String text,
                int priority) {
            if (descriptor == null || translationKey == null || translationKey.isBlank() || text == null) {
                return false;
            }
            if (!ExtensionRegistry.isRegistered(descriptor.extensionId())
                    && !ExtensionRegistry.register(descriptor)) {
                return false;
            }
            return registerStructuredDescription(descriptor, EXTERNAL_ORDER, translationKey.trim(), text,
                    priority);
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
            return control(descriptor, point, mode, MechanicControlOptions.defaults(), hook, fallback);
        }

        @Override
        public boolean control(ExtensionDescriptor descriptor, MechanicPoint point, ExtensionMode mode,
                MechanicControlOptions options, MechanicHook hook, MechanicHook fallback) {
            if (descriptor == null || point == null || mode == null) {
                return false;
            }
            if (!ExtensionRegistry.isRegistered(descriptor.extensionId())
                    && !ExtensionRegistry.register(descriptor)) {
                return false;
            }
            boolean ok = registerControl(descriptor, EXTERNAL_ORDER, point, mode, options, hook, fallback);
            if (ok) {
                ExtensionRegistry.markActive(descriptor.extensionId());
            }
            return ok;
        }

        @Override
        public boolean wrap(ExtensionDescriptor descriptor, MechanicPoint point, MechanicWrapper wrapper) {
            return wrap(descriptor, point, MechanicControlOptions.defaults(), wrapper);
        }

        @Override
        public boolean wrap(ExtensionDescriptor descriptor, MechanicPoint point, MechanicControlOptions options,
                MechanicWrapper wrapper) {
            if (descriptor == null || point == null || wrapper == null) {
                return false;
            }
            if (!ExtensionRegistry.isRegistered(descriptor.extensionId())
                    && !ExtensionRegistry.register(descriptor)) {
                return false;
            }
            boolean ok = registerWrapper(descriptor, EXTERNAL_ORDER, point, options, wrapper);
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
