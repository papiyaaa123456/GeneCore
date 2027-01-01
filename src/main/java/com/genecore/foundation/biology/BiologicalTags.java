package com.genecore.foundation.biology;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.genecore.foundation.dna.DnaData;
import com.genecore.foundation.dna.DnaTags;

/**
 * Stage 21 central classification tags for RNA and proteins (DNA tags live in
 * {@link DnaTags}). Tags are query/classification metadata only: actual function always comes
 * from the registered RNA type / protein definition and its source gene.
 */
public final class BiologicalTags {
    public static final String RNA_PHOTOTROPHIC = "genecore:rna/phototrophic";
    public static final String RNA_METABOLISM = "genecore:rna/metabolism";
    public static final String RNA_ORGAN = "genecore:rna/organ";
    public static final String RNA_REPRODUCTION = "genecore:rna/reproduction";
    public static final String RNA_STRUCTURAL = "genecore:rna/structural";
    public static final String RNA_ENZYMATIC = "genecore:rna/enzymatic";

    public static final List<String> RNA_ALL = List.of(
            RNA_PHOTOTROPHIC, RNA_METABOLISM, RNA_ORGAN, RNA_REPRODUCTION, RNA_STRUCTURAL, RNA_ENZYMATIC);

    public static final String PROTEIN_STRUCTURAL = "genecore:protein/structural";
    public static final String PROTEIN_FUNCTIONAL = "genecore:protein/functional";
    public static final String PROTEIN_METABOLIC = "genecore:protein/metabolic";
    public static final String PROTEIN_ENZYME = "genecore:protein/enzyme";
    public static final String PROTEIN_INDUSTRIAL = "genecore:protein/industrial";
    public static final String PROTEIN_RESEARCH = "genecore:protein/research";
    public static final String PROTEIN_SPECIAL = "genecore:protein/special";

    public static final List<String> PROTEIN_ALL = List.of(
            PROTEIN_STRUCTURAL, PROTEIN_FUNCTIONAL, PROTEIN_METABOLIC, PROTEIN_ENZYME,
            PROTEIN_INDUSTRIAL, PROTEIN_RESEARCH, PROTEIN_SPECIAL);

    private BiologicalTags() {
    }

    public static Set<String> tagsForProtein(ProteinDefinition protein) {
        if (protein == null) {
            return Set.of();
        }
        Set<String> tags = new LinkedHashSet<>();
        String id = protein.id().toLowerCase(Locale.ROOT);
        if (!protein.organRole().isEmpty()) {
            tags.add(PROTEIN_STRUCTURAL);
        }
        if (!protein.abilityId().isEmpty() || protein.type() == ProteinType.INTERNAL && protein.organRole().isEmpty()) {
            tags.add(PROTEIN_FUNCTIONAL);
        }
        if (id.contains("thermogenic") || id.contains("metabolic") || "hyper_metabolism".equals(protein.sourceGene())) {
            tags.add(PROTEIN_METABOLIC);
        }
        if (id.contains("enzyme") || id.contains("synthase")) {
            tags.add(PROTEIN_ENZYME);
        }
        if (protein.isIndustrial()) {
            tags.add(PROTEIN_INDUSTRIAL);
        }
        if (id.contains("crystal_nucleation") || id.contains("biofluorescein") || id.contains("photoprotein")
                || id.contains("venom_industrial")) {
            tags.add(PROTEIN_RESEARCH);
        }
        if (id.contains("cryo_industrial") || id.contains("thermostable") || id.contains("venom_industrial")
                || id.contains("luminous_photoprotein")) {
            tags.add(PROTEIN_SPECIAL);
        }
        if (protein.isIndustrial() && tags.stream().noneMatch(t -> !t.equals(PROTEIN_INDUSTRIAL))) {
            tags.add(PROTEIN_FUNCTIONAL);
        }
        return Collections.unmodifiableSet(tags);
    }

    public static boolean proteinHasTag(ProteinDefinition protein, String tag) {
        return protein != null && tag != null && tagsForProtein(protein).contains(tag.trim().toLowerCase(Locale.ROOT));
    }

    public static boolean isKnownProteinTag(String tag) {
        return tag != null && PROTEIN_ALL.contains(tag.trim().toLowerCase(Locale.ROOT));
    }

    public static boolean isKnownRnaTag(String tag) {
        return tag != null && RNA_ALL.contains(tag.trim().toLowerCase(Locale.ROOT));
    }

    /** Maps a primary protein category tag to the corresponding RNA classification tag. */
    public static String rnaTagForProteinTag(String proteinTag) {
        if (proteinTag == null) {
            return "";
        }
        return switch (proteinTag.trim().toLowerCase(Locale.ROOT)) {
            case PROTEIN_STRUCTURAL -> RNA_STRUCTURAL;
            case PROTEIN_METABOLIC -> RNA_METABOLISM;
            case PROTEIN_ENZYME, PROTEIN_INDUSTRIAL -> RNA_ENZYMATIC;
            case PROTEIN_FUNCTIONAL -> RNA_ORGAN;
            default -> "";
        };
    }

    public static Set<String> tagsForRna(RnaType type) {
        if (type == null) {
            return Set.of();
        }
        ProteinDefinition protein = ProteinRegistry.get(type.proteinId());
        Set<String> proteinTags = tagsForProtein(protein);
        Set<String> tags = new LinkedHashSet<>();
        Set<String> geneTags = DnaTags.tagsForGene(type.sourceGeneId());
        if (geneTags.contains(DnaTags.PHOTOTROPHIC) || type.proteinId().toLowerCase(Locale.ROOT).contains("photosynth")) {
            tags.add(RNA_PHOTOTROPHIC);
        }
        if (geneTags.contains(DnaTags.METABOLISM) || proteinTags.contains(PROTEIN_METABOLIC)) {
            tags.add(RNA_METABOLISM);
        }
        if (geneTags.contains(DnaTags.STRUCTURE) || proteinTags.contains(PROTEIN_STRUCTURAL)) {
            tags.add(RNA_ORGAN);
        }
        if (geneTags.contains(DnaTags.REPRODUCTION)) {
            tags.add(RNA_REPRODUCTION);
        }
        if (proteinTags.contains(PROTEIN_STRUCTURAL)) {
            tags.add(RNA_STRUCTURAL);
        }
        if (proteinTags.contains(PROTEIN_ENZYME) || proteinTags.contains(PROTEIN_METABOLIC)
                || proteinTags.contains(PROTEIN_INDUSTRIAL)) {
            tags.add(RNA_ENZYMATIC);
        }
        if (tags.isEmpty()) {
            tags.add(RNA_METABOLISM);
        }
        return Collections.unmodifiableSet(tags);
    }

    public static Set<String> dnaTags(DnaData data) {
        return DnaTags.tagsOf(data);
    }
}
