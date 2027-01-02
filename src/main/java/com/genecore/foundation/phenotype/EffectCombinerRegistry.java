package com.genecore.foundation.phenotype;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.genecore.foundation.extension.ContributionRegistry;
import com.genecore.foundation.extension.ExtensionRegistry;

/**
 * Deterministic combination strategies. The default combiner implements the documented
 * OVERRIDE/UNIQUE/ADD/MULTIPLY/MAX/MIN semantics with no implicit fallback: requests outside a
 * type's accepted rule set are diagnosed and replaced with that type's explicit default rule.
 */
public final class EffectCombinerRegistry {
    public static final String DEFAULT_ID = "genecore:numeric";

    private static final Map<String, EffectCombiner> COMBINERS = new LinkedHashMap<>();
    private static final Set<String> EXTENSION_IDS = new LinkedHashSet<>();
    private static final Map<String, String> CONTRIBUTIONS = new LinkedHashMap<>();
    private static final Map<String, String> OWNERS = new LinkedHashMap<>();
    private static volatile boolean frozen = false;
    private static volatile long version = 1L;

    static {
        COMBINERS.put(DEFAULT_ID, EffectCombinerRegistry::combineNumeric);
        ContributionRegistry.registerCleanupHook(EffectCombinerRegistry::removeExtension);
        ContributionRegistry.registerContributionCleanupHook(EffectCombinerRegistry::removeContribution);
        ContributionRegistry.registerChangeListener(EffectCombinerRegistry::bumpVersion);
    }

    private EffectCombinerRegistry() {
    }

    private static synchronized void bumpVersion() {
        version++;
    }

    private static boolean active(String id) {
        String contribution = CONTRIBUTIONS.get(id);
        if (contribution != null && !contribution.isEmpty()) {
            return ContributionRegistry.isActive(contribution);
        }
        String extension = OWNERS.get(id);
        return extension == null || extension.isEmpty() || ExtensionRegistry.isActive(extension);
    }

    public static synchronized void removeExtension(String extensionId) {
        boolean changed = false;
        for (String id : new ArrayList<>(EXTENSION_IDS)) {
            if (extensionId.equals(OWNERS.get(id))) {
                COMBINERS.remove(id);
                EXTENSION_IDS.remove(id);
                CONTRIBUTIONS.remove(id);
                OWNERS.remove(id);
                changed = true;
            }
        }
        if (changed) {
            version++;
        }
    }

    public static synchronized void removeContribution(String contributionId) {
        boolean changed = false;
        for (String id : new ArrayList<>(EXTENSION_IDS)) {
            if (contributionId.equals(CONTRIBUTIONS.get(id))) {
                COMBINERS.remove(id);
                EXTENSION_IDS.remove(id);
                CONTRIBUTIONS.remove(id);
                OWNERS.remove(id);
                changed = true;
            }
        }
        if (changed) {
            version++;
        }
    }

    public static synchronized void registerExtension(String ownerNamespace, String combinerId, EffectCombiner combiner) {
        registerExtension(ownerNamespace, "", "", combinerId, combiner);
    }

    public static synchronized void registerExtension(String ownerNamespace, String extensionId,
            String contributionId, String combinerId, EffectCombiner combiner) {
        if (frozen) {
            throw new IllegalStateException("effect combiner registry is frozen");
        }
        if (combiner == null) {
            throw new IllegalArgumentException("effect combiner must not be null");
        }
        String id = combinerId == null ? "" : combinerId.trim().toLowerCase(Locale.ROOT);
        if (id.indexOf(':') < 0) {
            String ns = ownerNamespace == null || ownerNamespace.isBlank() ? "addon" : ownerNamespace.trim().toLowerCase(Locale.ROOT);
            id = ns + ":" + id;
        }
        if (id.endsWith(":") || COMBINERS.containsKey(id)) {
            throw new IllegalArgumentException("invalid or duplicate effect combiner id: " + id);
        }
        COMBINERS.put(id, combiner);
        EXTENSION_IDS.add(id);
        if (extensionId != null && !extensionId.isBlank()) {
            OWNERS.put(id, extensionId);
        }
        if (contributionId != null && !contributionId.isBlank()) {
            CONTRIBUTIONS.put(id, contributionId);
        }
        version++;
    }

    public static synchronized EffectCombiner get(String id) {
        if (id == null || id.isBlank()) {
            return COMBINERS.get(DEFAULT_ID);
        }
        String normalized = id.trim().toLowerCase(Locale.ROOT);
        return active(normalized) ? COMBINERS.get(normalized) : null;
    }

    public static synchronized List<String> ids() {
        ArrayList<String> result = new ArrayList<>();
        for (String id : COMBINERS.keySet()) {
            if (active(id)) {
                result.add(id);
            }
        }
        return List.copyOf(result);
    }

    public static synchronized long version() {
        return version;
    }

    public static synchronized void freeze() {
        frozen = true;
    }

    public static synchronized void resetExtensions() {
        for (String id : EXTENSION_IDS) {
            COMBINERS.remove(id);
        }
        EXTENSION_IDS.clear();
        CONTRIBUTIONS.clear();
        OWNERS.clear();
        frozen = false;
        version++;
    }

    static final class Snapshot {
        private final Map<String, EffectCombiner> combiners;
        private final Set<String> extensionIds;
        private final Map<String, String> contributions;
        private final Map<String, String> owners;
        private final boolean frozen;
        private final long version;

        private Snapshot(Map<String, EffectCombiner> combiners, Set<String> extensionIds,
                Map<String, String> contributions, Map<String, String> owners, boolean frozen, long version) {
            this.combiners = new LinkedHashMap<>(combiners);
            this.extensionIds = new LinkedHashSet<>(extensionIds);
            this.contributions = new LinkedHashMap<>(contributions);
            this.owners = new LinkedHashMap<>(owners);
            this.frozen = frozen;
            this.version = version;
        }
    }

