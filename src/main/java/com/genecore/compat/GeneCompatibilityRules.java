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
import com.genecore.genecore.Gene;
import com.genecore.genecore.GeneCatalog;

/**
 * Stage 12 single source of truth for gene-pair compatibility.
 *
 * <p>Conflict pairs are derived once from the gene definitions' conflict sets so older data and
 * any future gene registered with a conflict declaration stay authoritative. Curated positive
 * synergy and explicit neutral examples live only in this registry; no machine or inheritance
 * class hard-codes pair names. Pairs not listed here are {@link GeneCompatibility#NEUTRAL}.</p>
 */
public final class GeneCompatibilityRules {
    private static final Map<String, CompatibilityRule> RULES = new LinkedHashMap<>();

    static {
        // 1. Every conflict declared by a Gene definition becomes a central CONFLICT rule.
        for (Gene gene : GeneCatalog.all()) {
            for (String conflicted : gene.conflicts()) {
                Gene other = GeneCatalog.get(conflicted);
                if (other == null || other.id().equals(gene.id())) {
                    continue;
                }
                putIfAbsent(new CompatibilityRule(gene.id(), other.id(), GeneCompatibility.CONFLICT));
            }
        }

        // 2. Curated positive synergy pairs (Stage 12 core pairs plus Stage 13 variant-gene pairs).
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

        // 3. A few explicit NEUTRAL examples prove the neutral relation is data-backed too.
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
        RULES.putIfAbsent(key(rule.geneA(), rule.geneB()), rule);
    }

    private static void registerSynergy(String a, String b) {
        if (!GeneCatalog.exists(a) || !GeneCatalog.exists(b) || a.equals(b)) {
            throw new IllegalStateException("invalid compatibility synergy pair " + a + " + " + b);
        }
        String ruleKey = key(GeneCatalog.normalize(a), GeneCatalog.normalize(b));
        CompatibilityRule existing = RULES.get(ruleKey);
        if (existing != null) {
            throw new IllegalStateException("synergy pair conflicts with existing rule: " + existing.id());
        }
        RULES.put(ruleKey, new CompatibilityRule(GeneCatalog.normalize(a), GeneCatalog.normalize(b),
                GeneCompatibility.COMPATIBLE));
    }

    private static void registerNeutral(String a, String b) {
        if (!GeneCatalog.exists(a) || !GeneCatalog.exists(b) || a.equals(b)) {
            return;
        }
        String ruleKey = key(GeneCatalog.normalize(a), GeneCatalog.normalize(b));
        RULES.putIfAbsent(ruleKey, new CompatibilityRule(GeneCatalog.normalize(a), GeneCatalog.normalize(b),
                GeneCompatibility.NEUTRAL));
    }

    private static String normalize(String geneId) {
        Gene gene = GeneCatalog.get(geneId);
        return gene == null ? null : gene.id();
    }

    /** Unmodifiable view of every registered rule in deterministic registration order. */
    public static List<CompatibilityRule> allRules() {
        return List.copyOf(RULES.values());
    }

    /** Rule for an unordered pair, or null when the pair falls back to default NEUTRAL. */
    public static CompatibilityRule rule(String geneA, String geneB) {
        String a = normalize(geneA);
        String b = normalize(geneB);
        if (a == null || b == null || a.equals(b)) {
            return null;
        }
        return RULES.get(key(a, b));
    }

    /** Relation for two gene ids. Unknown genes and identical genes are NEUTRAL. */
    public static GeneCompatibility relation(String geneA, String geneB) {
        String a = normalize(geneA);
        String b = normalize(geneB);
        if (a == null || b == null || a.equals(b)) {
            return GeneCompatibility.NEUTRAL;
        }
        CompatibilityRule rule = RULES.get(key(a, b));
        GeneCompatibility base = rule == null ? GeneCompatibility.NEUTRAL : rule.relation();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("geneA", a);
        data.put("geneB", b);
        MechanicOutcome outcome = ExtensionHooks.mechanic(MechanicPoint.GENE_CONFLICT, a + "|" + b, data, base);
        if (outcome.cancelled()) {
            return GeneCompatibility.NEUTRAL;
        }
        return outcome.value() instanceof GeneCompatibility replaced ? replaced : base;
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

    /** Distinct valid gene ids in a deterministic order. */
    public static List<String> normalizeGenes(Collection<String> geneIds) {
        if (geneIds == null || geneIds.isEmpty()) {
            return List.of();
        }
        Set<String> out = new LinkedHashSet<>();
        for (String raw : geneIds) {
            Gene gene = GeneCatalog.get(raw);
            if (gene != null) {
                out.add(gene.id());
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
