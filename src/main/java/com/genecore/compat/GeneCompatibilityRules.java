package com.genecore.compat;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.genecore.api.MechanicOutcome;
import com.genecore.api.MechanicPoint;
import com.genecore.extension.ExtensionHooks;
import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.gene.GeneRegistry;
import com.genecore.genecore.Gene;
import com.genecore.genecore.GeneCatalog;

/**
 * Stage 12 single source of truth for gene-pair compatibility.
 *
 * <p>The authoritative conflict declarations are read dynamically from the unified
 * {@link GeneRegistry} on every lookup. Addon genes may be registered after {@code GeneCatalog}
 * (and this class) has been initialized, so conflicts are never frozen into a static table: either
 * side of a pair may declare the conflict and both directions are recognised by editing, preview
 * and expression. Curated positive synergy and explicit neutral examples live only in this
 * registry; pairs without an explicit rule fall back to {@link GeneCompatibility#NEUTRAL} unless a
 * {@link MechanicPoint#GENE_CONFLICT} hook replaces or cancels the relation.</p>
 */
public final class GeneCompatibilityRules {
    /** Curated positive/neutral rules only; conflicts always come live from {@link GeneRegistry}. */
    private static final Map<String, CompatibilityRule> CURATED_RULES = new LinkedHashMap<>();

    static {
        // Curated positive synergy pairs (Stage 12 core pairs plus Stage 13 variant-gene pairs).
        registerSynergy(GeneCatalog.CRYSTAL, GeneCatalog.GLOW);
        registerSynergy(GeneCatalog.ARMOR, GeneCatalog.SPIKE);
        registerSynergy(GeneCatalog.GIANT, GeneCatalog.SWIFT);
        registerSynergy(GeneCatalog.GLOW, GeneCatalog.BIOLUMINESCENCE);
        registerSynergy(GeneCatalog.HORSE_SPEED, GeneCatalog.SWIFT);
        registerSynergy(GeneCatalog.COW_MILK, GeneCatalog.SHEEP_WOOL);
        registerSynergy(GeneCatalog.CHICKEN_FEATHER, GeneCatalog.CHICKEN_LAY_EGG);
        // Stage 13 variant-gene synergies; every other pair (including cross-species pairs) stays neutral.
        registerSynergy(GeneCatalog.LUMINOUS, GeneCatalog.GLOW);
        registerSynergy(GeneCatalog.LUMINOUS, GeneCatalog.BIOLUMINESCENCE);
        registerSynergy(GeneCatalog.THORN_ARMOR, GeneCatalog.ARMOR);
        registerSynergy(GeneCatalog.THORN_ARMOR, GeneCatalog.SPIKE);
        registerSynergy(GeneCatalog.FROST_ADAPTATION, GeneCatalog.CRYSTAL);
        registerSynergy(GeneCatalog.FROST_ADAPTATION, GeneCatalog.GLOW);

        // A few explicit NEUTRAL examples prove the neutral relation is data-backed too.
        registerNeutral(GeneCatalog.CRYSTAL, GeneCatalog.ARMOR);
        registerNeutral(GeneCatalog.GLOW, GeneCatalog.SPIKE);
        registerNeutral(GeneCatalog.COW_MILK, GeneCatalog.CHICKEN_LAY_EGG);
        registerNeutral(GeneCatalog.LUMINOUS, GeneCatalog.CRYSTAL);
        registerNeutral(GeneCatalog.THORN_ARMOR, GeneCatalog.GIANT);
        registerNeutral(GeneCatalog.FROST_ADAPTATION, GeneCatalog.SWIFT);
    }

    private GeneCompatibilityRules() {
    }

    private static String key(String a, String b) {
        return a.compareTo(b) <= 0 ? a + "|" + b : b + "|" + a;
    }

    private static void putIfAbsent(CompatibilityRule rule) {
        CURATED_RULES.putIfAbsent(key(rule.geneA(), rule.geneB()), rule);
    }

    private static void registerSynergy(String a, String b) {
        String normalizedA = normalize(a);
        String normalizedB = normalize(b);
        if (normalizedA == null || normalizedB == null || normalizedA.equals(normalizedB)) {
            throw new IllegalStateException("invalid compatibility synergy pair " + a + " + " + b);
        }
        String ruleKey = key(normalizedA, normalizedB);
        CompatibilityRule existing = CURATED_RULES.get(ruleKey);
        if (existing != null) {
            throw new IllegalStateException("synergy pair conflicts with existing rule: " + existing.id());
        }
        CURATED_RULES.put(ruleKey, new CompatibilityRule(normalizedA, normalizedB,
                GeneCompatibility.COMPATIBLE));
    }

    private static void registerNeutral(String a, String b) {
        String normalizedA = normalize(a);
        String normalizedB = normalize(b);
        if (normalizedA == null || normalizedB == null || normalizedA.equals(normalizedB)) {
            return;
        }
        CURATED_RULES.putIfAbsent(key(normalizedA, normalizedB),
                new CompatibilityRule(normalizedA, normalizedB, GeneCompatibility.NEUTRAL));
    }

    private static String normalize(String geneId) {
        GeneDefinition definition = GeneRegistry.get(geneId);
        return definition == null ? null : definition.id();
    }

