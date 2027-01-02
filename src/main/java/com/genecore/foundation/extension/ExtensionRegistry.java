package com.genecore.foundation.extension;

import com.genecore.api.Diagnostic;
import com.genecore.api.ExtensionDependency;
import com.genecore.api.ExtensionDescriptor;
import com.genecore.api.ExtensionState;
import com.genecore.api.ExtensionStatus;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Stage 03/04 lifecycle and source-tracking registry for every declared extension.
 *
 * <p>Stage 04 adds a real dependency lifecycle: registration rejects dependency cycles and missing
 * or incompatible mandatory dependencies; disabling an extension either rejects with the dependent
 * list ({@link DependencyPolicy#REJECT}) or disables transitive mandatory dependents first
 * ({@link DependencyPolicy#CASCADE}); re-enabling restores mandatory dependencies and
 * cascade-disabled dependents in topological order; uninstall is strict by default and offers an
 * explicit cascade variant. Every transition that changes active state bumps the registry version,
 * notifies {@link ContributionRegistry} (so resource registries recalculate effective snapshots)
 * and records a diagnostic code.</p>
 */
public final class ExtensionRegistry {
    private static final int DIAGNOSTIC_LIMIT = 512;
    private static final Map<String, Entry> ENTRIES = new LinkedHashMap<>();
    private static final List<Diagnostic> DIAGNOSTICS = new ArrayList<>();
    private static final List<BiConsumer<String, String>> UNINSTALL_LISTENERS = new CopyOnWriteArrayList<>();
    private static long version = 1L;
    private static long sequence = 0L;

    private ExtensionRegistry() {
    }

    /** Policy for disabling/uninstalling an extension that still has mandatory dependents. */
    public enum DependencyPolicy {
        /** Refuse the operation and return the dependent extension list. */
        REJECT,
        /** Disable/uninstall transitive dependents first, then the target. */
        CASCADE
    }

    /** Diagnostic result of a dependency-aware enable/disable operation. */
    public record DependencyChangeResult(boolean success, String code, String message, List<String> affected) {
        public DependencyChangeResult {
            code = code == null ? "" : code;
            message = message == null ? "" : message;
            affected = List.copyOf(affected == null ? List.of() : affected);
        }
    }

    private static final class Entry {
        private ExtensionDescriptor descriptor;
        private ExtensionState state;
        private String detail;
        private final long sequence;
        private boolean cascadeDisabled;

        private Entry(ExtensionDescriptor descriptor, ExtensionState state, String detail, long sequence) {
            this.descriptor = descriptor;
            this.state = state;
            this.detail = detail == null ? "" : detail;
            this.sequence = sequence;
        }

        private Entry copy() {
            Entry copy = new Entry(descriptor, state, detail, sequence);
            copy.cascadeDisabled = cascadeDisabled;
            return copy;
        }
    }

    private static final class Transition {
        private final boolean changed;
        private final List<String> purged;
        private final List<String> committed;

        private Transition(boolean changed, List<String> purged, List<String> committed) {
            this.changed = changed;
            this.purged = purged == null ? List.of() : purged;
            this.committed = committed == null ? List.of() : committed;
        }
    }

    public static synchronized long version() {
        return version;
    }

    private static void bump() {
        version++;
    }

    private static void diagnostic(String level, String code, String source, String message) {
        String severity = level == null ? "INFO" : level.toUpperCase(java.util.Locale.ROOT);
        DIAGNOSTICS.add("ERROR".equals(severity)
                ? Diagnostic.error(code, source == null ? "" : source, message == null ? "" : message)
                : "WARN".equals(severity)
                        ? Diagnostic.warn(code, source == null ? "" : source, message == null ? "" : message)
                        : Diagnostic.info(code, source == null ? "" : source, message == null ? "" : message));
        while (DIAGNOSTICS.size() > DIAGNOSTIC_LIMIT) {
            DIAGNOSTICS.remove(0);
        }
    }

    private static String source(ExtensionDescriptor descriptor) {
        return descriptor == null ? "extension" : descriptor.ownerModId().isEmpty()
                ? descriptor.extensionId() : descriptor.ownerModId();
    }

    private static boolean validBasic(ExtensionDescriptor descriptor) {
        if (descriptor == null) {
            return false;
        }
        String id = descriptor.extensionId();
        int colon = id.indexOf(':');
        if (colon <= 0 || colon >= id.length() - 1 || descriptor.ownerModId().isEmpty()) {
            return false;
        }
        return descriptor.lifecycle() != ExtensionState.FAILED
                && descriptor.lifecycle() != ExtensionState.SHUTTING_DOWN;
    }

    private static String failureCode(ExtensionDescriptor descriptor, Map<String, Entry> known) {
        if (!validBasic(descriptor)) {
            return "INVALID_EXTENSION_DESCRIPTOR";
        }
        if (known.containsKey(descriptor.extensionId())) {
            return "EXTENSION_ALREADY_REGISTERED";
        }
        if (!descriptor.compatibleWith(com.genecore.api.GeneCoreApi.API_VERSION.toString())) {
            return "EXTENSION_INCOMPATIBLE";
        }
        for (String conflict : descriptor.conflicts()) {
            if (conflict.equals(descriptor.extensionId()) || known.containsKey(conflict)) {
                return "EXTENSION_CONFLICT";
            }
        }
        for (Entry entry : known.values()) {
            if (entry.state == ExtensionState.FAILED || entry.state == ExtensionState.SHUTTING_DOWN) {
                continue;
            }
            if (entry.descriptor.conflicts().contains(descriptor.extensionId())) {
                return "EXTENSION_CONFLICT";
            }
        }
        if (hasDependencyCycle(descriptor, known)) {
            return "EXTENSION_DEPENDENCY_CYCLE";
        }
        for (ExtensionDependency dependency : descriptor.dependencies()) {
            Entry target = known.get(dependency.extensionId());
            if (target == null) {
                if (!dependency.optional()) {
                    return "EXTENSION_DEPENDENCY_MISSING";
                }
                continue;
            }
            if (!dependency.satisfiedBy(target.descriptor.extensionVersion())) {
                return "EXTENSION_DEPENDENCY_VERSION";
            }
            if (target.state != ExtensionState.ACTIVE && !dependency.optional()) {
                return "EXTENSION_DEPENDENCY_INACTIVE";
            }
        }
        return "";
    }

    private static boolean hasDependencyCycle(ExtensionDescriptor start, Map<String, Entry> known) {
        return cycleVisit(start.extensionId(), start, known, new LinkedHashSet<>());
    }

    private static boolean cycleVisit(String currentId, ExtensionDescriptor current, Map<String, Entry> known,
            Set<String> visiting) {
        if (!visiting.add(currentId)) {
            return true;
        }
        boolean found = false;
        for (ExtensionDependency dependency : current.dependencies()) {
            String nextId = dependency.extensionId();
            if (currentId.equals(nextId) || visiting.contains(nextId)) {
                found = true;
                break;
            }
            Entry next = known.get(nextId);
            if (next != null && cycleVisit(nextId, next.descriptor, known, visiting)) {
                found = true;
                break;
            }
        }
        visiting.remove(currentId);
        return found;
    }

    private static boolean hasAnyCycle(Map<String, Entry> entries) {
        for (Entry entry : entries.values()) {
            Set<String> visited = new LinkedHashSet<>();
            Set<String> stack = new LinkedHashSet<>();
            if (cycleDetect(entry.descriptor.extensionId(), entries, visited, stack)) {
                return true;
            }
        }
        return false;
    }

    private static boolean cycleDetect(String id, Map<String, Entry> entries, Set<String> visited,
            Set<String> stack) {
        if (stack.contains(id)) {
            return true;
        }
        if (!visited.add(id)) {
            return false;
        }
        Entry entry = entries.get(id);
        if (entry == null) {
            return false;
        }
        stack.add(id);
        for (ExtensionDependency dependency : entry.descriptor.dependencies()) {
            if (cycleDetect(dependency.extensionId(), entries, visited, stack)) {
                return true;
            }
        }
        stack.remove(id);
        return false;
    }

    private static ExtensionState initialState(ExtensionDescriptor descriptor) {
        if (!descriptor.enabled() || descriptor.lifecycle() == ExtensionState.DISABLED) {
            return ExtensionState.DISABLED;
        }
        return ExtensionState.ACTIVE;
    }

    private static boolean requires(String dependentId, String dependencyId, Map<String, Entry> entries) {
        Entry dependent = entries.get(dependentId);
        if (dependent == null) {
            return false;
        }
        Set<String> seen = new LinkedHashSet<>();
        return requiresVisit(dependencyId, dependent, entries, seen);
    }

    private static boolean requiresVisit(String targetId, Entry current, Map<String, Entry> entries,
            Set<String> seen) {
        for (ExtensionDependency dependency : current.descriptor.dependencies()) {
            if (dependency.optional()) {
                continue;
            }
            String depId = dependency.extensionId();
            if (!seen.add(depId)) {
                continue;
            }
            if (depId.equals(targetId)) {
                return true;
            }
            Entry dep = entries.get(depId);
            if (dep != null && requiresVisit(targetId, dep, entries, seen)) {
                return true;
            }
        }
        return false;
    }

    /** Direct mandatory dependents of {@code extensionId}, sorted for deterministic diagnostics. */
    public static synchronized List<String> directDependents(String extensionId) {
        ArrayList<String> result = new ArrayList<>();
        for (Entry entry : ENTRIES.values()) {
            for (ExtensionDependency dependency : entry.descriptor.dependencies()) {
                if (!dependency.optional() && dependency.extensionId().equals(extensionId)
                        && !entry.descriptor.extensionId().equals(extensionId)) {
                    result.add(entry.descriptor.extensionId());
                    break;
                }
            }
        }
        Collections.sort(result);
        return List.copyOf(result);
    }

    /**
     * All registered extensions that transitively require {@code extensionId}, ordered from the
     * farthest dependent towards the direct dependent (safe cascade disable / uninstall order).
     */
    public static synchronized List<String> dependents(String extensionId) {
        ArrayList<String> order = new ArrayList<>();
        collectDependents(extensionId, ENTRIES, new LinkedHashSet<>(), new LinkedHashSet<>(), order);
        order.remove(extensionId);
        return List.copyOf(order);
    }

    private static void collectDependents(String current, Map<String, Entry> entries,
            Set<String> visiting, Set<String> done, List<String> order) {
        if (!visiting.add(current)) {
            return;
        }
        for (Entry entry : entries.values()) {
            String id = entry.descriptor.extensionId();
            if (id.equals(current) || done.contains(id)) {
                continue;
            }
            if (requires(id, current, entries)) {
                collectDependents(id, entries, visiting, done, order);
                if (!order.contains(id)) {
                    done.add(id);
                    order.add(id);
                }
            }
        }
        visiting.remove(current);
    }

    private static List<String> orderedDependents(String extensionId, Map<String, Entry> entries) {
        ArrayList<String> order = new ArrayList<>();
        collectDependents(extensionId, entries, new LinkedHashSet<>(), new LinkedHashSet<>(), order);
        order.remove(extensionId);
        return order;
    }

    /** Dependencies first topological order for a single descriptor graph (excluding already ACTIVE). */
    private static List<String> dependencyFirstOrder(String extensionId, Map<String, Entry> entries) {
        ArrayList<String> order = new ArrayList<>();
        visitDependencies(extensionId, entries, new LinkedHashSet<>(), order);
        return order;
    }

    private static void visitDependencies(String id, Map<String, Entry> entries, Set<String> seen,
            List<String> order) {
        if (id == null || !seen.add(id)) {
            return;
        }
        Entry entry = entries.get(id);
        if (entry == null) {
            return;
        }
        for (ExtensionDependency dependency : entry.descriptor.dependencies()) {
            if (dependency.optional()) {
                continue;
            }
            Entry dep = entries.get(dependency.extensionId());
            if (dep == null) {
                continue;
            }
            if (dep.state != ExtensionState.ACTIVE) {
                visitDependencies(dependency.extensionId(), entries, seen, order);
            }
        }
        order.add(id);
    }

    /** Registers one extension after validating identity, conflicts, dependencies and compatibility. */
    public static boolean register(ExtensionDescriptor descriptor) {
        if (descriptor == null) {
            return false;
        }
        return registerAll(List.of(descriptor));
    }

    /**
     * Atomically validates and registers a batch of descriptors. Dependencies may reference other
     * descriptors in the same batch. A single invalid descriptor rejects the whole batch so a
     * failed addon registration never leaves half of its extensions active.
     */
    public static boolean registerAll(Collection<ExtensionDescriptor> descriptors) {
        if (descriptors == null || descriptors.isEmpty()) {
            return false;
        }
        boolean changed;
        synchronized (ExtensionRegistry.class) {
            Map<String, Entry> candidate = new LinkedHashMap<>(ENTRIES);
            List<ExtensionDescriptor> accepted = new ArrayList<>();
            for (ExtensionDescriptor descriptor : descriptors) {
                if (!validBasic(descriptor)) {
                    diagnostic("ERROR", "INVALID_EXTENSION_DESCRIPTOR", source(descriptor),
                            "extension registration rejected: "
                                    + (descriptor == null ? "<null>" : descriptor.extensionId()));
                    return false;
                }
                if (candidate.containsKey(descriptor.extensionId())) {
                    diagnostic("ERROR", "DUPLICATE_EXTENSION_ID", source(descriptor), descriptor.extensionId());
                    return false;
                }
                if (!descriptor.compatibleWith(com.genecore.api.GeneCoreApi.API_VERSION.toString())) {
                    diagnostic("ERROR", "EXTENSION_INCOMPATIBLE", source(descriptor), descriptor.extensionId());
                    return false;
                }
                ExtensionState state = initialState(descriptor);
                Entry entry = new Entry(descriptor.withEnabled(state == ExtensionState.ACTIVE),
                        state, state == ExtensionState.ACTIVE ? "" : "declared disabled", ++sequence);
                candidate.put(descriptor.extensionId(), entry);
                accepted.add(descriptor);
            }
            if (hasAnyCycle(candidate)) {
                diagnostic("ERROR", "EXTENSION_DEPENDENCY_CYCLE", source(accepted.get(0)),
                        "dependency cycle detected in extension batch");
                return false;
            }
            for (ExtensionDescriptor descriptor : accepted) {
                Map<String, Entry> others = new LinkedHashMap<>(candidate);
                others.remove(descriptor.extensionId());
                String code = failureCode(descriptor.withEnabled(true), others);
                if (!code.isEmpty()) {
                    diagnostic("ERROR", code, source(descriptor), "extension registration rejected: "
                            + descriptor.extensionId());
                    return false;
                }
            }
            ENTRIES.clear();
            ENTRIES.putAll(candidate);
            bump();
            changed = true;
            if (!accepted.isEmpty()) {
                diagnostic("INFO", "EXTENSION_REGISTERED", source(accepted.get(0)),
                        "registered " + accepted.size() + " extension descriptor(s)");
            }
        }
        if (changed) {
            ContributionRegistry.notifyLifecycleChanged();
        }
        return true;
    }

    public static synchronized boolean isRegistered(String extensionId) {
        return extensionId != null && ENTRIES.containsKey(extensionId);
    }

    public static synchronized boolean isActive(String extensionId) {
        Entry entry = extensionId == null ? null : ENTRIES.get(extensionId);
        return entry != null && entry.state == ExtensionState.ACTIVE;
    }

    /** Marks a declared extension ACTIVE only after re-validating dependencies, version and conflicts. */
    public static boolean markActive(String extensionId) {
        boolean changed = false;
        boolean result = false;
        synchronized (ExtensionRegistry.class) {
            Entry entry = extensionId == null ? null : ENTRIES.get(extensionId);
            if (entry == null) {
                return false;
            }
            if (entry.state == ExtensionState.ACTIVE) {
                return true;
            }
            if (entry.state == ExtensionState.DISABLED || entry.state == ExtensionState.SHUTTING_DOWN) {
                diagnostic("ERROR", "EXTENSION_ACTIVATION_REJECTED", source(entry.descriptor),
                        extensionId + " cannot be marked ACTIVE from state " + entry.state);
                return false;
            }
            Map<String, Entry> others = new LinkedHashMap<>(ENTRIES);
            others.remove(extensionId);
            String code = failureCode(entry.descriptor.withEnabled(true), others);
            if (!code.isEmpty()) {
                entry.state = ExtensionState.FAILED;
                entry.detail = code;
                bump();
                diagnostic("ERROR", code, source(entry.descriptor),
                        extensionId + " activation rejected: " + code);
            } else {
                entry.descriptor = entry.descriptor.withEnabled(true);
                entry.state = ExtensionState.ACTIVE;
                entry.detail = "";
                entry.cascadeDisabled = false;
                bump();
                changed = true;
                result = true;
            }
        }
        if (changed) {
            ContributionRegistry.notifyLifecycleChanged();
        }
        return result;
    }

    public static synchronized ExtensionState stateOf(String extensionId) {
        Entry entry = extensionId == null ? null : ENTRIES.get(extensionId);
        return entry == null ? ExtensionState.DISCOVERED : entry.state;
    }

    /** Legacy boolean toggle: disabling uses CASCADE so no dependent ever stays ACTIVE. */
    public static boolean setEnabled(String extensionId, boolean enabled) {
        return setEnabled(extensionId, enabled, DependencyPolicy.CASCADE).success();
    }

    /** Dependency-aware enable/disable with explicit policy and diagnostic result. */
    public static DependencyChangeResult setEnabled(String extensionId, boolean enabled,
            DependencyPolicy policy) {
        DependencyPolicy effectivePolicy = policy == null ? DependencyPolicy.CASCADE : policy;
        Transition transition;
        DependencyChangeResult result;
        synchronized (ExtensionRegistry.class) {
            Entry entry = extensionId == null ? null : ENTRIES.get(extensionId);
            if (entry == null) {
                result = new DependencyChangeResult(false, "EXTENSION_NOT_FOUND",
                        "extension not registered: " + extensionId, List.of());
                return result;
            }
            if (!enabled) {
                result = disableInternal(entry, effectivePolicy);
                transition = result.success() ? new Transition(true, List.of(), result.affected()) : null;
            } else {
                result = enableInternal(entry);
                transition = result.success() ? new Transition(true, List.of(), result.affected()) : null;
            }
        }
        if (transition != null) {
            ContributionRegistry.notifyLifecycleChanged();
        }
        return result;
    }

    private static DependencyChangeResult disableInternal(Entry target, DependencyPolicy policy) {
        String id = target.descriptor.extensionId();
        if (target.state == ExtensionState.DISABLED) {
            return new DependencyChangeResult(true, "", "already disabled", List.of());
        }
        List<String> affected = orderedDependents(id, ENTRIES);
        if (policy == DependencyPolicy.REJECT) {
            ArrayList<String> activeDependents = new ArrayList<>();
            for (String dependentId : affected) {
                if (stateOf(dependentId) == ExtensionState.ACTIVE) {
                    activeDependents.add(dependentId);
                }
            }
            if (!activeDependents.isEmpty()) {
                diagnostic("ERROR", "EXTENSION_DEPENDENTS_ACTIVE", source(target.descriptor),
                        "disable rejected for " + id + "; dependents=" + activeDependents);
                return new DependencyChangeResult(false, "EXTENSION_DEPENDENTS_ACTIVE",
                        "extension " + id + " is required by " + activeDependents, activeDependents);
            }
        }
        ArrayList<String> actuallyChanged = new ArrayList<>();
        for (String dependentId : affected) {
            Entry dependent = ENTRIES.get(dependentId);
            if (dependent == null) {
                continue;
            }
            if (dependent.state == ExtensionState.ACTIVE) {
                dependent.state = ExtensionState.DISABLED;
                dependent.cascadeDisabled = true;
                dependent.detail = "dependency " + id + " disabled";
                dependent.descriptor = dependent.descriptor.withEnabled(false);
                bump();
                actuallyChanged.add(dependentId);
                diagnostic("WARN", "EXTENSION_CASCADE_DISABLED", source(dependent.descriptor),
                        dependentId + " disabled because dependency " + id + " was disabled");
            }
        }
        target.descriptor = target.descriptor.withEnabled(false);
        target.state = ExtensionState.DISABLED;
        target.cascadeDisabled = false;
        target.detail = "disabled by runtime toggle";
        bump();
        actuallyChanged.add(id);
        diagnostic("INFO", "EXTENSION_DISABLED", source(target.descriptor), id);
        return new DependencyChangeResult(true, "", "", actuallyChanged);
    }

    private static DependencyChangeResult enableInternal(Entry target) {
        String id = target.descriptor.extensionId();
        List<String> order = dependencyFirstOrder(id, ENTRIES);
        Map<String, Entry> rollback = snapshotEntries();
        ArrayList<String> affected = new ArrayList<>();
        for (String candidateId : order) {
            Entry entry = ENTRIES.get(candidateId);
            if (entry == null) {
                continue;
            }
            if (entry.state == ExtensionState.ACTIVE) {
                continue;
            }
            Map<String, Entry> others = new LinkedHashMap<>(ENTRIES);
            others.remove(candidateId);
            String code = failureCode(entry.descriptor.withEnabled(true), others);
            if (!code.isEmpty()) {
                restoreEntries(rollback);
                diagnostic("ERROR", code, source(entry.descriptor),
                        "enable rejected for " + candidateId + ": " + code);
                return new DependencyChangeResult(false, code,
                        "cannot enable " + candidateId + ": " + code, affected);
            }
            entry.descriptor = entry.descriptor.withEnabled(true);
            entry.state = ExtensionState.ACTIVE;
            entry.detail = "";
            entry.cascadeDisabled = false;
            bump();
            affected.add(candidateId);
        }
        // Restore cascade-disabled dependents in dependency-first topological order.
        ArrayList<String> cascadeCandidates = new ArrayList<>();
        for (Entry entry : ENTRIES.values()) {
            if (entry.cascadeDisabled && entry.state == ExtensionState.DISABLED
                    && requires(entry.descriptor.extensionId(), id, ENTRIES)) {
                cascadeCandidates.add(entry.descriptor.extensionId());
            }
        }
        cascadeCandidates.sort((a, b) -> {
            if (requires(a, b, ENTRIES)) {
                return 1;
            }
            if (requires(b, a, ENTRIES)) {
                return -1;
            }
            return a.compareTo(b);
        });
        String dependentFailure = "";
        for (String dependentId : cascadeCandidates) {
            Entry entry = ENTRIES.get(dependentId);
            if (entry == null || entry.state == ExtensionState.ACTIVE) {
                continue;
            }
            Map<String, Entry> others = new LinkedHashMap<>(ENTRIES);
            others.remove(dependentId);
            String code = failureCode(entry.descriptor.withEnabled(true), others);
            if (!code.isEmpty()) {
                entry.state = ExtensionState.FAILED;
                entry.detail = code;
                bump();
                diagnostic("ERROR", code, source(entry.descriptor),
                        "dependent " + dependentId + " re-enable failed: " + code);
                if (dependentFailure.isEmpty()) {
                    dependentFailure = code;
                }
                continue;
            }
            entry.descriptor = entry.descriptor.withEnabled(true);
            entry.state = ExtensionState.ACTIVE;
            entry.detail = "";
            entry.cascadeDisabled = false;
            bump();
            affected.add(dependentId);
            diagnostic("INFO", "EXTENSION_ENABLED", source(entry.descriptor), dependentId);
        }
        if (!affected.contains(id)) {
            return new DependencyChangeResult(!dependentFailure.isEmpty() ? false : true, dependentFailure,
                    dependentFailure, affected);
        }
        diagnostic("INFO", "EXTENSION_ENABLED", source(target.descriptor), id);
        if (!dependentFailure.isEmpty()) {
            return new DependencyChangeResult(false, "EXTENSION_DEPENDENT_REENABLE_FAILED",
                    dependentFailure, affected);
        }
        return new DependencyChangeResult(true, "", "", affected);
    }

    private static Map<String, Entry> snapshotEntries() {
        LinkedHashMap<String, Entry> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Entry> e : ENTRIES.entrySet()) {
            copy.put(e.getKey(), e.getValue().copy());
        }
        return copy;
    }

    private static void restoreEntries(Map<String, Entry> snapshot) {
        ENTRIES.clear();
        ENTRIES.putAll(snapshot);
    }

    /** Uninstalls only when no other registered extension depends on this one (strict policy). */
    public static boolean uninstall(String extensionId) {
        return uninstall(extensionId, false);
    }

    /** Explicit cascade uninstall: removes mandatory dependents first, then the target. */
    public static boolean uninstallCascade(String extensionId) {
        return uninstall(extensionId, true);
    }

    /** Explicit uninstall variants: strict default rejects dependents, cascade removes them too. */
    public static boolean uninstall(String extensionId, boolean cascade) {
        List<String> purged = new ArrayList<>();
        List<Long> purgedSequences = new ArrayList<>();
        List<String[]> removedOwners = new ArrayList<>();
        boolean removed;
        synchronized (ExtensionRegistry.class) {
            Entry entry = extensionId == null ? null : ENTRIES.get(extensionId);
            if (entry == null) {
                return false;
            }
            List<String> dependents = orderedDependents(extensionId, ENTRIES);
            if (!cascade && !dependents.isEmpty()) {
                diagnostic("ERROR", "EXTENSION_UNINSTALL_BLOCKED", source(entry.descriptor),
                        "uninstall rejected for " + extensionId + "; dependents=" + dependents);
                return false;
            }
            ArrayList<String> idsToRemove = new ArrayList<>(dependents);
            if (!idsToRemove.contains(extensionId)) {
                idsToRemove.add(extensionId);
            }
            for (String id : idsToRemove) {
                Entry removedEntry = ENTRIES.remove(id);
                if (removedEntry != null) {
                    removedEntry.state = ExtensionState.SHUTTING_DOWN;
                    purged.add(id);
                    purgedSequences.add(removedEntry.sequence);
                    removedOwners.add(new String[] { id, removedEntry.descriptor.ownerModId() });
                    bump();
                    diagnostic("INFO", "EXTENSION_UNINSTALLED", source(removedEntry.descriptor), id);
                }
            }
            removed = !purged.isEmpty();
        }
        if (removed) {
            for (String id : purged) {
                ContributionRegistry.purgeExtension(id);
            }
            for (String[] item : removedOwners) {
                for (BiConsumer<String, String> listener : UNINSTALL_LISTENERS) {
                    try {
                        listener.accept(item[0], item[1]);
                    } catch (RuntimeException ex) {
                        diagnostic("ERROR", "EXTENSION_UNINSTALL_LISTENER_FAILED", item[0],
                                ex.getClass().getSimpleName() + ": " + ex.getMessage());
                    }
                }
            }
            ContributionRegistry.notifyLifecycleChanged();
            // A concurrent register path may have re-created the descriptor while its purge tombstone
            // rejected the contribution row. Roll back such dangling registrations so the extension
            // never remains registered with zero contributions.
            for (int i = 0; i < purged.size(); i++) {
                cleanupDanglingAfterPurge(purged.get(i), purgedSequences.get(i));
            }
        }
        return removed;
    }

    private static void cleanupDanglingAfterPurge(String extensionId, long removedSequence) {
        // Lock order ContributionRegistry -> ExtensionRegistry matches contribution registration and
        // prevents a ledger row from being created while the dangling entry is removed.
        synchronized (ContributionRegistry.class) {
            if (ContributionRegistry.hasExtensionRows(extensionId)) {
                return;
            }
            synchronized (ExtensionRegistry.class) {
                Entry current = ENTRIES.get(extensionId);
                if (current != null && current.sequence > removedSequence) {
                    ENTRIES.remove(extensionId);
                    bump();
                    diagnostic("INFO", "EXTENSION_UNINSTALL_DANGLING_CLEANED", extensionId,
                            "removed dangling re-registration during purge: " + extensionId);
                }
            }
        }
    }

    public static void registerUninstallListener(BiConsumer<String, String> listener) {
        if (listener != null && !UNINSTALL_LISTENERS.contains(listener)) {
            UNINSTALL_LISTENERS.add(listener);
        }
    }

    /** Addon-level enable/disable across all extensions owned by one mod id. */
    public static DependencyChangeResult setOwnerEnabled(String ownerModId, boolean enabled,
            DependencyPolicy policy) {
        if (ownerModId == null || ownerModId.isBlank()) {
            return new DependencyChangeResult(false, "ADDON_ID_INVALID", "addon id is blank", List.of());
        }
        List<ExtensionStatus> owned = byOwner(ownerModId);
        if (owned.isEmpty()) {
            return new DependencyChangeResult(false, "ADDON_EXTENSIONS_NOT_FOUND",
                    "no registered extensions for addon " + ownerModId, List.of());
        }
        LinkedHashSet<String> ownerIds = new LinkedHashSet<>();
        for (ExtensionStatus status : owned) {
            ownerIds.add(status.extensionId());
        }
        DependencyPolicy effectivePolicy = policy == null ? DependencyPolicy.CASCADE : policy;
        if (!enabled) {
            if (effectivePolicy == DependencyPolicy.REJECT) {
                ArrayList<String> externalActive = new ArrayList<>();
                for (String id : ownerIds) {
                    for (String dependent : dependents(id)) {
                        if (!ownerIds.contains(dependent)
                                && stateOf(dependent) == ExtensionState.ACTIVE
                                && !externalActive.contains(dependent)) {
                            externalActive.add(dependent);
                        }
                    }
                }
                if (!externalActive.isEmpty()) {
                    diagnostic("ERROR", "EXTENSION_DEPENDENTS_ACTIVE", ownerModId,
                            "addon disable rejected; external active dependents=" + externalActive);
                    return new DependencyChangeResult(false, "EXTENSION_DEPENDENTS_ACTIVE",
                            "addon " + ownerModId + " is required by " + externalActive, externalActive);
                }
            }
            LinkedHashSet<String> affected = new LinkedHashSet<>();
            for (String id : ownerIds) {
                if (stateOf(id) == ExtensionState.DISABLED) {
                    continue;
                }
                DependencyChangeResult result = setEnabled(id, false, DependencyPolicy.CASCADE);
                if (!result.success()) {
                    return result;
                }
                affected.addAll(result.affected());
            }
            return new DependencyChangeResult(true, "", "", new ArrayList<>(affected));
        }
        LinkedHashSet<String> affected = new LinkedHashSet<>();
        for (String id : ownerIds) {
            if (stateOf(id) == ExtensionState.ACTIVE) {
                continue;
            }
            DependencyChangeResult result = setEnabled(id, true, DependencyPolicy.CASCADE);
            if (!result.success()) {
                return result;
            }
            affected.addAll(result.affected());
        }
        for (String id : ownerIds) {
            if (stateOf(id) != ExtensionState.ACTIVE) {
                return new DependencyChangeResult(false, "ADDON_ENABLE_INCOMPLETE",
                        "extension " + id + " is not ACTIVE after addon enable", new ArrayList<>(affected));
            }
        }
        return new DependencyChangeResult(true, "", "", new ArrayList<>(affected));
    }

    /** Addon-level uninstall across every extension owned by one mod id. */
    public static boolean uninstallOwner(String ownerModId, boolean cascade) {
        if (ownerModId == null || ownerModId.isBlank()) {
            return false;
        }
        List<ExtensionStatus> owned = byOwner(ownerModId);
        if (owned.isEmpty()) {
            return false;
        }
        LinkedHashSet<String> ownerIds = new LinkedHashSet<>();
        for (ExtensionStatus status : owned) {
            ownerIds.add(status.extensionId());
        }
        if (!cascade) {
            ArrayList<String> external = new ArrayList<>();
            for (String id : ownerIds) {
                for (String dependent : dependents(id)) {
                    if (!ownerIds.contains(dependent) && isRegistered(dependent) && !external.contains(dependent)) {
                        external.add(dependent);
                    }
                }
            }
            if (!external.isEmpty()) {
                diagnostic("ERROR", "EXTENSION_UNINSTALL_BLOCKED", ownerModId,
                        "addon uninstall rejected; external dependents=" + external);
                return false;
            }
        }
        boolean removed = false;
        for (String id : new ArrayList<>(ownerIds)) {
            if (isRegistered(id)) {
                removed |= uninstall(id, true);
            }
        }
        return removed;
    }

    public static synchronized ExtensionStatus status(String extensionId) {
        Entry entry = extensionId == null ? null : ENTRIES.get(extensionId);
        return entry == null ? null : toStatus(entry);
    }

    private static ExtensionStatus toStatus(Entry entry) {
        ExtensionDescriptor descriptor = entry.descriptor;
        return new ExtensionStatus(descriptor.extensionId(), descriptor.ownerModId(), descriptor.targetSystem(),
                descriptor.priority(), entry.state, entry.detail, entry.state == ExtensionState.ACTIVE,
                descriptor.extensionVersion(), descriptor.dependencies(), descriptor.conflicts(),
                descriptor.metadata());
    }

    public static synchronized List<ExtensionStatus> all() {
        ArrayList<ExtensionStatus> result = new ArrayList<>(ENTRIES.size());
        for (Entry entry : ENTRIES.values()) {
            result.add(toStatus(entry));
        }
        return Collections.unmodifiableList(result);
    }

    public static synchronized List<ExtensionStatus> byTarget(String targetSystem) {
        ArrayList<ExtensionStatus> result = new ArrayList<>();
        for (Entry entry : ENTRIES.values()) {
            if (entry.descriptor.targetSystem().equals(targetSystem)) {
                result.add(toStatus(entry));
            }
        }
        result.sort(Comparator.comparingInt((ExtensionStatus s) -> s.priority()).reversed()
                .thenComparing(ExtensionStatus::extensionId));
        return Collections.unmodifiableList(result);
    }

    public static synchronized List<ExtensionStatus> byOwner(String ownerModId) {
        ArrayList<ExtensionStatus> result = new ArrayList<>();
        for (Entry entry : ENTRIES.values()) {
            if (entry.descriptor.ownerModId().equals(ownerModId)) {
                result.add(toStatus(entry));
            }
        }
        return Collections.unmodifiableList(result);
    }

    public static synchronized List<Diagnostic> diagnostics() {
        return Collections.unmodifiableList(new ArrayList<>(DIAGNOSTICS));
    }

    public static void reset() {
        synchronized (ExtensionRegistry.class) {
            ENTRIES.clear();
            DIAGNOSTICS.clear();
            version++;
            sequence = 0L;
        }
        ContributionRegistry.notifyLifecycleChanged();
    }

    public static synchronized Snapshot snapshotState() {
        LinkedHashMap<String, Entry> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Entry> entry : ENTRIES.entrySet()) {
            copy.put(entry.getKey(), entry.getValue().copy());
        }
        return new Snapshot(copy, new ArrayList<>(DIAGNOSTICS), version, sequence);
    }

    public static void restoreState(Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        synchronized (ExtensionRegistry.class) {
            ENTRIES.clear();
            ENTRIES.putAll(snapshot.entries);
            DIAGNOSTICS.clear();
            DIAGNOSTICS.addAll(snapshot.diagnostics);
            version = snapshot.version;
            sequence = snapshot.sequence;
        }
        ContributionRegistry.notifyLifecycleChanged();
    }

    public static final class Snapshot {
        private final Map<String, Entry> entries;
        private final List<Diagnostic> diagnostics;
        private final long version;
        private final long sequence;

        private Snapshot(Map<String, Entry> entries, List<Diagnostic> diagnostics, long version, long sequence) {
            this.entries = entries;
            this.diagnostics = diagnostics;
            this.version = version;
            this.sequence = sequence;
        }
    }

    /** Convenience for diagnostics: which extensions claim a target system, whether active or not. */
    public static synchronized Set<String> activeTargets() {
        Set<String> targets = new LinkedHashSet<>();
        for (Entry entry : ENTRIES.values()) {
            if (entry.state == ExtensionState.ACTIVE) {
                targets.add(entry.descriptor.targetSystem());
            }
        }
        return Collections.unmodifiableSet(targets);
    }
}
