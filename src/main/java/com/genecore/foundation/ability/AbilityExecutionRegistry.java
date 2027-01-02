package com.genecore.foundation.ability;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.genecore.foundation.extension.ContributionRegistry;
import com.genecore.foundation.phenotype.AbilitySpec;
import com.genecore.foundation.phenotype.EffectExecutorRegistry;

/**
 * Unified registry of ability executors and ability-level override bindings.
 *
 * <p>Resolution order for one ability: the highest-priority binding (cancel or replace; later
 * registration wins ties) is authoritative, otherwise the default executor named by
 * {@link AbilitySpec#executorId()} is used. An addon ability whose executor lives in the legacy
 * {@link EffectExecutorRegistry} is still resolved through the compatibility path so Stage 01
 * addons keep working without double execution.</p>
 */
public final class AbilityExecutionRegistry {
    public enum BindingKind {
        REPLACE,
        CANCEL
    }

    public enum ResolutionKind {
        DEFAULT,
        OVERRIDE,
        LEGACY_EFFECT,
        CANCELED,
        MISSING
    }

    public record Binding(String abilityId, BindingKind kind, String executorId, AbilityExecutor executor,
            int priority, long sequence, String owner, String reason, String extensionId,
            String contributionId) {
        public Binding(String abilityId, BindingKind kind, String executorId, AbilityExecutor executor,
                int priority, long sequence, String owner, String reason) {
            this(abilityId, kind, executorId, executor, priority, sequence, owner, reason, "", "");
        }
    }

    public record ResolvedExecutor(ResolutionKind kind, String executorId, AbilityExecutor executor, String reason) {
        public boolean available() {
            return this.kind == ResolutionKind.DEFAULT || this.kind == ResolutionKind.OVERRIDE
                    || this.kind == ResolutionKind.LEGACY_EFFECT;
        }
    }

    private static final Map<String, AbilityExecutor> EXECUTORS = new LinkedHashMap<>();
    private static final Set<String> EXTENSION_EXECUTOR_IDS = new LinkedHashSet<>();
    private static final Map<String, String> EXECUTOR_CONTRIBUTIONS = new LinkedHashMap<>();
    private static final Map<String, String> EXECUTOR_EXTENSIONS = new LinkedHashMap<>();
    private static final Map<String, List<Binding>> BINDINGS = new LinkedHashMap<>();
    private static final Set<String> BINDING_ABILITY_IDS = new LinkedHashSet<>();
    private static long bindingSequence = 0L;
    private static volatile boolean frozen = false;
    private static volatile long version = 1L;

    static {
        BuiltinAbilityExecutors.registerAll();
        ContributionRegistry.registerCleanupHook(AbilityExecutionRegistry::removeExtension);
        ContributionRegistry.registerContributionCleanupHook(AbilityExecutionRegistry::removeContribution);
        ContributionRegistry.registerChangeListener(AbilityExecutionRegistry::bumpVersion);
    }

    private AbilityExecutionRegistry() {
    }

    private static synchronized void bumpVersion() {
        version++;
    }

    private static boolean executorActive(String executorId) {
        String normalized = executorId == null ? "" : executorId.trim().toLowerCase(Locale.ROOT);
        String contribution = EXECUTOR_CONTRIBUTIONS.get(normalized);
        return contribution == null || contribution.isEmpty() || ContributionRegistry.isActive(contribution);
    }

    private static boolean bindingActive(Binding binding) {
        if (binding == null) {
            return false;
        }
        if (!binding.contributionId().isEmpty()) {
            return ContributionRegistry.isActive(binding.contributionId());
        }
        return binding.extensionId().isEmpty()
                || com.genecore.foundation.extension.ExtensionRegistry.isActive(binding.extensionId());
    }

    /** Physical cleanup for uninstall: removes executors and bindings owned by the extension. */
    public static synchronized void removeExtension(String extensionId) {
        if (extensionId == null || extensionId.isEmpty()) {
            return;
        }
        boolean changed = false;
        ArrayList<String> executorIds = new ArrayList<>();
        for (Map.Entry<String, String> entry : EXECUTOR_EXTENSIONS.entrySet()) {
            if (extensionId.equals(entry.getValue())) {
                executorIds.add(entry.getKey());
            }
        }
        for (String id : executorIds) {
            EXECUTORS.remove(id);
            EXTENSION_EXECUTOR_IDS.remove(id);
            EXECUTOR_CONTRIBUTIONS.remove(id);
            EXECUTOR_EXTENSIONS.remove(id);
            changed = true;
        }
        for (List<Binding> list : BINDINGS.values()) {
            if (list.removeIf(binding -> extensionId.equals(binding.extensionId()))) {
                changed = true;
            }
        }
        if (changed) {
            version++;
        }
    }

