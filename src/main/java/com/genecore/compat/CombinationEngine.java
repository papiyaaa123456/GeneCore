package com.genecore.compat;

import com.genecore.genecore.GeneticProfile;

import javax.annotation.Nullable;

/**
 * Pure-Java helper that evaluates and stores which special combination a profile currently
 * forms. The trigger source is recorded alongside the combination id so the codex and growth
 * monitor can show where a combination was first observed (breeding, hybrid embryo, editing...).
 */
public final class CombinationEngine {
    public static final String SOURCE_BREEDING = "breeding";
    public static final String SOURCE_HYBRID_EMBRYO = "hybrid_embryo";
    public static final String SOURCE_EMBRYO_INCUBATION = "embryo_incubation";
    public static final String SOURCE_EMBRYO_CULTURE = "embryo_culture";
    public static final String SOURCE_GENE_EDITING = "gene_editing";
    public static final String SOURCE_GENE_INJECTION = "gene_injection";
    public static final String SOURCE_ANALYSIS = "analysis";
    public static final String SOURCE_ARCHIVE = "archive";
    public static final String SOURCE_LEGACY_LOAD = "legacy_load";

    private CombinationEngine() {
    }

    /**
     * Re-evaluates the profile's combination from its real gene ids. Returns the
     * matched combination, or null (and clears the stored fields) when none applies.
     */
    @Nullable
    public static CombinationGene apply(GeneticProfile profile, String source) {
        if (profile == null || profile.isEmpty()) {
            if (profile != null) {
                profile.setCombination(null, "");
            }
            return null;
        }
        CombinationGene match = CombinationGeneRegistry.bestMatch(profile.allGeneIds());
        if (match == null) {
            profile.setCombination(null, "");
            return null;
        }
        String safeSource = source == null || source.isBlank() ? SOURCE_LEGACY_LOAD : source;
        profile.setCombination(match.id(), safeSource);
        return match;
    }

    /** Re-evaluates with the existing source preserved when still matching, else the given source. */
    @Nullable
    public static CombinationGene refresh(GeneticProfile profile, String defaultSource) {
        if (profile == null) {
            return null;
        }
        String source = profile.combinationSource() == null || profile.combinationSource().isBlank()
                ? defaultSource : profile.combinationSource();
        return apply(profile, source);
    }
}
