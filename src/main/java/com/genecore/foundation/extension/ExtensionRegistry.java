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

/**
 * Stage 03: lifecycle and source-tracking registry for every declared extension.
 *
 * <p>Purpose: one authoritative place answering "who contributed this, under which descriptor,
 * is it active, why was it rejected, and what conflicts with what". Runtime toggles
 * ({@link #setEnabled}) only affect declarative extension controls (mechanic hooks, gene
 * overrides and other runtime-safe contributions); native Minecraft registrations remain governed
 * by NeoForge's registration lifecycle.</p>
 */
public final class ExtensionRegistry {
    private static final int DIAGNOSTIC_LIMIT = 512;
    private static final Map<String, Entry> ENTRIES = new LinkedHashMap<>();
    private static final List<Diagnostic> DIAGNOSTICS = new ArrayList<>();
    private static long version = 1L;
    private static long sequence = 0L;

    private ExtensionRegistry() {
    }

    private static final class Entry {
        private ExtensionDescriptor descriptor;
        private ExtensionState state;
        private String detail;
        private final long sequence;

        private Entry(ExtensionDescriptor descriptor, ExtensionState state, String detail, long sequence) {
            this.descriptor = descriptor;
            this.state = state;
            this.detail = detail == null ? "" : detail;
            this.sequence = sequence;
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
        return descriptor.lifecycle() != ExtensionState.FAILED && descriptor.lifecycle() != ExtensionState.SHUTTING_DOWN;
    }

    private static String failureCode(ExtensionDescriptor descriptor, Map<String, Entry> known) {
        if (!validBasic(descriptor)) {
            return "INVALID_EXTENSION_DESCRIPTOR";
        }
        if (known.containsKey(descriptor.extensionId())) {
            return "DUPLICATE_EXTENSION_ID";
        }
        if (!descriptor.compatibleWith(com.genecore.api.GeneCoreApi.API_VERSION.toString())) {
            return "EXTENSION_INCOMPATIBLE";
        }        for (String conflict : descriptor.conflicts()) {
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
        for (ExtensionDependency dependency : descriptor.dependencies()) {
            Entry target = known.get(dependency.extensionId());
            if (target == null) {
                if (!dependency.optional()) {
                    return "EXTENSION_DEPENDENCY_MISSING";
                }
                continue;
            }
            if (target.state != ExtensionState.ACTIVE) {
                if (!dependency.optional()) {
                    return "EXTENSION_DEPENDENCY_FAILED";
                }
                continue;
            }
            if (!dependency.satisfiedBy(target.descriptor.extensionVersion())) {
                return "EXTENSION_DEPENDENCY_VERSION";
            }
        }
        return "";
    }

    private static ExtensionState initialState(ExtensionDescriptor descriptor) {
        if (!descriptor.enabled() || descriptor.lifecycle() == ExtensionState.DISABLED) {
            return ExtensionState.DISABLED;
        }
        return ExtensionState.ACTIVE;
    }

    /** Registers one extension after validating identity, conflicts, dependencies and compatibility. */
    public static synchronized boolean register(ExtensionDescriptor descriptor) {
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
    public static synchronized boolean registerAll(Collection<ExtensionDescriptor> descriptors) {
        if (descriptors == null || descriptors.isEmpty()) {
            return false;
        }
        Map<String, Entry> candidate = new LinkedHashMap<>(ENTRIES);
        List<ExtensionDescriptor> accepted = new ArrayList<>();
        for (ExtensionDescriptor descriptor : descriptors) {
            if (!validBasic(descriptor)) {
                diagnostic("ERROR", "INVALID_EXTENSION_DESCRIPTOR", source(descriptor), "extension registration rejected: "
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
        if (!accepted.isEmpty()) {
            diagnostic("INFO", "EXTENSION_REGISTERED", source(accepted.get(0)),
                    "registered " + accepted.size() + " extension descriptor(s)");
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

    /** Marks a declared extension ACTIVE after its contribution was committed successfully. */
    public static synchronized boolean markActive(String extensionId) {
        Entry entry = extensionId == null ? null : ENTRIES.get(extensionId);
        if (entry == null) {
            return false;
        }
        if (entry.state == ExtensionState.ACTIVE) {
            return true;
        }
        if (entry.state == ExtensionState.DISABLED || entry.state == ExtensionState.FAILED
                || entry.state == ExtensionState.SHUTTING_DOWN) {
            return false;
        }
        entry.state = ExtensionState.ACTIVE;
        entry.detail = "";
        bump();
        return true;
    }

    public static synchronized ExtensionState stateOf(String extensionId) {
        Entry entry = extensionId == null ? null : ENTRIES.get(extensionId);
        return entry == null ? ExtensionState.DISCOVERED : entry.state;
    }

    public static synchronized boolean setEnabled(String extensionId, boolean enabled) {
        Entry entry = extensionId == null ? null : ENTRIES.get(extensionId);
        if (entry == null) {
            return false;
        }
        if (enabled && entry.state == ExtensionState.ACTIVE) {
            return true;
        }
        if (enabled) {
            Map<String, Entry> others = new LinkedHashMap<>(ENTRIES);
            others.remove(entry.descriptor.extensionId());
            String code = failureCode(entry.descriptor.withEnabled(true), others);
            if (!code.isEmpty()) {
                entry.state = ExtensionState.FAILED;
                entry.detail = code;
                bump();
                diagnostic("ERROR", code, source(entry.descriptor), entry.descriptor.extensionId());
                return false;
            }
        }
        entry.descriptor = entry.descriptor.withEnabled(enabled);
        entry.state = enabled ? ExtensionState.ACTIVE : ExtensionState.DISABLED;
        entry.detail = enabled ? "" : "disabled by runtime toggle";
        bump();
        diagnostic("INFO", enabled ? "EXTENSION_ENABLED" : "EXTENSION_DISABLED",
                source(entry.descriptor), entry.descriptor.extensionId());
        return true;
    }

    /** Removes a runtime extension declaration and reports whether it existed. */
    public static synchronized boolean uninstall(String extensionId) {
        Entry removed = extensionId == null ? null : ENTRIES.remove(extensionId);
        if (removed == null) {
            return false;
        }
        removed.state = ExtensionState.SHUTTING_DOWN;
        bump();
        diagnostic("INFO", "EXTENSION_UNINSTALLED", source(removed.descriptor), extensionId);
        return true;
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

    public static synchronized void reset() {
        ENTRIES.clear();
        DIAGNOSTICS.clear();
        version++;
    }

    public static synchronized Snapshot snapshotState() {
        LinkedHashMap<String, Entry> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Entry> entry : ENTRIES.entrySet()) {
            Entry value = entry.getValue();
            copy.put(entry.getKey(), new Entry(value.descriptor, value.state, value.detail, value.sequence));
        }
        return new Snapshot(copy, new ArrayList<>(DIAGNOSTICS), version, sequence);
    }

    public static synchronized void restoreState(Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        ENTRIES.clear();
        ENTRIES.putAll(snapshot.entries);
        DIAGNOSTICS.clear();
        DIAGNOSTICS.addAll(snapshot.diagnostics);
        version = snapshot.version;
        sequence = snapshot.sequence;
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
