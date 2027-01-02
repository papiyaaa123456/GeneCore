package com.genecore.foundation.gene;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.genecore.api.GenePatch;
import com.genecore.foundation.core.GeneCategory;
import com.genecore.foundation.core.GeneEffect;
import com.genecore.foundation.core.ProductionCapability;
import com.genecore.foundation.expression.ExpressionCache;
import com.genecore.foundation.extension.ContributionRegistry;
import com.genecore.foundation.phenotype.PhenotypeCache;

/**
 * Single authoritative gene definition registry with Stage 04 layered contributions.
 *
 * <p>Core and external base definitions are immutable baselines. Addon replacements, patches,
 * disable flags and additive effects are stored as independently tracked layers bound to a
 * {@link ContributionRegistry} contribution. The effective definition is recomputed from baseline
 * plus active layers, so disabling or uninstalling one extension only removes its own layer and
 * never erases another addon's modification. Every effective state change bumps {@link #version()}
 * and clears expression and phenotype caches, including {@link #enableGene(String)} and
 * {@link #resetExtensions()}.</p>
 */
public final class GeneRegistry {
    private static final Map<String, GeneDefinition> BASE_DEFINITIONS = new LinkedHashMap<>();
    private static final Map<String, GeneDefinition> DEFINITIONS = new LinkedHashMap<>();
    private static final Map<String, GeneDefinition> CORE_BASELINE = new LinkedHashMap<>();
    private static final Set<String> EXTERNAL_IDS = new LinkedHashSet<>();
    private static final Set<String> DISABLED_IDS = new LinkedHashSet<>();
    private static final Map<String, String> GENE_OWNERS = new LinkedHashMap<>();

    private static final Map<String, String> EXTERNAL_CONTRIBUTIONS = new LinkedHashMap<>();
    private static final Map<String, String> EXTERNAL_EXTENSIONS = new LinkedHashMap<>();
    private static final Map<String, String> EXTERNAL_OWNERS = new LinkedHashMap<>();
    private static final List<Layer> LAYERS = new ArrayList<>();

    private static long layerSequence = 0L;
    private static volatile Runnable bootstrapper;
    private static volatile boolean bootstrapping;
    private static volatile boolean bootstrapped;
    private static volatile boolean frozen;
    private static volatile long version = 1L;

    static {
        ContributionRegistry.registerCleanupHook(GeneRegistry::removeExtension);
        ContributionRegistry.registerContributionCleanupHook(GeneRegistry::removeContribution);
        ContributionRegistry.registerChangeListener(GeneRegistry::refreshFromContributions);
    }

    private enum LayerKind {
        REPLACE,
        PATCH,
        DISABLE
    }

    private static final class Layer {
        private final long sequence;
        private final String geneId;
        private final String owner;
        private final String extensionId;
        private final String contributionId;
        private final int priority;
        private final LayerKind kind;
        private final GeneDefinition replacement;
        private final GenePatch patch;
        private final String replaceScope;

        private Layer(long sequence, String geneId, String owner, String extensionId,
                String contributionId, int priority, LayerKind kind, GeneDefinition replacement,
                GenePatch patch, String replaceScope) {
            this.sequence = sequence;
            this.geneId = geneId;
            this.owner = owner == null ? "" : owner;
            this.extensionId = extensionId == null ? "" : extensionId;
            this.contributionId = contributionId == null ? "" : contributionId;
            this.priority = priority;
            this.kind = kind;
            this.replacement = replacement;
            this.patch = patch;
            this.replaceScope = replaceScope == null ? "" : replaceScope;
        }

        private boolean active() {
            if (!contributionId.isEmpty()) {
                return ContributionRegistry.isActive(contributionId);
            }
            if (!extensionId.isEmpty()) {
                return com.genecore.foundation.extension.ExtensionRegistry.isActive(extensionId);
            }
            return true;
        }
    }

    private GeneRegistry() {
    }

    public static synchronized void setBootstrapper(Runnable bootstrap) {
        if (bootstrapper == null) {
            bootstrapper = bootstrap;
        }
    }

    public static synchronized boolean isBootstrapped() {
        return bootstrapped;
    }

