package com.genecore.foundation.biology;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.genecore.foundation.gene.GeneRegistry;

/**
 * Registry of functional protein definitions (internal + industrial) and the transcript ->
 * protein translation entry point.
 */
public final class ProteinRegistry {
    private static final Map<String, ProteinDefinition> DEFINITIONS = new LinkedHashMap<>();

    static {
        BuiltinProteins.registerAll();
    }

    private ProteinRegistry() {
    }

    public static synchronized void register(ProteinDefinition definition) {
        if (definition == null || definition.id().isEmpty()) {
            return;
        }
        DEFINITIONS.put(definition.id(), definition);
    }

    public static synchronized ProteinDefinition get(String id) {
        return id == null ? null : DEFINITIONS.get(id.trim());
    }

    public static synchronized Collection<ProteinDefinition> all() {
        return Collections.unmodifiableList(new ArrayList<>(DEFINITIONS.values()));
    }

    public static synchronized List<ProteinDefinition> forGene(String geneId) {
        String path = GeneRegistry.normalize(geneId);
        List<ProteinDefinition> result = new ArrayList<>();
        for (ProteinDefinition definition : DEFINITIONS.values()) {
            if (definition.sourceGene().equals(path)) {
                result.add(definition);
            }
        }
        return result;
    }

    /** Primary internal (functional) protein of a gene, or null for an unknown gene. */
    public static synchronized ProteinDefinition internalOfGene(String geneId) {
        String path = GeneRegistry.normalize(geneId);
        for (ProteinDefinition definition : DEFINITIONS.values()) {
            if (definition.type() == ProteinType.INTERNAL && definition.sourceGene().equals(path)) {
                return definition;
            }
        }
        return null;
    }

    public static synchronized ProteinDefinition industrialForGene(String geneId) {
        String path = GeneRegistry.normalize(geneId);
        for (ProteinDefinition definition : DEFINITIONS.values()) {
            if (definition.type() == ProteinType.INDUSTRIAL && definition.sourceGene().equals(path)) {
                return definition;
            }
        }
        return null;
    }

    public static synchronized List<ProteinDefinition> industrial() {
        List<ProteinDefinition> result = new ArrayList<>();
        for (ProteinDefinition definition : DEFINITIONS.values()) {
            if (definition.isIndustrial()) {
                result.add(definition);
            }
        }
        return result;
    }

    public static synchronized List<ProteinDefinition> internal() {
        List<ProteinDefinition> result = new ArrayList<>();
        for (ProteinDefinition definition : DEFINITIONS.values()) {
            if (!definition.isIndustrial()) {
                result.add(definition);
            }
        }
        return result;
    }

    /**
     * Translates temporary RNA transcripts into functional protein amounts: every transcript yields
     * one internal protein of its source gene, grouped by protein id. Transcripts of unknown genes
     * are ignored.
     */
    public static List<ProteinAmount> translate(Collection<RnaTranscript> transcripts) {
        if (transcripts == null || transcripts.isEmpty()) {
            return List.of();
        }
        Map<String, Float> amounts = new LinkedHashMap<>();
        for (RnaTranscript transcript : transcripts) {
            if (transcript == null) {
                continue;
            }
            ProteinDefinition protein = internalOfGene(transcript.geneId());
            if (protein == null) {
                continue;
            }
            amounts.merge(protein.id(), 1.0f, Float::sum);
        }
        List<ProteinAmount> result = new ArrayList<>(amounts.size());
        for (Map.Entry<String, Float> entry : amounts.entrySet()) {
            result.add(new ProteinAmount(entry.getKey(), entry.getValue()));
        }
        return Collections.unmodifiableList(result);
    }

    /** Stage 21: a protein can be materialized as the unified protein item only if it is a registered industrial product. */
    public static boolean materializable(ProteinDefinition definition) {
        return definition != null && definition.producesItem();
    }

    public static boolean materializable(String proteinId) {
        return materializable(get(proteinId));
    }

    /**
     * Stage 21 in-vivo translation: reads real {@link RnaData} payloads, verifies each RNA really
     * belongs to its registered type/source gene/protein, and returns only internal functional
     * proteins for expression results. No RNA or protein items are created.
     */
    public static List<ProteinAmount> translateInternalRna(Collection<RnaData> rnaList) {
        return translateRna(rnaList, false);
    }

    /**
     * Stage 21 in-vitro translation preview: resolves every valid RNA payload (internal and
     * industrial). Used for diagnostics/tests; machines still synthesize one RNA at a time.
     */
    public static List<ProteinAmount> translateAllRna(Collection<RnaData> rnaList) {
        return translateRna(rnaList, true);
    }

    private static List<ProteinAmount> translateRna(Collection<RnaData> rnaList, boolean includeIndustrial) {
        if (rnaList == null || rnaList.isEmpty()) {
            return List.of();
        }
        Map<String, Float> amounts = new LinkedHashMap<>();
        for (RnaData rna : rnaList) {
            if (rna == null || !rna.valid()) {
                continue;
            }
            RnaType type = RnaTypeRegistry.get(rna.rnaTypeId());
            if (type == null || !type.sourceGeneId().equals(rna.sourceGeneId())
                    || !type.proteinId().equals(rna.proteinId())) {
                continue;
            }
            ProteinDefinition protein = get(type.proteinId());
            if (protein == null || !protein.sourceGene().equals(type.sourceGeneId())) {
                continue;
            }
            if (!includeIndustrial && protein.isIndustrial()) {
                continue;
            }
            amounts.merge(protein.id(), 1.0f, Float::sum);
        }
        List<ProteinAmount> result = new ArrayList<>(amounts.size());
        for (Map.Entry<String, Float> entry : amounts.entrySet()) {
            result.add(new ProteinAmount(entry.getKey(), entry.getValue()));
        }
        return Collections.unmodifiableList(result);
    }
}
