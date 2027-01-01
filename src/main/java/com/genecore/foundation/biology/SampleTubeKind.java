package com.genecore.foundation.biology;

/**
 * Three separate sample-tube items sharing the same container item class and stack helper code.
 * DNA, RNA and protein never share one item id: {@code genecore:dna_sample_tube},
 * {@code genecore:rna_sample_tube} and {@code genecore:protein_sample_tube} are fixed items, and
 * each kind only accepts its own payload data component.
 */
public enum SampleTubeKind {
    DNA("dna"),
    RNA("rna"),
    PROTEIN("protein");

    private final String contentNoun;

    SampleTubeKind(String contentNoun) {
        this.contentNoun = contentNoun;
    }

    /** Registry path of this kind's fixed sample-tube item. */
    public String itemPath() {
        return this.contentNoun + "_sample_tube";
    }

    public String itemId() {
        return "genecore:" + itemPath();
    }

    /** Translation key of the fixed item name (never content dependent). */
    public String nameKey() {
        return "item.genecore." + itemPath();
    }

    public String emptyNameKey() {
        return nameKey();
    }

    public String emptyTooltipKey() {
        return "tooltip.genecore.sample_tube.empty_" + this.contentNoun;
    }

    public String contentNoun() {
        return this.contentNoun;
    }
}