    private static void ensureBootstrapped() {
        Runnable step;
        synchronized (GeneRegistry.class) {
            if (bootstrapped || bootstrapping) {
                return;
            }
            step = bootstrapper;
            if (step == null) {
                return;
            }
            bootstrapping = true;
        }
        try {
            step.run();
        } finally {
            synchronized (GeneRegistry.class) {
                bootstrapping = false;
                bootstrapped = true;
                if (CORE_BASELINE.isEmpty()) {
                    CORE_BASELINE.putAll(DEFINITIONS);
                }
                BASE_DEFINITIONS.putAll(CORE_BASELINE);
                DEFINITIONS.clear();
                DEFINITIONS.putAll(BASE_DEFINITIONS);
            }
        }
    }

    /** Registers (or replaces during bootstrap) a core gene definition. */
    public static synchronized void register(GeneDefinition definition) {
        if (definition == null || definition.id().isEmpty()) {
            return;
        }
        if (frozen && !bootstrapping) {
            throw new IllegalStateException("gene registry is frozen; cannot register " + definition.id());
        }
        GeneDefinition previous = BASE_DEFINITIONS.put(definition.id(), definition);
        if (bootstrapping) {
            DEFINITIONS.put(definition.id(), definition);
        } else {
            recompute();
        }
        if (!definition.equals(previous)) {
            touch();
        }
    }

    /** Registers an unowned external base gene (legacy direct API, always active). */
    public static synchronized boolean registerExternal(GeneDefinition definition) {
        return registerExternalContribution(definition, "external", "", "", 0);
    }

    /**
     * Registers an addon-owned base gene tied to one ledger contribution. Disabling or uninstalling
     * the owning extension hides/removes the base gene and leaves all other genes untouched.
     */
    public static synchronized boolean registerExternalContribution(GeneDefinition definition,
            String owner, String extensionId, String contributionId, int priority) {
        ensureBootstrapped();
        if (frozen || definition == null || definition.id().isEmpty() || definition.id().indexOf(':') < 0) {
            return false;
        }
        if (definition.id().startsWith("genecore:") || BASE_DEFINITIONS.containsKey(definition.id())) {
            return false;
        }
        BASE_DEFINITIONS.put(definition.id(), definition);
        EXTERNAL_IDS.add(definition.id());
        if (owner != null && !owner.isBlank()) {
            EXTERNAL_OWNERS.put(definition.id(), owner);
        }
        if (extensionId != null && !extensionId.isBlank()) {
            EXTERNAL_EXTENSIONS.put(definition.id(), extensionId);
        }
        if (contributionId != null && !contributionId.isBlank()) {
            EXTERNAL_CONTRIBUTIONS.put(definition.id(), contributionId);
        }
        recompute();
        touch();
        return true;
    }

    /** Stage 03 compatible direct replace; creates a reversible legacy layer. */
    public static synchronized boolean replaceDefinition(String geneId, GeneDefinition definition,
            String owner, boolean allowCore) {
        return replaceDefinition(geneId, definition, owner, allowCore, "", "", 0);
    }

    /** Stage 04 ledger-bound replace; reversible independently of other layers. */
    public static synchronized boolean replaceDefinition(String geneId, GeneDefinition definition,
            String owner, boolean allowCore, String extensionId, String contributionId, int priority) {
        ensureBootstrapped();
        if (frozen || definition == null) {
            return false;
        }
        String normalized = normalize(geneId);
        if (normalized.isEmpty() || !BASE_DEFINITIONS.containsKey(normalized)
                || !definition.id().equals(normalized)) {
            return false;
        }
        if (CORE_BASELINE.containsKey(normalized) && !allowCore) {
            return false;
        }
        if (owner == null || owner.isBlank() || owner.equals("genecore") || owner.equals("minecraft")) {
            return false;
        }
        long seq = ++layerSequence;
        ArrayList<String> stale = new ArrayList<>();
        if (!extensionId.isEmpty()) {
            java.util.Iterator<Layer> iterator = LAYERS.iterator();
            while (iterator.hasNext()) {
                Layer existing = iterator.next();
                if (existing.geneId.equals(normalized) && existing.extensionId.equals(extensionId)
                        && existing.kind == LayerKind.REPLACE && "replace".equals(existing.replaceScope)) {
                    if (!existing.contributionId.isEmpty()) {
                        stale.add(existing.contributionId);
                    }
                    iterator.remove();
                }
            }
        }
        LAYERS.add(new Layer(seq, normalized, owner, extensionId, contributionId, priority,
                LayerKind.REPLACE, definition, null, "replace"));
        recompute();
        touch();
        for (String old : stale) {
            if (!old.equals(contributionId)) {
                ContributionRegistry.uninstallContribution(old);
            }
        }
        return true;
    }