    /** Physical cleanup when one contribution is uninstalled. */
    public static synchronized void removeContribution(String contributionId) {
        if (contributionId == null || contributionId.isEmpty()) {
            return;
        }
        boolean changed = false;
        ArrayList<String> executorIds = new ArrayList<>();
        for (Map.Entry<String, String> entry : EXECUTOR_CONTRIBUTIONS.entrySet()) {
            if (contributionId.equals(entry.getValue())) {
                executorIds.add(entry.getKey());
            }
        }
        for (String id : executorIds) {
            EXECUTORS.remove(id);
            EXTENSION_EXECUTOR_IDS.remove(id);
            EXECUTOR_CONTRIBUTIONS.remove(id);
            EXECUTOR_EXTENSIONS.remove(id);
            changed = true;
        }
        for (List<Binding> list : BINDINGS.values()) {
            if (list.removeIf(binding -> contributionId.equals(binding.contributionId()))) {
                changed = true;
            }
        }
        if (changed) {
            version++;
        }
    }

    public static String normalizeExecutorId(String ownerNamespace, String executorId) {
        String id = executorId == null ? "" : executorId.trim().toLowerCase(Locale.ROOT);
        if (id.isEmpty()) {
            throw new IllegalArgumentException("ability executor id must not be blank");
        }
        if (id.indexOf(':') < 0) {
            String ns = ownerNamespace == null || ownerNamespace.isBlank()
                    ? "addon" : ownerNamespace.trim().toLowerCase(Locale.ROOT);
            int colon = ns.indexOf(':');
            if (colon > 0) {
                ns = ns.substring(0, colon);
            }
            id = ns + ":" + id;
        }
        return id;
    }

    public static String normalizeAbilityId(String abilityId) {
        String id = abilityId == null ? "" : abilityId.trim().toLowerCase(Locale.ROOT);
        if (id.startsWith("genecore:")) {
            id = id.substring("genecore:".length());
        }
        return id;
    }

    static synchronized void registerBuiltinExecutor(String executorId, AbilityExecutor executor) {
        String id = executorId == null ? "" : executorId.trim().toLowerCase(Locale.ROOT);
        if (id.isEmpty() || executor == null) {
            throw new IllegalArgumentException("builtin ability executor requires id and implementation");
        }
        EXECUTORS.put(id, executor);
    }

    public static synchronized String registerExtensionExecutor(String ownerNamespace, String executorId,
            AbilityExecutor executor) {
        return registerExtensionExecutor(ownerNamespace, "", "", executorId, executor);
    }

    /** Stage 04 tracked executor registration bound to a contribution ledger row. */
    public static synchronized String registerExtensionExecutor(String ownerNamespace, String extensionId,
            String contributionId, String executorId, AbilityExecutor executor) {
        if (frozen) {
            throw new IllegalStateException("ability executor registry is frozen");
        }
        if (executor == null) {
            throw new IllegalArgumentException("ability executor must not be null");
        }
        String id = normalizeExecutorId(ownerNamespace, executorId);
        if (EXECUTORS.containsKey(id)) {
            throw new IllegalArgumentException("ability executor already registered: " + id);
        }
        EXECUTORS.put(id, executor);
        EXTENSION_EXECUTOR_IDS.add(id);
        if (extensionId != null && !extensionId.isBlank()) {
            EXECUTOR_EXTENSIONS.put(id, extensionId);
        }
        if (contributionId != null && !contributionId.isBlank()) {
            EXECUTOR_CONTRIBUTIONS.put(id, contributionId);
        }
        version++;
        return id;
    }

    public static synchronized Binding registerExtensionBinding(String ownerNamespace, String abilityId,
            BindingKind kind, int priority, String executorId, AbilityExecutor executor, String reason) {
        return registerExtensionBinding(ownerNamespace, abilityId, kind, priority, executorId, executor,
                reason, "", "");
    }

    /** Stage 04 tracked ability override binding bound to a contribution ledger row. */
    public static synchronized Binding registerExtensionBinding(String ownerNamespace, String abilityId,
            BindingKind kind, int priority, String executorId, AbilityExecutor executor, String reason,
            String extensionId, String contributionId) {
        if (frozen) {
            throw new IllegalStateException("ability executor registry is frozen");
        }
        String id = normalizeAbilityId(abilityId);
        if (id.isEmpty()) {
            throw new IllegalArgumentException("ability id must not be blank");
        }
        String normalizedExecutor = "";
        if (kind == BindingKind.REPLACE) {
            if (executor == null) {
                throw new IllegalArgumentException("replace binding requires an executor");
            }
            normalizedExecutor = normalizeExecutorId(ownerNamespace, executorId);
        }
        Binding binding = new Binding(id, kind == null ? BindingKind.REPLACE : kind, normalizedExecutor, executor,
                priority, ++bindingSequence, ownerNamespace == null ? "" : ownerNamespace,
                reason == null ? "" : reason, extensionId == null ? "" : extensionId,
                contributionId == null ? "" : contributionId);
        BINDINGS.computeIfAbsent(id, ignored -> new ArrayList<>()).add(binding);
        BINDING_ABILITY_IDS.add(id);
        version++;
        return binding;
    }

