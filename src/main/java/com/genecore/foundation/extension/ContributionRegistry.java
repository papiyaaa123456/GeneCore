package com.genecore.foundation.extension;

import com.genecore.api.Diagnostic;
import com.genecore.api.ExtensionDescriptor;
import com.genecore.api.ExtensionReplacementPolicy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Stage 04: unified ledger for every lifecycle-managed addon contribution.
 *
 * <p>The ledger answers who contributed which resource, for which target system, with which
 * priority and replacement policy, and whether that contribution is currently active. Resource
 * registries keep their own typed entries and bind them to the ledger with the returned
 * {@code contributionId}; lookups consult {@link #isActive(String)} instead of permanently
 * deleting definitions. Disabling an extension or a single contribution therefore filters
 * resolution immediately, enabling restores it, and uninstall purges both the ledger row and the
 * physical registry entries through cleanup hooks.</p>
 *
 * <p>Reads used on hot paths ({@link #isActive(String)}) are lock-free; mutations are synchronized
 * on this class and invoke cleanup hooks / change listeners outside the monitor to avoid lock-order
 * deadlocks with {@link ExtensionRegistry}.</p>
 */
public final class ContributionRegistry {
    private static final int DIAGNOSTIC_LIMIT = 512;
    private static final Map<String, Entry> CONTRIBUTIONS = new ConcurrentHashMap<>();
    private static final List<Consumer<String>> CLEANUP_HOOKS = new CopyOnWriteArrayList<>();
    private static final List<Consumer<String>> CONTRIBUTION_CLEANUP_HOOKS = new CopyOnWriteArrayList<>();
    private static final List<Runnable> CHANGE_LISTENERS = new CopyOnWriteArrayList<>();
    private static final List<Diagnostic> DIAGNOSTICS = new CopyOnWriteArrayList<>();
    private static final Set<String> PURGING_EXTENSIONS = ConcurrentHashMap.newKeySet();
    private static final AtomicLong VERSION = new AtomicLong(1L);
    private static long sequence = 0L;

    private ContributionRegistry() {
    }

    /** Public immutable view of one recorded contribution. */
    public record Contribution(
            String contributionId,
            String ownerModId,
            String extensionId,
            String targetSystem,
            String contributionType,
            String targetId,
            int priority,
            long registrationSequence,
            boolean enabledState,
            ExtensionReplacementPolicy replacementPolicy,
            boolean manuallyDisabled,
            String detail) {
    }

    /** Diagnostic view of two active contributions competing at the same priority. */
    public record ContributionConflict(
            String targetSystem,
            String contributionType,
            String targetId,
            String firstContributionId,
            String secondContributionId,
            int priority,
            String reason) {
    }

    private static final class Entry {
        private final String contributionId;
        private final String ownerModId;
        private final String extensionId;
        private final String targetSystem;
        private final String contributionType;
        private final String targetId;
        private final int priority;
        private final long registrationSequence;
        private final ExtensionReplacementPolicy replacementPolicy;
        private volatile boolean manualEnabled = true;
        private volatile boolean removed;
        private volatile String detail = "";

        private Entry(String contributionId, String ownerModId, String extensionId, String targetSystem,
                String contributionType, String targetId, int priority, long registrationSequence,
                ExtensionReplacementPolicy replacementPolicy) {
            this.contributionId = contributionId;
            this.ownerModId = ownerModId == null ? "" : ownerModId;
            this.extensionId = extensionId == null ? "" : extensionId;
            this.targetSystem = targetSystem == null ? "" : targetSystem;
            this.contributionType = contributionType == null ? "" : contributionType;
            this.targetId = targetId == null ? "" : targetId;
            this.priority = priority;
            this.registrationSequence = registrationSequence;
            this.replacementPolicy = replacementPolicy == null
                    ? ExtensionReplacementPolicy.ALLOW : replacementPolicy;
        }

        private Contribution view() {
            boolean extensionActive = extensionId.isEmpty() || ExtensionRegistry.isActive(extensionId);
            boolean active = !removed && manualEnabled && extensionActive;
            String stateDetail = detail;
            if (stateDetail.isEmpty()) {
                if (removed) {
                    stateDetail = "uninstalled";
                } else if (!manualEnabled) {
                    stateDetail = "contribution disabled";
                } else if (!extensionActive) {
                    stateDetail = "owner extension not active";
                }
            }
            return new Contribution(contributionId, ownerModId, extensionId, targetSystem,
                    contributionType, targetId, priority, registrationSequence, active,
                    replacementPolicy, !manualEnabled, stateDetail);
        }
    }

    public static long version() {
        return VERSION.get();
    }

    private static void bump() {
        VERSION.incrementAndGet();
    }

    private static void diagnostic(String level, String code, String source, String message) {
        String severity = level == null ? "INFO" : level.toUpperCase(Locale.ROOT);
        String src = source == null ? "" : source;
        String msg = message == null ? "" : message;
        DIAGNOSTICS.add("ERROR".equals(severity) ? Diagnostic.error(code, src, msg)
                : "WARN".equals(severity) ? Diagnostic.warn(code, src, msg)
                        : Diagnostic.info(code, src, msg));
        while (DIAGNOSTICS.size() > DIAGNOSTIC_LIMIT) {
            DIAGNOSTICS.remove(0);
        }
    }

    /** Registers a contribution owned by a validated extension descriptor. */
    public static String register(ExtensionDescriptor descriptor, String targetSystem,
            String contributionType, String targetId, int priority) {
        if (descriptor == null) {
            return "";
        }
        return register(descriptor.extensionId(), descriptor.ownerModId(), targetSystem,
                contributionType, targetId, priority, descriptor.replacementPolicy());
    }

    /**
     * Registers one contribution row and returns its unique contribution id. The extension must be
     * registered; otherwise the row is recorded disabled with an explicit diagnostic so callers can
     * see why the resource was not activated instead of silently dropping it.
     */
    public static String register(String extensionId, String ownerModId, String targetSystem,
            String contributionType, String targetId, int priority, ExtensionReplacementPolicy policy) {
        String ext = extensionId == null ? "" : extensionId.trim();
        if (ext.isEmpty()) {
            diagnostic("ERROR", "CONTRIBUTION_OWNER_MISSING", ownerModId,
                    "contribution rejected: missing extension id for " + targetSystem + "/" + contributionType
                            + " target " + targetId);
            return "";
        }
        synchronized (ContributionRegistry.class) {
            if (PURGING_EXTENSIONS.contains(ext)) {
                diagnostic("WARN", "CONTRIBUTION_OWNER_PURGING", ownerModId,
                        "contribution rejected while extension is being purged: " + ext);
                return "";
            }
            if (!ExtensionRegistry.isRegistered(ext)) {
                diagnostic("ERROR", "CONTRIBUTION_OWNER_UNREGISTERED", ownerModId,
                        "contribution rejected: owner extension " + ext + " is not registered");
                return "";
            }
            long seq = ++sequence;
            String id = ext + "/" + (targetSystem == null ? "" : targetSystem) + "/"
                    + (contributionType == null ? "" : contributionType) + "/"
                    + (targetId == null ? "" : targetId) + "#" + seq;
            Entry entry = new Entry(id, ownerModId, ext, targetSystem, contributionType, targetId,
                    priority, seq, policy);
            CONTRIBUTIONS.put(id, entry);
            bump();
            return id;
        }
    }

    /** Explicit-id registration used by diagnostics/tests to exercise duplicate/conflict handling. */
    public static synchronized boolean registerExplicit(String contributionId, String extensionId,
            String ownerModId, String targetSystem, String contributionType, String targetId,
            int priority, ExtensionReplacementPolicy policy) {
        if (contributionId == null || contributionId.isBlank()) {
            return false;
        }
        String ext = extensionId == null ? "" : extensionId;
        if (PURGING_EXTENSIONS.contains(ext)) {
            diagnostic("WARN", "CONTRIBUTION_OWNER_PURGING", ownerModId,
                    "contribution rejected while extension is being purged: " + ext);
            return false;
        }
        Entry existing = CONTRIBUTIONS.get(contributionId);
        if (existing != null && !existing.removed) {
            diagnostic("ERROR", "CONTRIBUTION_DUPLICATE", ownerModId,
                    "duplicate contribution id " + contributionId + " already owned by " + existing.extensionId);
            return false;
        }
        long seq = ++sequence;
        Entry entry = new Entry(contributionId, ownerModId, extensionId, targetSystem,
                contributionType, targetId, priority, seq, policy);
        CONTRIBUTIONS.put(contributionId, entry);
        bump();
        return true;
    }

    /**
     * Hot-path lock-free check: a null/blank id means an untracked legacy entry and is treated as
     * active; a non-blank unknown id (for example after uninstall) is inactive.
     */
    public static boolean isActive(String contributionId) {
        if (contributionId == null || contributionId.isEmpty()) {
            return true;
        }
        Entry entry = CONTRIBUTIONS.get(contributionId);
        if (entry == null || entry.removed || !entry.manualEnabled) {
            return false;
        }
        return entry.extensionId.isEmpty() || ExtensionRegistry.isActive(entry.extensionId);
    }

    public static boolean isTracked(String contributionId) {
        return contributionId != null && !contributionId.isEmpty() && CONTRIBUTIONS.containsKey(contributionId);
    }

    public static Contribution get(String contributionId) {
        if (contributionId == null) {
            return null;
        }
        Entry entry = CONTRIBUTIONS.get(contributionId);
        return entry == null || entry.removed ? null : entry.view();
    }

    public static List<Contribution> all() {
        ArrayList<Contribution> result = new ArrayList<>();
        for (Entry entry : CONTRIBUTIONS.values()) {
            if (!entry.removed) {
                result.add(entry.view());
            }
        }
        result.sort(Comparator.comparingLong(Contribution::registrationSequence));
        return Collections.unmodifiableList(result);
    }

    public static List<Contribution> byExtension(String extensionId) {
        ArrayList<Contribution> result = new ArrayList<>();
        for (Entry entry : CONTRIBUTIONS.values()) {
            if (!entry.removed && entry.extensionId.equals(extensionId)) {
                result.add(entry.view());
            }
        }
        result.sort(Comparator.comparingLong(Contribution::registrationSequence));
        return Collections.unmodifiableList(result);
    }

    public static List<Contribution> byOwner(String ownerModId) {
        ArrayList<Contribution> result = new ArrayList<>();
        for (Entry entry : CONTRIBUTIONS.values()) {
            if (!entry.removed && entry.ownerModId.equals(ownerModId)) {
                result.add(entry.view());
            }
        }
        result.sort(Comparator.comparingLong(Contribution::registrationSequence));
        return Collections.unmodifiableList(result);
    }

    public static List<Contribution> byTargetSystem(String targetSystem) {
        ArrayList<Contribution> result = new ArrayList<>();
        for (Entry entry : CONTRIBUTIONS.values()) {
            if (!entry.removed && entry.targetSystem.equals(targetSystem)) {
                result.add(entry.view());
            }
        }
        result.sort(Comparator.comparingLong(Contribution::registrationSequence));
        return Collections.unmodifiableList(result);
    }

    public static List<Contribution> byTarget(String targetSystem, String contributionType, String targetId) {
        ArrayList<Contribution> result = new ArrayList<>();
        for (Entry entry : CONTRIBUTIONS.values()) {
            if (!entry.removed && entry.targetSystem.equals(targetSystem)
                    && entry.contributionType.equals(contributionType)
                    && entry.targetId.equals(targetId)) {
                result.add(entry.view());
            }
        }
        result.sort(Comparator.comparingInt(Contribution::priority).reversed()
                .thenComparing(Contribution::extensionId)
                .thenComparingLong(Contribution::registrationSequence));
        return Collections.unmodifiableList(result);
    }

    /** Manual contribution toggle; an inactive owning extension still keeps it inactive. */
    public static boolean setEnabled(String contributionId, boolean enabled) {
        Entry entry;
        synchronized (ContributionRegistry.class) {
            entry = contributionId == null ? null : CONTRIBUTIONS.get(contributionId);
            if (entry == null || entry.removed) {
                return false;
            }
            entry.manualEnabled = enabled;
            entry.detail = enabled ? "" : "disabled by contribution toggle";
            bump();
        }
        diagnostic("INFO", enabled ? "CONTRIBUTION_ENABLED" : "CONTRIBUTION_DISABLED",
                entry.ownerModId, contributionId);
        notifyChangeListeners();
        return true;
    }

    public static boolean uninstallContribution(String contributionId) {
        Entry removed;
        synchronized (ContributionRegistry.class) {
            removed = contributionId == null ? null : CONTRIBUTIONS.remove(contributionId);
            if (removed == null) {
                return false;
            }
            removed.removed = true;
            bump();
        }
        runContributionCleanup(contributionId);
        diagnostic("INFO", "CONTRIBUTION_UNINSTALLED", removed.ownerModId, contributionId);
        notifyChangeListeners();
        return true;
    }

    /**
     * Removes every contribution row of an extension and runs physical registry cleanup hooks.
     * While purge is running the extension is tombstoned so concurrent registrations cannot leave
     * residual rows behind; the tombstone is cleared after all cleanup hooks finish.
     */
    public static void purgeExtension(String extensionId) {
        if (extensionId == null || extensionId.isEmpty()) {
            return;
        }
        ArrayList<String> removedIds = new ArrayList<>();
        synchronized (ContributionRegistry.class) {
            PURGING_EXTENSIONS.add(extensionId);
            for (Map.Entry<String, Entry> mapEntry : CONTRIBUTIONS.entrySet()) {
                if (mapEntry.getValue().extensionId.equals(extensionId)) {
                    Entry entry = CONTRIBUTIONS.remove(mapEntry.getKey());
                    if (entry != null) {
                        entry.removed = true;
                        removedIds.add(mapEntry.getKey());
                    }
                }
            }
            if (!removedIds.isEmpty()) {
                bump();
            }
        }
        try {
            for (Consumer<String> hook : CLEANUP_HOOKS) {
                try {
                    hook.accept(extensionId);
                } catch (RuntimeException ex) {
                    diagnostic("ERROR", "CONTRIBUTION_CLEANUP_FAILED", extensionId,
                            "cleanup hook failed: " + ex.getClass().getSimpleName() + ": " + ex.getMessage());
                }
            }
            for (String contributionId : removedIds) {
                runContributionCleanup(contributionId);
            }
        } finally {
            synchronized (ContributionRegistry.class) {
                PURGING_EXTENSIONS.remove(extensionId);
            }
        }
        if (!removedIds.isEmpty()) {
            diagnostic("INFO", "CONTRIBUTION_PURGED", extensionId,
                    "purged " + removedIds.size() + " contribution(s)");
        }
        notifyChangeListeners();
    }

    /** Lock-held probe used by lifecycle cleanup: true when the extension still owns any ledger row. */
    static boolean hasExtensionRows(String extensionId) {
        for (Entry entry : CONTRIBUTIONS.values()) {
            if (!entry.removed && entry.extensionId.equals(extensionId)) {
                return true;
            }
        }
        return false;
    }

    private static void runContributionCleanup(String contributionId) {
        for (Consumer<String> hook : CONTRIBUTION_CLEANUP_HOOKS) {
            try {
                hook.accept(contributionId);
            } catch (RuntimeException ex) {
                diagnostic("ERROR", "CONTRIBUTION_CLEANUP_FAILED", "contribution",
                        "contribution cleanup hook failed for " + contributionId + ": "
                                + ex.getClass().getSimpleName() + ": " + ex.getMessage());
            }
        }
    }

    public static synchronized void registerCleanupHook(Consumer<String> hook) {
        if (hook != null && !CLEANUP_HOOKS.contains(hook)) {
            CLEANUP_HOOKS.add(hook);
        }
    }

    public static synchronized void registerContributionCleanupHook(Consumer<String> hook) {
        if (hook != null && !CONTRIBUTION_CLEANUP_HOOKS.contains(hook)) {
            CONTRIBUTION_CLEANUP_HOOKS.add(hook);
        }
    }

    public static synchronized void registerChangeListener(Runnable listener) {
        if (listener != null && !CHANGE_LISTENERS.contains(listener)) {
            CHANGE_LISTENERS.add(listener);
        }
    }

    /** Called after extension state transitions; bumps ledger version and notifies registries. */
    public static void notifyLifecycleChanged() {
        bump();
        notifyChangeListeners();
    }

    private static void notifyChangeListeners() {
        for (Runnable listener : CHANGE_LISTENERS) {
            try {
                listener.run();
            } catch (RuntimeException ex) {
                diagnostic("ERROR", "CONTRIBUTION_LISTENER_FAILED", "contribution",
                        ex.getClass().getSimpleName() + ": " + ex.getMessage());
            }
        }
    }

    /** Equal-priority competing active contributions for the same target (diagnostic only). */
    public static List<ContributionConflict> conflicts() {
        Map<String, List<Contribution>> groups = new LinkedHashMap<>();
        for (Contribution c : all()) {
            if (!c.enabledState() || c.replacementPolicy() == ExtensionReplacementPolicy.ADDITIVE_ONLY) {
                continue;
            }
            String key = c.targetSystem() + "\u0000" + c.contributionType() + "\u0000" + c.targetId();
            groups.computeIfAbsent(key, ignored -> new ArrayList<>()).add(c);
        }
        ArrayList<ContributionConflict> conflicts = new ArrayList<>();
        for (List<Contribution> group : groups.values()) {
            if (group.size() < 2) {
                continue;
            }
            group.sort(Comparator.comparingInt(Contribution::priority).reversed()
                    .thenComparing(Contribution::extensionId)
                    .thenComparing(Contribution::contributionId));
            for (int i = 0; i < group.size(); i++) {
                for (int j = i + 1; j < group.size(); j++) {
                    Contribution a = group.get(i);
                    Contribution b = group.get(j);
                    if (a.priority() != b.priority() || a.extensionId().equals(b.extensionId())) {
                        continue;
                    }
                    conflicts.add(new ContributionConflict(a.targetSystem(), a.contributionType(),
                            a.targetId(), a.contributionId(), b.contributionId(), a.priority(),
                            "EQUAL_PRIORITY_CONTRIBUTION"));
                }
            }
        }
        return Collections.unmodifiableList(conflicts);
    }

    public static List<Diagnostic> diagnostics() {
        return Collections.unmodifiableList(new ArrayList<>(DIAGNOSTICS));
    }

    public static synchronized void reset() {
        CONTRIBUTIONS.clear();
        DIAGNOSTICS.clear();
        PURGING_EXTENSIONS.clear();
        bump();
        sequence = 0L;
    }

    public static synchronized Snapshot snapshotState() {
        LinkedHashMap<String, Entry> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Entry> e : CONTRIBUTIONS.entrySet()) {
            Entry old = e.getValue();
            Entry clone = new Entry(old.contributionId, old.ownerModId, old.extensionId,
                    old.targetSystem, old.contributionType, old.targetId, old.priority,
                    old.registrationSequence, old.replacementPolicy);
            clone.manualEnabled = old.manualEnabled;
            clone.removed = old.removed;
            clone.detail = old.detail;
            copy.put(e.getKey(), clone);
        }
        return new Snapshot(copy, new ArrayList<>(DIAGNOSTICS), VERSION.get(), sequence);
    }

    public static synchronized void restoreState(Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        CONTRIBUTIONS.clear();
        CONTRIBUTIONS.putAll(snapshot.entries);
        DIAGNOSTICS.clear();
        DIAGNOSTICS.addAll(snapshot.diagnostics);
        VERSION.set(snapshot.version);
        sequence = snapshot.sequence;
    }

    public static final class Snapshot {
        private final Map<String, Entry> entries;
        private final List<Diagnostic> diagnostics;
        private final long version;
        private final long sequence;

        private Snapshot(Map<String, Entry> entries, List<Diagnostic> diagnostics, long version,
                long sequence) {
            this.entries = entries;
            this.diagnostics = diagnostics;
            this.version = version;
            this.sequence = sequence;
        }
    }
}