    /**
     * Live conflict lookup against the authoritative {@link GeneRegistry}. Both directions are
     * checked: either definition may declare the conflict pair. Addon genes and runtime registry
     * resets are therefore visible immediately without rebuilding any static conflict table.
     */
    private static CompatibilityRule declaredConflict(String normalizedA, String normalizedB) {
        if (normalizedA == null || normalizedB == null || normalizedA.equals(normalizedB)) {
            return null;
        }
        GeneDefinition a = GeneRegistry.get(normalizedA);
        GeneDefinition b = GeneRegistry.get(normalizedB);
        if (a == null || b == null) {
            return null;
        }
        if (a.conflictsWith(normalizedB) || b.conflictsWith(normalizedA)) {
            return new CompatibilityRule(normalizedA, normalizedB, GeneCompatibility.CONFLICT);
        }
        return null;
    }

    /** Unmodifiable view of every registered rule in deterministic order, including live addon conflicts. */
    public static List<CompatibilityRule> allRules() {
        LinkedHashMap<String, CompatibilityRule> merged = new LinkedHashMap<>();
        // Declared conflicts are authoritative over curated hints, matching relation() precedence.
        for (GeneDefinition definition : GeneRegistry.all()) {
            for (String conflicted : definition.conflicts()) {
                GeneDefinition other = GeneRegistry.get(conflicted);
                if (other == null || other.id().equals(definition.id())) {
                    continue;
                }
                String a = definition.id().compareTo(other.id()) <= 0 ? definition.id() : other.id();
                String b = definition.id().compareTo(other.id()) <= 0 ? other.id() : definition.id();
                CompatibilityRule conflict = new CompatibilityRule(a, b, GeneCompatibility.CONFLICT);
                merged.put(key(a, b), conflict);
            }
        }
        for (Map.Entry<String, CompatibilityRule> entry : CURATED_RULES.entrySet()) {
            merged.putIfAbsent(entry.getKey(), entry.getValue());
        }
        return List.copyOf(merged.values());
    }

    /** Rule for an unordered pair, or null when the pair falls back to default NEUTRAL. */
    public static CompatibilityRule rule(String geneA, String geneB) {
        String a = normalize(geneA);
        String b = normalize(geneB);
        if (a == null || b == null || a.equals(b)) {
            return null;
        }
        CompatibilityRule declared = declaredConflict(a, b);
        if (declared != null) {
            return declared;
        }
        return CURATED_RULES.get(key(a, b));
    }

    /** Relation for two gene ids. Unknown genes and identical genes are NEUTRAL. */
    public static GeneCompatibility relation(String geneA, String geneB) {
        String a = normalize(geneA);
        String b = normalize(geneB);
        if (a == null || b == null || a.equals(b)) {
            return GeneCompatibility.NEUTRAL;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("geneA", a);
        data.put("geneB", b);
        java.util.function.Supplier<GeneCompatibility> original = () -> {
            CompatibilityRule declaredRule = declaredConflict(a, b);
            CompatibilityRule curatedRule = CURATED_RULES.get(key(a, b));
            return declaredRule != null ? GeneCompatibility.CONFLICT
                    : (curatedRule == null ? GeneCompatibility.NEUTRAL : curatedRule.relation());
        };
        MechanicOutcome outcome = ExtensionHooks.mechanicLazy(MechanicPoint.GENE_CONFLICT, a + "|" + b, data,
                () -> original.get());
        if (outcome.failed()) {
            // FAIL_CLOSED: an unevaluable conflict rule must not silently look compatible/neutral.
            return GeneCompatibility.CONFLICT;
        }
        if (outcome.cancelled()) {
            return GeneCompatibility.NEUTRAL;
        }
        return outcome.value() instanceof GeneCompatibility replaced ? replaced : original.get();
    }

    public static boolean isConflict(String geneA, String geneB) {
        return relation(geneA, geneB) == GeneCompatibility.CONFLICT;
    }

    public static boolean isCompatible(String geneA, String geneB) {
        return relation(geneA, geneB) == GeneCompatibility.COMPATIBLE;
    }

    public static boolean isNeutral(String geneA, String geneB) {
        return relation(geneA, geneB) == GeneCompatibility.NEUTRAL;
    }

    /** Distinct valid gene ids in a deterministic order, resolved through the unified registry. */
    public static List<String> normalizeGenes(Collection<String> geneIds) {
        if (geneIds == null || geneIds.isEmpty()) {
            return List.of();
        }
        Set<String> out = new LinkedHashSet<>();
        for (String raw : geneIds) {
            GeneDefinition definition = GeneRegistry.get(raw);
            if (definition != null) {
                out.add(definition.id());
            }
        }
        return List.copyOf(out);
    }

    /** All conflicting pairs present in the given genotype; at most one edge is expected in offspring. */
    public static List<CompatibilityRule> conflictsIn(Collection<String> geneIds) {
        List<String> ids = normalizeGenes(geneIds);
        List<CompatibilityRule> out = new ArrayList<>();
        for (int i = 0; i < ids.size(); i++) {
            for (int j = i + 1; j < ids.size(); j++) {
                CompatibilityRule rule = rule(ids.get(i), ids.get(j));
                if (rule != null && rule.isConflict()) {
                    out.add(rule);
                }
            }
        }
        return List.copyOf(out);
    }

    /** Counts each relation across every unordered pair of distinct valid genes. */
    public static Map<GeneCompatibility, Integer> summarize(Collection<String> geneIds) {
        Map<GeneCompatibility, Integer> counts = new LinkedHashMap<>();
        for (GeneCompatibility value : GeneCompatibility.values()) {
            counts.put(value, 0);
        }
        List<String> ids = normalizeGenes(geneIds);
        for (int i = 0; i < ids.size(); i++) {
            for (int j = i + 1; j < ids.size(); j++) {
                GeneCompatibility relation = relation(ids.get(i), ids.get(j));
                counts.merge(relation, 1, Integer::sum);
            }
        }
        return Collections.unmodifiableMap(counts);
    }
}