    /** Immediate external replacement bus registration; unaffected by platform freeze. */
    public static synchronized Binding bindExternalReplace(String owner, String abilityId, String executorId,
            int priority, AbilityExecutor executor) {
        if (executor == null) {
            throw new IllegalArgumentException("replace binding requires an executor");
        }
        String id = normalizeAbilityId(abilityId);
        if (id.isEmpty()) {
            throw new IllegalArgumentException("ability id must not be blank");
        }
        String normalizedExecutor = normalizeExecutorId("api", executorId);
        Binding binding = new Binding(id, BindingKind.REPLACE, normalizedExecutor, executor, priority,
                ++bindingSequence, owner == null ? "external" : owner, "");
        BINDINGS.computeIfAbsent(id, ignored -> new ArrayList<>()).add(binding);
        BINDING_ABILITY_IDS.add(id);
        version++;
        return binding;
    }

    /** Immediate external cancel binding; unaffected by platform freeze. */
    public static synchronized Binding cancelExternal(String owner, String abilityId, int priority, String reason) {
        String id = normalizeAbilityId(abilityId);
        if (id.isEmpty()) {
            throw new IllegalArgumentException("ability id must not be blank");
        }
        Binding binding = new Binding(id, BindingKind.CANCEL, "", null, priority, ++bindingSequence,
                owner == null ? "external" : owner, reason == null ? "CANCELLED_BY_OVERRIDE" : reason);
        BINDINGS.computeIfAbsent(id, ignored -> new ArrayList<>()).add(binding);
        BINDING_ABILITY_IDS.add(id);
        version++;
        return binding;
    }

    public static synchronized Binding effectiveBinding(String abilityId) {
        String id = normalizeAbilityId(abilityId);
        List<Binding> list = BINDINGS.get(id);
        if (list == null || list.isEmpty()) {
            return null;
        }
        Binding best = null;
        for (Binding binding : list) {
            if (!bindingActive(binding)) {
                continue;
            }
            if (best == null || binding.priority() > best.priority()
                    || binding.priority() == best.priority() && binding.sequence() > best.sequence()) {
                best = binding;
            }
        }
        return best;
    }

    public static synchronized boolean isCancelled(String abilityId) {
        Binding binding = effectiveBinding(abilityId);
        return binding != null && binding.kind() == BindingKind.CANCEL;
    }

    public static synchronized boolean hasAvailableExecutor(String abilityId, String defaultExecutorId) {
        Binding binding = effectiveBinding(abilityId);
        if (binding != null) {
            if (binding.kind() == BindingKind.CANCEL) {
                return false;
            }
            return binding.executor() != null || contains(binding.executorId());
        }
        return contains(defaultExecutorId) || EffectExecutorRegistry.contains(defaultExecutorId);
    }

    public static synchronized ResolvedExecutor resolveExecutor(String abilityId, AbilitySpec spec) {
        String id = normalizeAbilityId(abilityId);
        Binding binding = effectiveBinding(id);
        if (binding != null) {
            if (binding.kind() == BindingKind.CANCEL) {
                return new ResolvedExecutor(ResolutionKind.CANCELED, "", null,
                        binding.reason().isEmpty() ? "ABILITY_CANCELLED" : binding.reason());
            }
            AbilityExecutor executor = binding.executor() != null ? binding.executor() : get(binding.executorId());
            if (executor == null) {
                return new ResolvedExecutor(ResolutionKind.MISSING, binding.executorId(), null,
                        "ABILITY_OVERRIDE_EXECUTOR_MISSING");
            }
            return new ResolvedExecutor(ResolutionKind.OVERRIDE, binding.executorId(), executor, "");
        }
        String defaultExecutor = spec == null ? "" : spec.executorId();
        AbilityExecutor executor = get(defaultExecutor);
        if (executor != null) {
            return new ResolvedExecutor(ResolutionKind.DEFAULT, defaultExecutor, executor, "");
        }
        if (EffectExecutorRegistry.contains(defaultExecutor)) {
            return new ResolvedExecutor(ResolutionKind.LEGACY_EFFECT, defaultExecutor, null, "");
        }
        return new ResolvedExecutor(ResolutionKind.MISSING, defaultExecutor, null, "ABILITY_EXECUTOR_MISSING");
    }

