package com.genecore.foundation.adaptation;

import com.genecore.api.CreatureAdapter;
import com.genecore.api.CreatureCapabilities;
import com.genecore.api.CreatureCapability;
import com.genecore.api.CreatureSpeciesSpec;
import com.genecore.api.ExtensionDescriptor;
import com.genecore.foundation.ability.SpeciesAbilityAdapterSpec;
import com.genecore.foundation.extension.ContributionRegistry;
import com.genecore.foundation.extension.ExtensionRegistry;
import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.phenotype.SpeciesAppearanceAdapterSpec;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Stage 06 universal creature adapter registry.
 *
 * <p>Resolution semantics are explicit: <b>capabilities are merged</b> (union + capability parent
 * closure) from every active adapter for a species, while <b>primary adapter / ability contract /
 * appearance contract / parameters</b> are resolved in deterministic priority order (priority desc,
 * extensionId asc, adapterId asc, contribution asc). Adapter submissions remain independent
 * Stage 04 contributions so disabling or uninstalling one contributor immediately recomputes the
 * merged snapshot and falls back to the next valid contributor (or built-in adapter).</p>
 */
public final class CreatureAdapterRegistry {
    public record Entry(String adapterId, String speciesId, Set<String> entityTypeIds, Set<String> capabilities,
            Set<String> replacesAdapterIds, int priority, String ownerModId, String extensionId,
            String contributionId, CreatureAdapter adapter, boolean builtin) {
        private boolean active() {
            if (builtin) {
                return true;
            }
            if (!contributionId.isEmpty()) {
                return ContributionRegistry.isActive(contributionId);
            }
            return extensionId.isEmpty() || ExtensionRegistry.isActive(extensionId);
        }
    }

    public record Contributor(String adapterId, String speciesId, String ownerModId, String extensionId,
            String contributionId, int priority, Set<String> capabilities, Set<String> replacesAdapterIds) {
    }

    public record ResolvedCreatureAdapter(
            String speciesId,
            String queriedId,
            CreatureSpeciesSpec species,
            Set<String> entityTypeIds,
            Set<String> capabilities,
            String primaryAdapterId,
            String ownerModId,
            String extensionId,
            String contributionId,
            CreatureAdapter adapter,
            List<CreatureAdapter> adapterChain,
            List<Contributor> contributors,
            SpeciesAbilityAdapterSpec abilityAdapter,
            SpeciesAppearanceAdapterSpec appearanceAdapter,
            Map<String, String> parameters,
            Set<String> blockedGenes,
            Map<String, String> phenotypeParameters) {

        public boolean supports(CreatureCapability capability) {
            return capability != null && this.capabilities.contains(capability.id());
        }

        public boolean supports(String capabilityId) {
            if (capabilityId == null || capabilityId.isBlank()) {
                return false;
            }
            try {
                return this.supports(CreatureCapability.of(CreatureCapabilities.normalizeId(capabilityId)));
            } catch (IllegalArgumentException ex) {
                return false;
            }
        }

        public boolean isBuiltin() {
            return this.contributors.size() == 1 && this.contributors.get(0).contributionId().isEmpty()
                    && this.contributors.get(0).extensionId().isEmpty();
        }
    }

    private record CachedResolution(long effectiveVersion, ResolvedCreatureAdapter resolved) {
    }

    private static final Map<String, Entry> BUILTIN = new LinkedHashMap<>();
    private static final Map<String, List<Entry>> EXTENSION = new LinkedHashMap<>();
    private static final Map<String, CachedResolution> CACHE = new ConcurrentHashMap<>();
    private static final AtomicLong RESOLVE_COMPUTATIONS = new AtomicLong();
    private static final AtomicLong RESOLVE_CACHE_HITS = new AtomicLong();
    private static final AtomicLong VERSION = new AtomicLong(1L);

    static {
        for (CreatureAdapter adapter : BuiltinCreatureAdapters.builtinAdapters()) {
            Entry entry = toEntry(adapter, Integer.MIN_VALUE, "genecore", "", "", true);
            if (entry != null) {
                BUILTIN.put(entry.adapterId(), entry);
            }
        }
        ContributionRegistry.registerCleanupHook(CreatureAdapterRegistry::removeExtension);
        ContributionRegistry.registerContributionCleanupHook(CreatureAdapterRegistry::removeContribution);
        ContributionRegistry.registerChangeListener(CreatureAdapterRegistry::bumpVersion);
    }

