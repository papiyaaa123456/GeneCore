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
import com.genecore.foundation.extension.ContributionRegistry;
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
    private static final Map<TextureTarget, Map<String, List<TextureEntry>>> TEXTURES = new EnumMap<>(TextureTarget.class);
    private static final Map<String, List<DescriptionEntry>> DESCRIPTIONS = new HashMap<>();
    private static final Map<MechanicPoint, List<MechanicEntry>> MECHANICS = new EnumMap<>(MechanicPoint.class);
    private static final Map<MechanicPoint, List<WrapperEntry>> WRAPPERS = new EnumMap<>(MechanicPoint.class);
    private static final java.util.ArrayDeque<MechanicTrace> TRACE = new java.util.ArrayDeque<>();
    private static final int TRACE_LIMIT = 256;
    private static int hookErrors;
    private static long mechanicVersion = 1L;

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
            MechanicHook fallback, boolean structured, String contributionId) {
        public MechanicEntry(String owner, int order, long sequence, String hookId, int priority,
                boolean replacesDefault, MechanicHook hook, String extensionId, ExtensionMode mode,
                MechanicHook fallback, boolean structured) {
            this(owner, order, sequence, hookId, priority, replacesDefault, hook, extensionId, mode,
                    fallback, structured, "");
        }
    }

    public record WrapperEntry(String owner, int order, long sequence, String extensionId, int priority,
            MechanicWrapper wrapper, String contributionId) {
        public WrapperEntry(String owner, int order, long sequence, String extensionId, int priority,
                MechanicWrapper wrapper) {
            this(owner, order, sequence, extensionId, priority, wrapper, "");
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
        removeTrackedTextureContributions(descriptor.extensionId(), target, targetKey);
        String contributionId = ContributionRegistry.register(descriptor, "texture",
                "texture_override", target.name() + ":" + targetKey, priority);
        if (contributionId.isEmpty()) {
            return false;
        }
        registerTrackedTexture(descriptor.ownerModId(), order, target, targetKey, replacement,
                priority, descriptor.extensionId(), contributionId);
        return true;
    }

    private static void removeTrackedTextureContributions(String extensionId, TextureTarget target,
            String targetKey) {
        Map<String, List<TextureEntry>> byKey = TEXTURES.get(target);
        List<TextureEntry> entries = byKey == null ? null : byKey.get(targetKey);
        if (entries == null) {
            return;
        }
        ArrayList<String> stale = new ArrayList<>();
        entries.removeIf(existing -> {
            if (existing.extensionId().equals(extensionId)) {
                if (!existing.contributionId().isEmpty()) {
                    stale.add(existing.contributionId());
                }
                return true;
            }
            return false;
        });
        for (String contributionId : stale) {
            ContributionRegistry.uninstallContribution(contributionId);
        }
        if (entries.isEmpty()) {
            byKey.remove(targetKey);
        }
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
        List<DescriptionEntry> entries = DESCRIPTIONS.get(translationKey);
        if (entries != null) {
            ArrayList<String> stale = new ArrayList<>();
            entries.removeIf(existing -> {
                if (existing.extensionId().equals(descriptor.extensionId())) {
                    if (!existing.contributionId().isEmpty()) {
                        stale.add(existing.contributionId());
                    }
                    return true;
                }
                return false;
            });
            for (String contributionId : stale) {
                ContributionRegistry.uninstallContribution(contributionId);
            }
            if (entries.isEmpty()) {
                DESCRIPTIONS.remove(translationKey);
            }
        }
        String contributionId = ContributionRegistry.register(descriptor, "description",
                "description_override", translationKey, priority);
        if (contributionId.isEmpty()) {
            return false;
        }
        registerTrackedDescription(descriptor.ownerModId(), order, translationKey, text,
                priority, descriptor.extensionId(), contributionId);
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
        List<MechanicEntry> list = MECHANICS.computeIfAbsent(point, ignored -> new ArrayList<>());
        ArrayList<String> stale = new ArrayList<>();
        list.removeIf(existing -> {
            if (existing.structured() && existing.extensionId().equals(descriptor.extensionId())) {
                if (!existing.contributionId().isEmpty()) {
                    stale.add(existing.contributionId());
                }
                return true;
            }
            return false;
        });
        for (String staleId : stale) {
            ContributionRegistry.uninstallContribution(staleId);
        }
        String contributionId = ContributionRegistry.register(descriptor, "mechanic", "mechanic_control",
                point.id(), descriptor.priority());
        if (contributionId.isEmpty()) {
            return false;
        }
        MechanicEntry entry = new MechanicEntry(descriptor.ownerModId(), order, SEQUENCE.incrementAndGet(),
                descriptor.extensionId(), descriptor.priority(), mode == ExtensionMode.REPLACE
                        || mode == ExtensionMode.TAKEOVER, effectiveHook, descriptor.extensionId(), mode,
                fallback, true, contributionId);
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
        List<WrapperEntry> list = WRAPPERS.computeIfAbsent(point, ignored -> new ArrayList<>());
        ArrayList<String> stale = new ArrayList<>();
        list.removeIf(existing -> {
            if (existing.extensionId().equals(descriptor.extensionId())) {
                if (!existing.contributionId().isEmpty()) {
                    stale.add(existing.contributionId());
                }
                return true;
            }
            return false;
        });
        for (String staleId : stale) {
            ContributionRegistry.uninstallContribution(staleId);
        }
        String contributionId = ContributionRegistry.register(descriptor, "mechanic", "mechanic_wrapper",
                point.id(), descriptor.priority());
        if (contributionId.isEmpty()) {
            return false;
        }
        WrapperEntry entry = new WrapperEntry(descriptor.ownerModId(), order, SEQUENCE.incrementAndGet(),
                descriptor.extensionId(), descriptor.priority(), wrapper, contributionId);
        list.add(entry);
        list.sort(WRAPPER_COMPARATOR);
        touchMechanics();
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
        private final Map<TextureTarget, Map<String, List<TextureEntry>>> textures;
        private final Map<String, List<DescriptionEntry>> descriptions;
        private final Map<MechanicPoint, List<MechanicEntry>> mechanics;
        private final Map<MechanicPoint, List<WrapperEntry>> wrappers;
        private final List<MechanicTrace> trace;
        private final int hookErrors;
        private final long mechanicVersion;
        private final long sequence;
        private final long externalOrderSequence;

        private Snapshot(Map<TextureTarget, Map<String, List<TextureEntry>>> textures,
                Map<String, List<DescriptionEntry>> descriptions, Map<MechanicPoint, List<MechanicEntry>> mechanics,
                Map<MechanicPoint, List<WrapperEntry>> wrappers, List<MechanicTrace> trace, int hookErrors,
                long mechanicVersion, long sequence, long externalOrderSequence) {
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
                if (!a.structured() || a.mode() == null || !active(a)) {
                    continue;
                }
                boolean aTerminal = a.mode() == ExtensionMode.REPLACE || a.mode() == ExtensionMode.TAKEOVER
                        || a.mode() == ExtensionMode.CANCEL || a.mode() == ExtensionMode.DISABLE;
                if (!aTerminal) {
                    continue;
                }
                for (int j = i + 1; j < list.size(); j++) {
                    MechanicEntry b = list.get(j);
                    if (!b.structured() || b.mode() == null || !active(b)) {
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