    /** Stage 03 compatible direct patch; creates a reversible legacy layer. */
    public static synchronized boolean patchDefinition(String geneId, GenePatch patch, String owner,
            boolean allowCore) {
        return patchDefinition(geneId, patch, owner, allowCore, "", "", 0);
    }

    /** Stage 04 ledger-bound patch; reversible independently of other layers. */
    public static synchronized boolean patchDefinition(String geneId, GenePatch patch, String owner,
            boolean allowCore, String extensionId, String contributionId, int priority) {
        ensureBootstrapped();
        if (frozen || patch == null) {
            return false;
        }
        String normalized = normalize(geneId);
        if (normalized.isEmpty() || !BASE_DEFINITIONS.containsKey(normalized)) {
            return false;
        }
        if (!patch.geneId().isEmpty() && !normalize(patch.geneId()).equals(normalized)) {
            return false;
        }
        if (CORE_BASELINE.containsKey(normalized) && !allowCore) {
            return false;
        }
        if (owner == null || owner.isBlank() || owner.equals("genecore") || owner.equals("minecraft")) {
            return false;
        }
        long seq = ++layerSequence;
        ArrayList<String> stale = new ArrayList<>();
        if (!extensionId.isEmpty()) {
            java.util.Iterator<Layer> iterator = LAYERS.iterator();
            while (iterator.hasNext()) {
                Layer existing = iterator.next();
                if (existing.geneId.equals(normalized) && existing.extensionId.equals(extensionId)
                        && existing.kind == LayerKind.PATCH && "patch".equals(existing.replaceScope)) {
                    if (!existing.contributionId.isEmpty()) {
                        stale.add(existing.contributionId);
                    }
                    iterator.remove();
                }
            }
        }
        LAYERS.add(new Layer(seq, normalized, owner, extensionId, contributionId, priority,
                LayerKind.PATCH, null, patch, "patch"));
        recompute();
        touch();
        for (String old : stale) {
            if (!old.equals(contributionId)) {
                ContributionRegistry.uninstallContribution(old);
            }
        }
        return true;
    }

    /** Stage 03 compatible direct disable; creates a reversible disable layer. */
    public static synchronized boolean disableGene(String geneId, String owner) {
        return disableGene(geneId, owner, "", "", 0);
    }

    /** Stage 04 ledger-bound disable; reversible independently of other layers. */
    public static synchronized boolean disableGene(String geneId, String owner, String extensionId,
            String contributionId, int priority) {
        ensureBootstrapped();
        if (frozen || owner == null || owner.isBlank() || owner.equals("genecore")
                || owner.equals("minecraft")) {
            return false;
        }
        String normalized = normalize(geneId);
        if (normalized.isEmpty() || !BASE_DEFINITIONS.containsKey(normalized)) {
            return false;
        }
        for (Layer existing : LAYERS) {
            if (!existing.geneId.equals(normalized) || existing.kind != LayerKind.DISABLE) {
                continue;
            }
            if (!extensionId.isEmpty()) {
                if (extensionId.equals(existing.extensionId)) {
                    return false;
                }
            } else if (existing.extensionId.isEmpty() && existing.owner.equals(owner)) {
                return false;
            }
        }
        long seq = ++layerSequence;
        LAYERS.add(new Layer(seq, normalized, owner, extensionId, contributionId, priority,
                LayerKind.DISABLE, null, null, "disable"));
        recompute();
        touch();
        return true;
    }

    /**
     * Removes all disable layers for a gene, physically recomputes the effective definition and
     * uninstalls the corresponding ledger contributions so ledger and layers never diverge.
     */
    public static synchronized boolean enableGene(String geneId) {
        ensureBootstrapped();
        if (frozen) {
            return false;
        }
        String normalized = normalize(geneId);
        ArrayList<String> removedContributions = new ArrayList<>();
        java.util.Iterator<Layer> iterator = LAYERS.iterator();
        boolean removed = false;
        while (iterator.hasNext()) {
            Layer layer = iterator.next();
            if (layer.geneId.equals(normalized) && layer.kind == LayerKind.DISABLE) {
                iterator.remove();
                removed = true;
                if (!layer.contributionId.isEmpty()) {
                    removedContributions.add(layer.contributionId);
                }
            }
        }
        if (!removed) {
            return false;
        }
        recompute();
        touch();
        for (String contributionId : removedContributions) {
            ContributionRegistry.uninstallContribution(contributionId);
        }
        return true;
    }