    private CreatureAdapterRegistry() {
    }

    private static void bumpVersion() {
        VERSION.incrementAndGet();
        CACHE.clear();
    }

    private static Entry toEntry(CreatureAdapter adapter, int priority, String ownerModId, String extensionId,
            String contributionId, boolean builtin) {
        if (adapter == null) {
            return null;
        }
        String adapterId = normalizeQuietly(adapter.id(), "adapter", true);
        String speciesId = normalizeQuietly(adapter.speciesId(), "species", false);
        if (adapterId.isEmpty() || speciesId.isEmpty()) {
            return null;
        }
        LinkedHashSet<String> entityTypes = new LinkedHashSet<>();
        if (adapter.entityTypeIds() != null) {
            for (String raw : adapter.entityTypeIds()) {
                String normalized = normalizeQuietly(raw, "entity type", false);
                if (!normalized.isEmpty()) {
                    entityTypes.add(normalized);
                }
            }
        }
        LinkedHashSet<String> capabilities = new LinkedHashSet<>();
        if (adapter.capabilities() != null) {
            for (String raw : adapter.capabilities()) {
                if (raw != null && !raw.isBlank()) {
                    try {
                        capabilities.add(CreatureCapabilities.normalizeId(raw));
                    } catch (IllegalArgumentException ignored) {
                        // Invalid capability declarations are ignored instead of crashing resolution.
                    }
                }
            }
        }
        LinkedHashSet<String> replaces = new LinkedHashSet<>();
        if (adapter.replacesAdapterIds() != null) {
            for (String raw : adapter.replacesAdapterIds()) {
                String normalized = normalizeQuietly(raw, "adapter", true);
                if (!normalized.isEmpty() && !normalized.equals(adapterId)) {
                    replaces.add(normalized);
                }
            }
        }
        return new Entry(adapterId, speciesId, Collections.unmodifiableSet(entityTypes),
                Collections.unmodifiableSet(capabilities), Collections.unmodifiableSet(replaces), priority,
                ownerModId == null ? "" : ownerModId, extensionId == null ? "" : extensionId,
                contributionId == null ? "" : contributionId, adapter, builtin);
    }

