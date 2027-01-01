package com.genecore.compat;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import com.genecore.genecore.GeneCatalog;

/**
 * A small predefined special combination of existing genes. Every required gene must be carried;
 * a combination never introduces a new gene id into the gene catalog.
 */
public record CombinationGene(String id, List<String> requiredGenes) {
    public CombinationGene {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("combination id must not be blank");
        }
        List<String> normalized = new ArrayList<>();
        if (requiredGenes != null) {
            for (String raw : requiredGenes) {
                String gene = GeneCatalog.normalize(raw);
                if (GeneCatalog.exists(gene) && !normalized.contains(gene)) {
                    normalized.add(gene);
                }
            }
        }
        normalized.sort((a, b) -> Integer.compare(GeneCatalog.indexOf(a), GeneCatalog.indexOf(b)));
        if (normalized.size() < 2 || normalized.size() > 4) {
            throw new IllegalArgumentException("combination must require 2..4 valid existing genes: " + id);
        }
        for (int i = 0; i < normalized.size(); i++) {
            for (int j = i + 1; j < normalized.size(); j++) {
                if (GeneCompatibilityRules.isConflict(normalized.get(i), normalized.get(j))) {
                    throw new IllegalArgumentException("combination " + id + " contains a conflicting gene pair");
                }
            }
        }
        requiredGenes = List.copyOf(normalized);
    }

    public boolean matches(Collection<String> genes) {
        if (genes == null || genes.isEmpty()) {
            return false;
        }
        for (String required : this.requiredGenes) {
            boolean found = false;
            for (String carried : genes) {
                if (required.equals(GeneCatalog.normalize(carried))) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                return false;
            }
        }
        return true;
    }

    public String nameKey() {
        return "gui.genecore.combination." + this.id + ".name";
    }

    public String descriptionKey() {
        return "gui.genecore.combination." + this.id + ".desc";
    }

    public String effectKey() {
        return "gui.genecore.combination." + this.id + ".effect";
    }

    public String sourceKey() {
        return "gui.genecore.combination.source." + this.id;
    }

    public String requirementKey() {
        return "gui.genecore.combination." + this.id + ".requirement";
    }
}