    public static synchronized boolean isDisabled(String geneId) {
        return DISABLED_IDS.contains(normalize(geneId));
    }

    public static synchronized String ownerOf(String geneId) {
        return GENE_OWNERS.get(normalize(geneId));
    }

    public static synchronized boolean isCoreGene(String geneId) {
        ensureBootstrapped();
        return CORE_BASELINE.containsKey(normalize(geneId));
    }

    /** Legacy additive effect API; recorded as a reversible legacy patch layer. */
    public static synchronized boolean addEffectsAdditive(String geneId, List<GeneEffect> extra) {
        return addEffectsLayer(geneId, extra, "direct", "", "", 0);
    }

    /** Stage 04 ledger-bound additive effect contribution. */
    public static synchronized boolean addEffectsContribution(String geneId, List<GeneEffect> extra,
            String owner, String extensionId, String contributionId, int priority) {
        return addEffectsLayer(geneId, extra, owner, extensionId, contributionId, priority);
    }

    private static boolean addEffectsLayer(String geneId, List<GeneEffect> extra, String owner,
            String extensionId, String contributionId, int priority) {
        ensureBootstrapped();
        if (frozen) {
            return false;
        }
        String normalized = normalize(geneId);
        if (!BASE_DEFINITIONS.containsKey(normalized)) {
            return false;
        }
        if (extra == null || extra.isEmpty()) {
            return true;
        }
        GenePatch.Builder builder = GenePatch.builder(normalized);
        boolean added = false;
        for (GeneEffect effect : extra) {
            if (effect != null) {
                builder.addEffect(effect.kind().name(), effect.target(), effect.amount(), effect.note());
                added = true;
            }
        }
        if (!added) {
            return true;
        }
        long seq = ++layerSequence;
        String scope = contributionId.isEmpty() ? "effect:legacy:" + seq : "effect:" + contributionId;
        LAYERS.add(new Layer(seq, normalized, owner == null || owner.isBlank() ? "direct" : owner,
                extensionId, contributionId, priority, LayerKind.PATCH, null, builder.build(), scope));
        recompute();
        touch();
        return true;
    }

    private static boolean isExternalBaseActive(String geneId) {
        if (!EXTERNAL_IDS.contains(geneId)) {
            return true;
        }
        String contribution = EXTERNAL_CONTRIBUTIONS.get(geneId);
        if (contribution != null && !contribution.isEmpty()) {
            return ContributionRegistry.isActive(contribution);
        }
        String extension = EXTERNAL_EXTENSIONS.get(geneId);
        if (extension != null && !extension.isEmpty()) {
            return com.genecore.foundation.extension.ExtensionRegistry.isActive(extension);
        }
        return true;
    }

    private static final Comparator<Layer> REPLACE_ORDER = Comparator
            .comparingInt((Layer l) -> l.priority).reversed()
            .thenComparing(l -> l.extensionId)
            .thenComparingLong(l -> l.sequence);

    private static final Comparator<Layer> PATCH_ORDER = Comparator
            .comparingInt((Layer l) -> l.priority)
            .thenComparing(l -> l.extensionId)
            .thenComparingLong(l -> l.sequence);