    private static String normalizeQuietly(String raw, String what, boolean capabilityStyle) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        try {
            return capabilityStyle ? com.genecore.api.CreatureCapability.normalize(raw)
                    : CreatureSpeciesSpec.normalizeId(raw, what);
        } catch (IllegalArgumentException ex) {
            return "";
        }
    }

    private static int priorityOf(Entry entry) {
        if (!entry.contributionId().isEmpty()) {
            ContributionRegistry.Contribution row = ContributionRegistry.get(entry.contributionId());
            if (row != null) {
                return row.priority();
            }
        }
        return entry.priority();
    }

    private static Comparator<Entry> order() {
        return Comparator.comparingInt(CreatureAdapterRegistry::priorityOf).reversed()
                .thenComparing(Entry::extensionId)
                .thenComparing(Entry::adapterId)
                .thenComparing(Entry::contributionId);
    }

    /** Registers an addon adapter; returns the contribution id or empty string on rejection. */
    public static synchronized String registerExtension(ExtensionDescriptor descriptor, CreatureAdapter adapter) {
        if (descriptor == null || adapter == null) {
            return "";
        }
        if (!ExtensionRegistry.isRegistered(descriptor.extensionId())
                && !ExtensionRegistry.register(descriptor)) {
            return "";
        }
        if (!ExtensionRegistry.isActive(descriptor.extensionId())) {
            return "";
        }
        Entry candidate = toEntry(adapter, descriptor.priority(), descriptor.ownerModId(),
                descriptor.extensionId(), "", false);
        if (candidate == null) {
            return "";
        }
        String cid = ContributionRegistry.register(descriptor, "creature_adapter",
                "creature_adapter", candidate.adapterId(), descriptor.priority());
        if (cid.isEmpty()) {
            return "";
        }
        Entry entry = new Entry(candidate.adapterId(), candidate.speciesId(), candidate.entityTypeIds(),
                candidate.capabilities(), candidate.replacesAdapterIds(), descriptor.priority(),
                descriptor.ownerModId(), descriptor.extensionId(), cid, adapter, false);
        List<Entry> list = EXTENSION.computeIfAbsent(entry.adapterId(), ignored -> new ArrayList<>());
        ArrayList<String> stale = new ArrayList<>();
        list.removeIf(existing -> {
            if (existing.extensionId().equals(descriptor.extensionId())) {
                if (!existing.contributionId().isEmpty() && !existing.contributionId().equals(cid)) {
                    stale.add(existing.contributionId());
                }
                return true;
            }
            return false;
        });
        list.add(entry);
        list.sort(order());
        for (String staleId : stale) {
            ContributionRegistry.uninstallContribution(staleId);
        }
        bumpVersion();
        return cid;
    }

    public static synchronized void removeExtension(String extensionId) {
        boolean changed = false;
        for (java.util.Iterator<Map.Entry<String, List<Entry>>> iterator = EXTENSION.entrySet().iterator();
                iterator.hasNext();) {
            Map.Entry<String, List<Entry>> mapEntry = iterator.next();
            if (mapEntry.getValue().removeIf(entry -> extensionId.equals(entry.extensionId()))) {
                changed = true;
            }
            if (mapEntry.getValue().isEmpty()) {
                iterator.remove();
            }
        }
        if (changed) {
            bumpVersion();
        }
    }

    public static synchronized void removeContribution(String contributionId) {
        if (contributionId == null || contributionId.isEmpty()) {
            return;
        }
        boolean changed = false;
        for (java.util.Iterator<Map.Entry<String, List<Entry>>> iterator = EXTENSION.entrySet().iterator();
                iterator.hasNext();) {
            Map.Entry<String, List<Entry>> mapEntry = iterator.next();
            if (mapEntry.getValue().removeIf(entry -> contributionId.equals(entry.contributionId()))) {
                changed = true;
            }
            if (mapEntry.getValue().isEmpty()) {
                iterator.remove();
            }
        }
        if (changed) {
            bumpVersion();
        }
    }

    private static List<Entry> activeEntries() {
        ArrayList<Entry> all = new ArrayList<>();
        all.addAll(BUILTIN.values());
        for (List<Entry> list : EXTENSION.values()) {
            for (Entry entry : list) {
                if (entry.active()) {
                    all.add(entry);
                }
            }
        }
        all.sort(order());
        return all;
    }

    private static List<Entry> applyReplacements(List<Entry> entries) {
        LinkedHashMap<String, Entry> highestByAdapterId = new LinkedHashMap<>();
        for (Entry entry : entries) {
            highestByAdapterId.putIfAbsent(entry.adapterId(), entry);
        }
        LinkedHashSet<String> suppressed = new LinkedHashSet<>();
        for (Entry entry : entries) {
            if (suppressed.contains(entry.adapterId())) {
                continue;
            }
            for (String target : entry.replacesAdapterIds()) {
                Entry targetEntry = highestByAdapterId.get(target);
                if (targetEntry != null && priorityOf(entry) >= priorityOf(targetEntry)) {
                    suppressed.add(target);
                }
            }
        }
        ArrayList<Entry> result = new ArrayList<>();
        for (Entry entry : entries) {
            if (!suppressed.contains(entry.adapterId())) {
                result.add(entry);
            }
        }
        return result;
    }

    private static long effectiveVersion() {
        return VERSION.get() * 31L + CreatureSpeciesRegistry.version() * 17L
                + CreatureCapabilityRegistry.version() * 13L
                + ExtensionRegistry.version() * 29L;
    }

    private static ResolvedCreatureAdapter cachedResolution(String cacheKey,
            java.util.function.Supplier<ResolvedCreatureAdapter> computation) {
        long currentVersion = effectiveVersion();
        CachedResolution cached = CACHE.get(cacheKey);
        if (cached != null && cached.effectiveVersion() == currentVersion) {
            RESOLVE_CACHE_HITS.incrementAndGet();
            return cached.resolved();
        }
        RESOLVE_COMPUTATIONS.incrementAndGet();
        ResolvedCreatureAdapter resolved = computation.get();
        CACHE.put(cacheKey, new CachedResolution(currentVersion, resolved));
        return resolved;
    }

    private static boolean matches(Entry entry, String queryId, boolean entityQuery, String speciesId,
            CreatureSpeciesSpec species, Set<String> queryEntities) {
        if (entry.speciesId().equals(queryId) || (speciesId != null && entry.speciesId().equals(speciesId))) {
            return true;
        }
        if (entityQuery && entry.entityTypeIds().contains(queryId)) {
            return true;
        }
        if (!queryEntities.isEmpty()) {
            for (String entityType : entry.entityTypeIds()) {
                if (queryEntities.contains(entityType)) {
                    return true;
                }
            }
        }
        if (speciesId != null && !entry.speciesId().isEmpty()
                && CreatureSpeciesRegistry.isAssignable(speciesId, entry.speciesId())) {
            return true;
        }
        return false;
    }

    private static ResolvedCreatureAdapter computeResolve(String queryRaw, boolean entityQuery) {
        String queryId = normalizeQuietly(queryRaw, entityQuery ? "entity type" : "species", false);
        if (queryId.isEmpty()) {
            return null;
        }
        String speciesId = null;
        CreatureSpeciesSpec species = null;
        LinkedHashSet<String> queryEntities = new LinkedHashSet<>();
        if (entityQuery) {
            queryEntities.add(queryId);
            Optional<String> resolved = CreatureSpeciesRegistry.resolveEntityType(queryId);
            if (resolved.isPresent()) {
                speciesId = resolved.get();
                species = CreatureSpeciesRegistry.get(speciesId);
                if (species != null) {
                    queryEntities.addAll(species.entityTypeIds());
                    queryEntities.add(species.id());
                }
            }
        } else {
            species = CreatureSpeciesRegistry.get(queryId);
            if (species != null) {
                speciesId = species.id();
                queryEntities.addAll(species.entityTypeIds());
                queryEntities.add(species.id());
            } else {
                Optional<String> resolved = CreatureSpeciesRegistry.resolveEntityType(queryId);
                if (resolved.isPresent()) {
                    speciesId = resolved.get();
                    species = CreatureSpeciesRegistry.get(speciesId);
                    if (species != null) {
                        queryEntities.addAll(species.entityTypeIds());
                        queryEntities.add(species.id());
                    }
                } else {
                    speciesId = queryId;
                    queryEntities.add(queryId);
                }
            }
        }

        List<Entry> active = applyReplacements(activeEntries());
        ArrayList<Entry> matched = new ArrayList<>();
        for (Entry entry : active) {
            if (matches(entry, queryId, entityQuery, speciesId, species, queryEntities)) {
                matched.add(entry);
            }
        }
        if (matched.isEmpty()) {
            return null;
        }
        matched.sort(order());
        if (speciesId == null) {
            speciesId = matched.get(0).speciesId();
            species = CreatureSpeciesRegistry.get(speciesId);
        }
        if (species == null) {
            try {
                LinkedHashSet<String> entityTypes = new LinkedHashSet<>();
                for (Entry entry : matched) {
                    entityTypes.addAll(entry.entityTypeIds());
                }
                if (entityQuery) {
                    entityTypes.add(queryId);
                }
                species = new CreatureSpeciesSpec(speciesId, entityTypes, Set.of(), "", Set.of(), Map.of());
            } catch (IllegalArgumentException ex) {
                return null;
            }
        }

        LinkedHashSet<String> rawCapabilities = new LinkedHashSet<>();
        LinkedHashSet<String> entityTypes = new LinkedHashSet<>(species.entityTypeIds());
        LinkedHashSet<String> blockedGenes = new LinkedHashSet<>();
        LinkedHashMap<String, String> parameters = new LinkedHashMap<>();
        LinkedHashMap<String, String> phenotypeParameters = new LinkedHashMap<>();
        ArrayList<CreatureAdapter> chain = new ArrayList<>();
        ArrayList<Contributor> contributors = new ArrayList<>();
        SpeciesAbilityAdapterSpec abilityAdapter = null;
        SpeciesAppearanceAdapterSpec appearanceAdapter = null;
        for (Entry entry : matched) {
            rawCapabilities.addAll(entry.capabilities());
            entityTypes.addAll(entry.entityTypeIds());
            chain.add(entry.adapter());
            contributors.add(new Contributor(entry.adapterId(), entry.speciesId(), entry.ownerModId(),
                    entry.extensionId(), entry.contributionId(), priorityOf(entry), entry.capabilities(),
                    entry.replacesAdapterIds()));
            if (abilityAdapter == null && entry.adapter().abilityAdapter() != null) {
                abilityAdapter = entry.adapter().abilityAdapter();
            }
            if (appearanceAdapter == null && entry.adapter().appearanceAdapter() != null) {
                appearanceAdapter = entry.adapter().appearanceAdapter();
            }
            if (entry.adapter().parameters() != null) {
                for (Map.Entry<String, String> parameter : entry.adapter().parameters().entrySet()) {
                    if (parameter.getKey() != null && parameter.getValue() != null) {
                        parameters.putIfAbsent(parameter.getKey(), parameter.getValue());
                    }
                }
            }
            if (entry.adapter().abilityAdapter() != null
                    && entry.adapter().abilityAdapter().parameters() != null) {
                for (Map.Entry<String, String> parameter : entry.adapter().abilityAdapter().parameters().entrySet()) {
                    if (parameter.getKey() != null && parameter.getValue() != null) {
                        parameters.putIfAbsent(parameter.getKey(), parameter.getValue());
                    }
                }
            }
            if (entry.adapter().blockedGenes() != null) {
                for (String gene : entry.adapter().blockedGenes()) {
                    if (gene != null && !gene.isBlank()) {
                        String normalized = normalizeGene(gene);
                        blockedGenes.add(normalized.indexOf(':') >= 0 ? normalized : "genecore:" + normalized);
                    }
                }
            }
            if (entry.adapter().phenotypeParameters(speciesId) != null) {
                for (Map.Entry<String, String> parameter : entry.adapter().phenotypeParameters(speciesId).entrySet()) {
                    if (parameter.getKey() != null && parameter.getValue() != null) {
                        phenotypeParameters.putIfAbsent(parameter.getKey(), parameter.getValue());
                    }
                }
            }
        }
        Set<String> capabilities = CreatureCapabilityRegistry.expand(rawCapabilities);
        Entry primary = matched.get(0);
        return new ResolvedCreatureAdapter(species.id(), queryId, species,
                Collections.unmodifiableSet(entityTypes), capabilities, primary.adapterId(), primary.ownerModId(),
                primary.extensionId(), primary.contributionId(), primary.adapter(),
                List.copyOf(chain), List.copyOf(contributors), abilityAdapter, appearanceAdapter,
                Collections.unmodifiableMap(parameters), Collections.unmodifiableSet(blockedGenes),
                Collections.unmodifiableMap(phenotypeParameters));
    }

    private static String normalizeGene(String geneId) {
        try {
            return GeneDefinition.normalize(geneId);
        } catch (RuntimeException ex) {
            return geneId == null ? "" : geneId.trim().toLowerCase(Locale.ROOT);
        }
    }

    public static ResolvedCreatureAdapter resolveByEntityType(String entityTypeId) {
        if (entityTypeId == null || entityTypeId.isBlank()) {
            return null;
        }
        String key = "entity:" + entityTypeId.trim().toLowerCase(Locale.ROOT);
        return cachedResolution(key, () -> computeResolve(entityTypeId, true));
    }

    public static ResolvedCreatureAdapter resolveBySpecies(String speciesId) {
        if (speciesId == null || speciesId.isBlank()) {
            return null;
        }
        String key = "species:" + speciesId.trim().toLowerCase(Locale.ROOT);
        return cachedResolution(key, () -> computeResolve(speciesId, false));
    }

    public static Optional<ResolvedCreatureAdapter> find(String speciesOrEntityType) {
        if (speciesOrEntityType == null || speciesOrEntityType.isBlank()) {
            return Optional.empty();
        }
        ResolvedCreatureAdapter resolved = resolveBySpecies(speciesOrEntityType);
        if (resolved == null) {
            resolved = resolveByEntityType(speciesOrEntityType);
        }
        return Optional.ofNullable(resolved);
    }

    public static SpeciesAbilityAdapterSpec abilityAdapterFor(String speciesId) {
        ResolvedCreatureAdapter resolved = resolveBySpecies(speciesId);
        return resolved == null ? null : resolved.abilityAdapter();
    }

    public static SpeciesAppearanceAdapterSpec appearanceAdapterFor(String entityOrSpeciesId) {
        ResolvedCreatureAdapter resolved = resolveBySpecies(entityOrSpeciesId);
        if (resolved == null) {
            resolved = resolveByEntityType(entityOrSpeciesId);
        }
        return resolved == null ? null : resolved.appearanceAdapter();
    }

    public static Map<String, String> parametersFor(String speciesId) {
        ResolvedCreatureAdapter resolved = resolveBySpecies(speciesId);
        return resolved == null ? Map.of() : resolved.parameters();
    }

    public static Map<String, String> phenotypeParametersFor(String speciesId) {
        ResolvedCreatureAdapter resolved = resolveBySpecies(speciesId);
        return resolved == null ? Map.of() : resolved.phenotypeParameters();
    }

    /** Returns a non-empty rejection detail when an active adapter blocks a gene, otherwise empty. */
    public static String geneAdapterRejection(String speciesOrEntity, String geneId, GeneDefinition definition) {
        ResolvedCreatureAdapter resolved = resolveBySpecies(speciesOrEntity);
        if (resolved == null) {
            resolved = resolveByEntityType(speciesOrEntity);
        }
        if (resolved == null) {
            return "";
        }
        String normalized = normalizeGene(geneId);
        for (int i = 0; i < resolved.adapterChain().size(); i++) {
            CreatureAdapter adapter = resolved.adapterChain().get(i);
            if (adapter.blockedGenes() != null) {
                for (String blocked : adapter.blockedGenes()) {
                    if (blocked != null && normalizeGene(blocked).equals(normalized)) {
                        return "adapter " + resolved.contributors().get(i).adapterId() + " blocks gene " + normalized;
                    }
                }
            }
            if (definition != null && !adapter.acceptsGene(resolved.speciesId(), normalized, definition)) {
                return "adapter " + resolved.contributors().get(i).adapterId() + " rejected gene " + normalized;
            }
        }
        return "";
    }

    public static synchronized List<Entry> entries(String speciesOrEntityType) {
        String id = normalizeQuietly(speciesOrEntityType, "species", false);
        if (id.isEmpty()) {
            return List.of();
        }
        ResolvedCreatureAdapter resolved = resolveBySpecies(id);
        if (resolved == null) {
            resolved = resolveByEntityType(id);
        }
        if (resolved == null) {
            return List.of();
        }
        ArrayList<Entry> out = new ArrayList<>();
        for (Contributor contributor : resolved.contributors()) {
            out.add(new Entry(contributor.adapterId(), contributor.speciesId(), Set.of(), contributor.capabilities(),
                    contributor.replacesAdapterIds(), contributor.priority(), contributor.ownerModId(),
                    contributor.extensionId(), contributor.contributionId(), resolved.adapter(), false));
        }
        return List.copyOf(out);
    }

    public static synchronized List<Entry> allActive() {
        ArrayList<Entry> out = new ArrayList<>();
        out.addAll(BUILTIN.values());
        for (List<Entry> list : EXTENSION.values()) {
            for (Entry entry : list) {
                if (entry.active()) {
                    out.add(entry);
                }
            }
        }
        out.sort(order());
        return List.copyOf(out);
    }

    public static long resolveComputations() {
        return RESOLVE_COMPUTATIONS.get();
    }

    public static long resolveCacheHits() {
        return RESOLVE_CACHE_HITS.get();
    }

    public static long version() {
        return VERSION.get();
    }

    public static synchronized void resetExtensionsForTesting() {
        EXTENSION.clear();
        bumpVersion();
    }

    public static synchronized Snapshot snapshotState() {
        Map<String, List<Entry>> copy = new LinkedHashMap<>();
        for (Map.Entry<String, List<Entry>> entry : EXTENSION.entrySet()) {
            copy.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        }
        return new Snapshot(copy, VERSION.get());
    }

    public static synchronized void restoreState(Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        EXTENSION.clear();
        for (Map.Entry<String, List<Entry>> entry : snapshot.entries.entrySet()) {
            EXTENSION.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        }
        VERSION.set(snapshot.version);
        CACHE.clear();
    }

    public static final class Snapshot {
        private final Map<String, List<Entry>> entries;
        private final long version;

        private Snapshot(Map<String, List<Entry>> entries, long version) {
            this.entries = entries;
            this.version = version;
        }
    }
}
