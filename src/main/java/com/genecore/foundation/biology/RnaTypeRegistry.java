package com.genecore.foundation.biology;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Stage 21 single source of truth for natural RNA types. One RNA type is derived from every
 * registered protein definition; both in-vitro transcription devices and in-vivo animal expression
 * resolve their RNA through this registry, so no device keeps a private gene-to-protein table.
 */
public final class RnaTypeRegistry {
    public static final int DEFAULT_TTL_TICKS = 2400;

    private static final Map<String, RnaType> BY_ID = new LinkedHashMap<>();
    private static final Map<String, List<RnaType>> BY_GENE = new LinkedHashMap<>();
    private static final Map<String, RnaType> BY_PROTEIN = new LinkedHashMap<>();

    static {
        initialize();
    }

    private RnaTypeRegistry() {
    }

    public static synchronized void initialize() {
        BY_ID.clear();
        BY_GENE.clear();
        BY_PROTEIN.clear();
        for (ProteinDefinition protein : ProteinRegistry.all()) {
            String typeId = protein.id() + "_rna";
            var tags = BiologicalTags.tagsForProtein(protein);
            String category = tags.stream().filter(t -> t.startsWith("genecore:protein/"))
                    .map(BiologicalTags::rnaTagForProteinTag)
                    .filter(t -> !t.isEmpty())
                    .findFirst().orElse(BiologicalTags.RNA_METABOLISM);
            RnaType type = new RnaType(typeId, category, protein.sourceGene(), protein.id(), DEFAULT_TTL_TICKS,
                    "natural transcription of " + protein.sourceGene() + " -> " + protein.id());
            BY_ID.put(type.id(), type);
            BY_PROTEIN.put(type.proteinId(), type);
            BY_GENE.computeIfAbsent(type.sourceGeneId(), k -> new ArrayList<>()).add(type);
        }
    }

    public static synchronized RnaType get(String id) {
        return BY_ID.get(RnaType.normalizeId(id));
    }

    public static synchronized RnaType forProtein(String proteinId) {
        return proteinId == null ? null : BY_PROTEIN.get(proteinId.trim());
    }

    public static synchronized List<RnaType> forGene(String geneId) {
        String path = com.genecore.foundation.gene.GeneRegistry.normalize(geneId);
        List<RnaType> types = BY_GENE.get(path);
        return types == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(types));
    }

    public static synchronized Collection<RnaType> all() {
        return Collections.unmodifiableList(new ArrayList<>(BY_ID.values()));
    }

    public static synchronized int size() {
        return BY_ID.size();
    }
}