    private static void recompute() {
        Map<String, List<Layer>> byGene = new LinkedHashMap<>();
        for (Layer layer : LAYERS) {
            if (layer.active()) {
                byGene.computeIfAbsent(layer.geneId, ignored -> new ArrayList<>()).add(layer);
            }
        }
        Map<String, GeneDefinition> next = new LinkedHashMap<>();
        Set<String> disabled = new LinkedHashSet<>();
        Map<String, String> owners = new LinkedHashMap<>();
        Set<String> knownBaseIds = new LinkedHashSet<>(BASE_DEFINITIONS.keySet());
        for (Map.Entry<String, GeneDefinition> baseEntry : BASE_DEFINITIONS.entrySet()) {
            String id = baseEntry.getKey();
            if (!isExternalBaseActive(id)) {
                continue;
            }
            GeneDefinition current = baseEntry.getValue();
            List<Layer> activeLayers = byGene.getOrDefault(id, List.of());
            Layer bestReplace = null;
            for (Layer layer : activeLayers) {
                if (layer.kind == LayerKind.REPLACE
                        && (bestReplace == null || REPLACE_ORDER.compare(layer, bestReplace) < 0)) {
                    bestReplace = layer;
                }
            }
            if (bestReplace != null && bestReplace.replacement != null) {
                current = bestReplace.replacement;
            }
            List<Layer> patches = new ArrayList<>();
            Layer lastDisable = null;
            for (Layer layer : activeLayers) {
                if (layer.kind == LayerKind.PATCH) {
                    patches.add(layer);
                } else if (layer.kind == LayerKind.DISABLE) {
                    if (lastDisable == null || layer.sequence > lastDisable.sequence) {
                        lastDisable = layer;
                    }
                }
            }
            patches.sort(PATCH_ORDER);
            String lastOwner = null;
            if (bestReplace != null) {
                lastOwner = bestReplace.owner;
            }
            String externalOwner = EXTERNAL_OWNERS.get(id);
            if (lastOwner == null && externalOwner != null) {
                lastOwner = externalOwner;
            }
            for (Layer patchLayer : patches) {
                if (patchLayer.patch != null) {
                    current = applyPatch(current, patchLayer.patch, knownBaseIds);
                    if (!patchLayer.owner.isEmpty()) {
                        lastOwner = patchLayer.owner;
                    }
                }
            }
            if (lastDisable != null) {
                disabled.add(id);
                if (!lastDisable.owner.isEmpty()) {
                    lastOwner = lastDisable.owner;
                }
            }
            next.put(id, current);
            if (lastOwner != null) {
                owners.put(id, lastOwner);
            }
        }
        DEFINITIONS.clear();
        DEFINITIONS.putAll(next);
        DISABLED_IDS.clear();
        DISABLED_IDS.addAll(disabled);
        GENE_OWNERS.clear();
        GENE_OWNERS.putAll(owners);
    }

    private static GeneDefinition applyPatch(GeneDefinition old, GenePatch patch, Set<String> knownIds) {
        String normalized = old.id();
        GeneCategory category = patch.category() == null ? old.category()
                : GeneCategory.fromLegacyName(patch.category());
        String source = patch.sourceSpecies() == null ? old.sourceSpecies() : patch.sourceSpecies();
        Set<String> compatible = new LinkedHashSet<>(old.compatibleSpecies());
        if (!patch.removeCompatibleSpecies().isEmpty()) {
            compatible.removeAll(patch.removeCompatibleSpecies());
        }
        compatible.addAll(patch.addCompatibleSpecies());
        Set<String> conflicts = new LinkedHashSet<>(old.conflicts());
        if (!patch.removeConflicts().isEmpty()) {
            conflicts.removeAll(patch.removeConflicts());
        }
        for (String conflict : patch.addConflicts()) {
            if (conflict == null || conflict.isBlank()) {
                continue;
            }
            String normalizedConflict = normalize(conflict);
            if (!normalizedConflict.equals(normalized) && knownIds.contains(normalizedConflict)) {
                conflicts.add(normalizedConflict);
            }
        }
        boolean mutationOnly = old.mutationOnly();
        if (patch.mutationOnly() != null) {
            mutationOnly = Boolean.parseBoolean(patch.mutationOnly());
        }
        int bandSize = patch.bandSize() == null ? old.bandSize() : patch.bandSize();
        int bandColor = patch.bandColor() == null ? old.bandColor() : patch.bandColor();
        GeneMetadata metadata = old.metadata();
        List<GeneEffect> effects = new ArrayList<>(metadata.effects());
        for (com.genecore.api.GeneSpec.EffectSpec effect : patch.addEffects()) {
            effects.add(GeneEffect.of(effect.kind(), effect.target(), effect.amount(), effect.note()));
        }
        List<String> traits = new ArrayList<>(metadata.appearanceTraits());
        if (!patch.removeAppearanceTraits().isEmpty()) {
            traits.removeAll(patch.removeAppearanceTraits());
        }
        for (String trait : patch.addAppearanceTraits()) {
            if (trait != null && !trait.isBlank() && !traits.contains(trait)) {
                traits.add(trait);
            }
        }
        List<ProductionCapability> production = new ArrayList<>(metadata.production());
        for (com.genecore.api.GeneSpec.ProductionSpec spec : patch.addProduction()) {
            production.add(new ProductionCapability(spec.id(), normalized, spec.proteinId(),
                    spec.outputItemId(), spec.outputCount(), spec.cycleTicks(), spec.nutrientCost(),
                    spec.environmentRequirementId()));
        }
        GeneMetadata updated = new GeneMetadata(metadata.mutationCandidate(), effects, traits,
                production, metadata.environment());
        return new GeneDefinition(normalized, source, category, compatible, conflicts, bandSize,
                bandColor, mutationOnly, updated);
    }