    public static synchronized boolean contains(String executorId) {
        if (executorId == null) {
            return false;
        }
        String normalized = executorId.trim().toLowerCase(Locale.ROOT);
        return EXECUTORS.containsKey(normalized) && executorActive(normalized);
    }

    public static synchronized AbilityExecutor get(String executorId) {
        if (executorId == null) {
            return null;
        }
        String normalized = executorId.trim().toLowerCase(Locale.ROOT);
        return executorActive(normalized) ? EXECUTORS.get(normalized) : null;
    }

    public static synchronized Collection<String> executorIds() {
        ArrayList<String> result = new ArrayList<>();
        for (String id : EXECUTORS.keySet()) {
            if (executorActive(id)) {
                result.add(id);
            }
        }
        return Collections.unmodifiableList(result);
    }

    public static synchronized List<Binding> allBindings() {
        List<Binding> result = new ArrayList<>();
        for (List<Binding> list : BINDINGS.values()) {
            for (Binding binding : list) {
                if (bindingActive(binding)) {
                    result.add(binding);
                }
            }
        }
        return Collections.unmodifiableList(result);
    }

    public static synchronized long version() {
        return version;
    }

    public static synchronized void freeze() {
        frozen = true;
    }

    public static synchronized void resetExtensionsForTesting() {
        for (String id : EXTENSION_EXECUTOR_IDS) {
            EXECUTORS.remove(id);
        }
        EXTENSION_EXECUTOR_IDS.clear();
        EXECUTOR_CONTRIBUTIONS.clear();
        EXECUTOR_EXTENSIONS.clear();
        BINDINGS.clear();
        BINDING_ABILITY_IDS.clear();
        bindingSequence = 0L;
        frozen = false;
        version++;
    }

    /** Clears all bindings while preserving built-in and extension executor implementations. */
    public static synchronized void clearBindingsForTesting() {
        BINDINGS.clear();
        BINDING_ABILITY_IDS.clear();
        bindingSequence = 0L;
        version++;
    }

    public static final class Snapshot {
        private final Map<String, AbilityExecutor> executors;
        private final Set<String> extensionExecutorIds;
        private final Map<String, String> executorContributions;
        private final Map<String, String> executorExtensions;
        private final Map<String, List<Binding>> bindings;
        private final Set<String> bindingAbilityIds;
        private final long sequence;
        private final boolean frozen;
        private final long version;

        private Snapshot(Map<String, AbilityExecutor> executors, Set<String> extensionExecutorIds,
                Map<String, String> executorContributions, Map<String, String> executorExtensions,
                Map<String, List<Binding>> bindings, Set<String> bindingAbilityIds, long sequence,
                boolean frozen, long version) {
            this.executors = new LinkedHashMap<>(executors);
            this.extensionExecutorIds = new LinkedHashSet<>(extensionExecutorIds);
            this.executorContributions = new LinkedHashMap<>(executorContributions);
            this.executorExtensions = new LinkedHashMap<>(executorExtensions);
            this.bindings = new LinkedHashMap<>();
            for (Map.Entry<String, List<Binding>> entry : bindings.entrySet()) {
                this.bindings.put(entry.getKey(), new ArrayList<>(entry.getValue()));
            }
            this.bindingAbilityIds = new LinkedHashSet<>(bindingAbilityIds);
            this.sequence = sequence;
            this.frozen = frozen;
            this.version = version;
        }
    }

    public static synchronized Snapshot snapshotState() {
        return new Snapshot(EXECUTORS, EXTENSION_EXECUTOR_IDS, EXECUTOR_CONTRIBUTIONS,
                EXECUTOR_EXTENSIONS, BINDINGS, BINDING_ABILITY_IDS, bindingSequence, frozen, version);
    }

    public static synchronized void restoreState(Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        EXECUTORS.clear();
        EXECUTORS.putAll(snapshot.executors);
        EXTENSION_EXECUTOR_IDS.clear();
        EXTENSION_EXECUTOR_IDS.addAll(snapshot.extensionExecutorIds);
        EXECUTOR_CONTRIBUTIONS.clear();
        EXECUTOR_CONTRIBUTIONS.putAll(snapshot.executorContributions);
        EXECUTOR_EXTENSIONS.clear();
        EXECUTOR_EXTENSIONS.putAll(snapshot.executorExtensions);
        BINDINGS.clear();
        for (Map.Entry<String, List<Binding>> entry : snapshot.bindings.entrySet()) {
            BINDINGS.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        }
        BINDING_ABILITY_IDS.clear();
        BINDING_ABILITY_IDS.addAll(snapshot.bindingAbilityIds);
        bindingSequence = snapshot.sequence;
        frozen = snapshot.frozen;
        version = snapshot.version;
    }
}
