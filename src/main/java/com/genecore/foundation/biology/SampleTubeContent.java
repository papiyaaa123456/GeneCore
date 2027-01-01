package com.genecore.foundation.biology;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

import com.genecore.foundation.dna.DnaData;
import com.genecore.foundation.dna.DnaTags;

/**
 * Unified dynamic content query for the three sample tube items.
 *
 * <p>Minecraft item tags are static per item type and cannot express the content of an individual
 * stack. This class is the single query interface for per-stack content classification: DNA tubes
 * inherit {@link DnaTags}, RNA tubes query the RNA type's derived classification and protein tubes
 * query {@link BiologicalTags#tagsForProtein(ProteinDefinition)}. It never creates per-gene items
 * or writes dynamic data into static item tags.</p>
 */
public final class SampleTubeContent {
    private SampleTubeContent() {
    }

    public static Set<String> dnaTags(DnaData data) {
        if (data == null || data.isEmpty()) {
            return Set.of();
        }
        return DnaTags.tagsOf(data);
    }

    public static Set<String> rnaTags(RnaData data) {
        if (data == null || data.rnaTypeId().isEmpty()) {
            return Set.of();
        }
        RnaType type = RnaTypeRegistry.get(data.rnaTypeId());
        if (type == null) {
            return Set.of();
        }
        return BiologicalTags.tagsForRna(type);
    }

    public static Set<String> proteinTags(ProteinData data) {
        if (data == null || data.proteinId().isEmpty()) {
            return Set.of();
        }
        ProteinDefinition definition = ProteinRegistry.get(data.proteinId());
        if (definition == null) {
            return Set.of();
        }
        return BiologicalTags.tagsForProtein(definition);
    }

    /** Dynamic classification tags for the given tube kind and its actual content payload. */
    public static Set<String> tags(SampleTubeKind kind, DnaData dna, RnaData rna, ProteinData protein) {
        if (kind == null) {
            return Set.of();
        }
        return switch (kind) {
            case DNA -> dnaTags(dna);
            case RNA -> rnaTags(rna);
            case PROTEIN -> proteinTags(protein);
        };
    }

    public static boolean hasTag(SampleTubeKind kind, DnaData dna, RnaData rna, ProteinData protein, String tag) {
        if (tag == null || tag.isBlank()) {
            return false;
        }
        return tags(kind, dna, rna, protein).contains(tag.trim().toLowerCase(java.util.Locale.ROOT));
    }

    /** True when the payload of a tube is present and belongs to the registered library. */
    public static boolean hasRecognizedContent(SampleTubeKind kind, DnaData dna, RnaData rna, ProteinData protein) {
        if (kind == null) {
            return false;
        }
        return switch (kind) {
            case DNA -> dna != null && !dna.isEmpty();
            case RNA -> rna != null && !rna.rnaTypeId().isEmpty();
            case PROTEIN -> protein != null && !protein.proteinId().isEmpty();
        };
    }

    /** Sorted, stable list for display/tests. */
    public static Set<String> ordered(Set<String> tags) {
        if (tags == null || tags.isEmpty()) {
            return Set.of();
        }
        java.util.List<String> list = new java.util.ArrayList<>(tags);
        Collections.sort(list);
        return Collections.unmodifiableSet(new LinkedHashSet<>(list));
    }
}