    /** Physical cleanup called by {@link ContributionRegistry#purgeExtension(String)}. */
    public static synchronized void removeExtension(String extensionId) {
        if (extensionId == null || extensionId.isEmpty()) {
            return;
        }
        boolean changed = LAYERS.removeIf(layer -> layer.extensionId.equals(extensionId));
        ArrayList<String> removedGenes = new ArrayList<>();
        for (Map.Entry<String, String> entry : new ArrayList<>(EXTERNAL_EXTENSIONS.entrySet())) {
            if (extensionId.equals(entry.getValue())) {
                removedGenes.add(entry.getKey());
            }
        }
        for (String geneId : removedGenes) {
            BASE_DEFINITIONS.remove(geneId);
            EXTERNAL_IDS.remove(geneId);
            EXTERNAL_CONTRIBUTIONS.remove(geneId);
            EXTERNAL_EXTENSIONS.remove(geneId);
            EXTERNAL_OWNERS.remove(geneId);
            changed = true;
        }
        if (changed) {
            recompute();
            touch();
        }
    }

    /** Physical cleanup called when a single contribution is uninstalled. */
    public static synchronized void removeContribution(String contributionId) {
        if (contributionId == null || contributionId.isEmpty()) {
            return;
        }
        boolean changed = LAYERS.removeIf(layer -> layer.contributionId.equals(contributionId));
        java.util.Iterator<Map.Entry<String, String>> external = EXTERNAL_CONTRIBUTIONS.entrySet().iterator();
        while (external.hasNext()) {
            Map.Entry<String, String> entry = external.next();
            if (contributionId.equals(entry.getValue())) {
                String geneId = entry.getKey();
                external.remove();
                BASE_DEFINITIONS.remove(geneId);
                EXTERNAL_IDS.remove(geneId);
                EXTERNAL_EXTENSIONS.remove(geneId);
                EXTERNAL_OWNERS.remove(geneId);
                changed = true;
            }
        }
        if (changed) {
            recompute();
            touch();
        }
    }

    /** True when the gene exists as a base definition, even while hidden by a disable layer. */
    public static synchronized boolean isKnownGene(String geneId) {
        ensureBootstrapped();
        String normalized = normalize(geneId);
        return !normalized.isEmpty() && BASE_DEFINITIONS.containsKey(normalized);
    }

    private static synchronized void refreshFromContributions() {
        if (!bootstrapped) {
            return;
        }
        boolean sensitive = !EXTERNAL_EXTENSIONS.isEmpty() || !EXTERNAL_CONTRIBUTIONS.isEmpty();
        if (!sensitive) {
            for (Layer layer : LAYERS) {
                if (!layer.contributionId.isEmpty() || !layer.extensionId.isEmpty()) {
                    sensitive = true;
                    break;
                }
            }
        }
        if (!sensitive) {
            return;
        }
        recompute();
        touch();
    }

    private static void touch() {
        version++;
        ExpressionCache.shared().clear();
        PhenotypeCache.shared().clear();
    }

    public static synchronized Map<String, GeneDefinition> coreSnapshot() {
        ensureBootstrapped();
        Map<String, GeneDefinition> snapshot = new LinkedHashMap<>();
        for (Map.Entry<String, GeneDefinition> entry : DEFINITIONS.entrySet()) {
            if (!EXTERNAL_IDS.contains(entry.getKey()) && !DISABLED_IDS.contains(entry.getKey())) {
                snapshot.put(entry.getKey(), entry.getValue());
            }
        }
        return Collections.unmodifiableMap(snapshot);
    }

    /** Ids registered through external gene contribution APIs that are currently active. */
    public static synchronized List<String> externalIds() {
        ensureBootstrapped();
        ArrayList<String> active = new ArrayList<>();
        for (String id : EXTERNAL_IDS) {
            if (isExternalBaseActive(id)) {
                active.add(id);
            }
        }
        return List.copyOf(active);
    }