    static synchronized Snapshot snapshotState() {
        return new Snapshot(COMBINERS, EXTENSION_IDS, CONTRIBUTIONS, OWNERS, frozen, version);
    }

    static synchronized void restoreState(Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        COMBINERS.clear();
        COMBINERS.putAll(snapshot.combiners);
        EXTENSION_IDS.clear();
        EXTENSION_IDS.addAll(snapshot.extensionIds);
        CONTRIBUTIONS.clear();
        CONTRIBUTIONS.putAll(snapshot.contributions);
        OWNERS.clear();
        OWNERS.putAll(snapshot.owners);
        frozen = snapshot.frozen;
        version = snapshot.version;
    }

    /** Reference implementation used when a type spec has no custom combiner. */
    public static ResolvedEffect combineNumeric(String typeId, String target, List<EffectContribution> input,
            EffectTypeSpec spec, List<PhenotypeDiagnostic> diagnostics) {
        List<EffectContribution> contributions = new ArrayList<>(input);
        if (contributions.isEmpty()) {
            return new ResolvedEffect(typeId, target, 0.0f, spec.defaultRule(), 0, List.of(), "");
        }
        List<EffectContribution> effective = new ArrayList<>();
        for (EffectContribution contribution : contributions) {
            EffectCombineRule requested = contribution.rule();
            if (!spec.accepts(requested)) {
                diagnostics.add(new PhenotypeDiagnostic("EFFECT_RULE_NOT_ALLOWED", typeId + "/" + target,
                        "rule " + requested.id() + " is not allowed for effect type " + spec.id()
                                + "; using explicit default " + spec.defaultRule().id(), contribution.sourceGene()));
                effective.add(contribution.withRule(spec.defaultRule()));
            } else {
                effective.add(contribution);
            }
        }
        Comparator<EffectContribution> winner = Comparator.comparingInt(EffectContribution::priority)
                .thenComparingInt(EffectContribution::sequence);
        EffectContribution override = effective.stream().filter(c -> c.rule() == EffectCombineRule.OVERRIDE)
                .max(winner).orElse(null);
        if (override != null) {
            for (EffectContribution c : effective) {
                if (c != override) {
                    diagnostics.add(new PhenotypeDiagnostic("EFFECT_OVERRIDDEN", typeId + "/" + target,
                            "overridden by higher-priority contribution from " + override.sourceGene(), c.sourceGene()));
                }
            }
            return new ResolvedEffect(typeId, target, override.amount(), EffectCombineRule.OVERRIDE,
                    override.priority(), List.of(override.sourceGene()), override.note());
        }
        EffectContribution unique = effective.stream().filter(c -> c.rule() == EffectCombineRule.UNIQUE)
                .max(winner).orElse(null);
        if (unique != null) {
            for (EffectContribution c : effective) {
                if (c != unique) {
                    diagnostics.add(new PhenotypeDiagnostic("EFFECT_DUPLICATE_IGNORED", typeId + "/" + target,
                            "unique effect kept from " + unique.sourceGene(), c.sourceGene()));
                }
            }
            return new ResolvedEffect(typeId, target, unique.amount(), EffectCombineRule.UNIQUE,
                    unique.priority(), List.of(unique.sourceGene()), unique.note());
        }
        List<EffectContribution> additive = effective.stream().filter(c -> c.rule() == EffectCombineRule.ADD).toList();
        List<EffectContribution> multiply = effective.stream().filter(c -> c.rule() == EffectCombineRule.MULTIPLY).toList();
        List<EffectContribution> max = effective.stream().filter(c -> c.rule() == EffectCombineRule.MAX).toList();
        List<EffectContribution> min = effective.stream().filter(c -> c.rule() == EffectCombineRule.MIN).toList();
        boolean hasBase = !additive.isEmpty() || !multiply.isEmpty();
        float value = 0.0f;
        List<EffectContribution> used = new ArrayList<>();
        if (!additive.isEmpty() || !multiply.isEmpty()) {
            float sum = 0.0f;
            for (EffectContribution c : additive) {
                sum += c.amount();
                used.add(c);
            }
            float factor = 1.0f;
            for (EffectContribution c : multiply) {
                factor *= (1.0f + c.amount());
                used.add(c);
            }
            value = additive.isEmpty() ? factor - 1.0f : sum * factor;
        }
        if (!max.isEmpty()) {
            if (!hasBase) {
                value = Float.NEGATIVE_INFINITY;
            }
            for (EffectContribution c : max) {
                value = Math.max(value, c.amount());
                used.add(c);
            }
        }
        if (!min.isEmpty()) {
            if (!hasBase && max.isEmpty()) {
                value = Float.POSITIVE_INFINITY;
            }
            for (EffectContribution c : min) {
                value = Math.min(value, c.amount());
                used.add(c);
            }
        }
        if (Float.isInfinite(value) || Float.isNaN(value)) {
            value = 0.0f;
        }
        int priority = 0;
        LinkedHashSet<String> sources = new LinkedHashSet<>();
        String note = "";
        for (EffectContribution c : used) {
            priority = Math.max(priority, c.priority());
            sources.add(c.sourceGene());
            if (note.isEmpty() && !c.note().isEmpty()) {
                note = c.note();
            } else if (!note.contains("multiplied_base") && c.note().contains("multiplied_base")) {
                note = c.note();
            }
        }
        return new ResolvedEffect(typeId, target, value, spec.defaultRule(), priority, List.copyOf(sources), note);
    }

    public static List<String> allIds() {
        return Collections.unmodifiableList(new ArrayList<>(ids()));
    }
}