    public static synchronized long version() {
        return version;
    }

    public static synchronized boolean isFrozen() {
        return frozen;
    }

    public static synchronized void freeze() {
        ensureBootstrapped();
        frozen = true;
    }

    public static synchronized void resetExtensions() {
        ensureBootstrapped();
        BASE_DEFINITIONS.clear();
        BASE_DEFINITIONS.putAll(CORE_BASELINE);
        DEFINITIONS.clear();
        DEFINITIONS.putAll(CORE_BASELINE);
        EXTERNAL_IDS.clear();
        EXTERNAL_CONTRIBUTIONS.clear();
        EXTERNAL_EXTENSIONS.clear();
        EXTERNAL_OWNERS.clear();
        LAYERS.clear();
        DISABLED_IDS.clear();
        GENE_OWNERS.clear();
        frozen = false;
        touch();
    }

    /** Atomic distinct snapshot of the full registry state used to roll back a failed addon commit. */
    public record Snapshot(Map<String, GeneDefinition> definitions,
            Map<String, GeneDefinition> baseDefinitions,
            Set<String> externalIds,
            Set<String> disabledIds,
            Map<String, String> owners,
            List<Object> opaqueLayers,
            Map<String, String> externalContributions,
            Map<String, String> externalExtensions,
            Map<String, String> externalOwners,
            long version,
            boolean frozen) {
        public Snapshot {
            definitions = Collections.unmodifiableMap(new LinkedHashMap<>(definitions));
            baseDefinitions = Collections.unmodifiableMap(new LinkedHashMap<>(baseDefinitions));
            externalIds = Collections.unmodifiableSet(new LinkedHashSet<>(externalIds));
            disabledIds = Collections.unmodifiableSet(new LinkedHashSet<>(disabledIds));
            owners = Collections.unmodifiableMap(new LinkedHashMap<>(owners));
            opaqueLayers = Collections.unmodifiableList(new ArrayList<>(opaqueLayers));
            externalContributions = Collections.unmodifiableMap(new LinkedHashMap<>(externalContributions));
            externalExtensions = Collections.unmodifiableMap(new LinkedHashMap<>(externalExtensions));
            externalOwners = Collections.unmodifiableMap(new LinkedHashMap<>(externalOwners));
        }
    }

    public static synchronized Snapshot snapshotState() {
        ensureBootstrapped();
        return new Snapshot(new LinkedHashMap<>(DEFINITIONS), new LinkedHashMap<>(BASE_DEFINITIONS),
                new LinkedHashSet<>(EXTERNAL_IDS), new LinkedHashSet<>(DISABLED_IDS),
                new LinkedHashMap<>(GENE_OWNERS), new ArrayList<>(LAYERS),
                new LinkedHashMap<>(EXTERNAL_CONTRIBUTIONS),
                new LinkedHashMap<>(EXTERNAL_EXTENSIONS), new LinkedHashMap<>(EXTERNAL_OWNERS),
                version, frozen);
    }

    @SuppressWarnings("unchecked")
    public static synchronized void restoreState(Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        DEFINITIONS.clear();
        DEFINITIONS.putAll(snapshot.definitions());
        BASE_DEFINITIONS.clear();
        BASE_DEFINITIONS.putAll(snapshot.baseDefinitions());
        EXTERNAL_IDS.clear();
        EXTERNAL_IDS.addAll(snapshot.externalIds());
        DISABLED_IDS.clear();
        DISABLED_IDS.addAll(snapshot.disabledIds());
        GENE_OWNERS.clear();
        GENE_OWNERS.putAll(snapshot.owners());
        LAYERS.clear();
        for (Object layer : snapshot.opaqueLayers()) {
            LAYERS.add((Layer) layer);
        }
        EXTERNAL_CONTRIBUTIONS.clear();
        EXTERNAL_CONTRIBUTIONS.putAll(snapshot.externalContributions());
        EXTERNAL_EXTENSIONS.clear();
        EXTERNAL_EXTENSIONS.putAll(snapshot.externalExtensions());
        EXTERNAL_OWNERS.clear();
        EXTERNAL_OWNERS.putAll(snapshot.externalOwners());
        version = snapshot.version();
        frozen = snapshot.frozen();
        ExpressionCache.shared().clear();
        PhenotypeCache.shared().clear();
    }

    public static String normalize(String id) {
        return GeneDefinition.normalize(id);
    }

    public static synchronized int size() {
        ensureBootstrapped();
        int count = 0;
        for (String id : DEFINITIONS.keySet()) {
            if (!DISABLED_IDS.contains(id)) {
                count++;
            }
        }
        return count;
    }

    public static synchronized GeneDefinition get(String id) {
        ensureBootstrapped();
        if (id == null) {
            return null;
        }
        String normalized = normalize(id);
        if (DISABLED_IDS.contains(normalized)) {
            return null;
        }
        return DEFINITIONS.get(normalized);
    }

    public static boolean exists(String id) {
        return get(id) != null;
    }

    public static GeneDefinition require(String id) {
        GeneDefinition definition = get(id);
        if (definition == null) {
            throw new IllegalArgumentException("Unknown gene id: " + id);
        }
        return definition;
    }

    public static synchronized Collection<GeneDefinition> all() {
        ensureBootstrapped();
        ArrayList<GeneDefinition> result = new ArrayList<>();
        for (Map.Entry<String, GeneDefinition> entry : DEFINITIONS.entrySet()) {
            if (!DISABLED_IDS.contains(entry.getKey())) {
                result.add(entry.getValue());
            }
        }
        return Collections.unmodifiableList(result);
    }

    public static synchronized List<String> ids() {
        ensureBootstrapped();
        ArrayList<String> result = new ArrayList<>();
        for (String id : DEFINITIONS.keySet()) {
            if (!DISABLED_IDS.contains(id)) {
                result.add(id);
            }
        }
        return List.copyOf(result);
    }

    public static synchronized int indexOf(String id) {
        ensureBootstrapped();
        String path = normalize(id);
        if (DISABLED_IDS.contains(path)) {
            return Integer.MAX_VALUE;
        }
        int i = 0;
        for (String key : DEFINITIONS.keySet()) {
            if (key.equals(path)) {
                return i;
            }
            i++;
        }
        return Integer.MAX_VALUE;
    }

    public static synchronized List<GeneDefinition> mutations() {
        ensureBootstrapped();
        List<GeneDefinition> result = new ArrayList<>();
        for (Map.Entry<String, GeneDefinition> entry : DEFINITIONS.entrySet()) {
            if (!DISABLED_IDS.contains(entry.getKey()) && entry.getValue().mutationOnly()) {
                result.add(entry.getValue());
            }
        }
        return Collections.unmodifiableList(result);
    }

    public static synchronized List<GeneDefinition> mutationPool() {
        ensureBootstrapped();
        List<GeneDefinition> result = new ArrayList<>();
        for (Map.Entry<String, GeneDefinition> entry : DEFINITIONS.entrySet()) {
            if (!DISABLED_IDS.contains(entry.getKey()) && entry.getValue().mutationCandidate()) {
                result.add(entry.getValue());
            }
        }
        return Collections.unmodifiableList(result);
    }

    public static synchronized List<GeneDefinition> naturalGenesOf(String speciesId) {
        ensureBootstrapped();
        List<GeneDefinition> result = new ArrayList<>();
        for (Map.Entry<String, GeneDefinition> entry : DEFINITIONS.entrySet()) {
            GeneDefinition definition = entry.getValue();
            if (!DISABLED_IDS.contains(entry.getKey()) && !definition.mutationOnly()
                    && definition.sourceSpecies().equals(speciesId)) {
                result.add(definition);
            }
        }
        return Collections.unmodifiableList(result);
    }

    public static synchronized List<GeneDefinition> compatibleWith(String speciesId) {
        ensureBootstrapped();
        List<GeneDefinition> result = new ArrayList<>();
        for (Map.Entry<String, GeneDefinition> entry : DEFINITIONS.entrySet()) {
            if (!DISABLED_IDS.contains(entry.getKey()) && entry.getValue().isCompatibleWith(speciesId)) {
                result.add(entry.getValue());
            }
        }
        return Collections.unmodifiableList(result);
    }

    public static synchronized List<GeneDefinition> byCategory(GeneCategory category) {
        ensureBootstrapped();
        List<GeneDefinition> result = new ArrayList<>();
        for (Map.Entry<String, GeneDefinition> entry : DEFINITIONS.entrySet()) {
            if (!DISABLED_IDS.contains(entry.getKey()) && entry.getValue().category() == category) {
                result.add(entry.getValue());
            }
        }
        return Collections.unmodifiableList(result);
    }
}
