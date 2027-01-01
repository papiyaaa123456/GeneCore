package com.genecore.foundation.gene;

/**
 * Phenotype scope of a gene, derived from its declarative metadata:
 * appearance traits mark visual changes, while expression effects, production capabilities and
 * environment requirements mark functional changes. Mixed genes belong to both scopes.
 *
 * <p>The scope gates the two evaluation pipelines independently: appearance rendering/model
 * preview only reads appearance-changing genes, and functional expression only evaluates
 * function-changing genes. This is classification metadata rather than a creative-tab split; the
 * label is shown on the first tooltip line of gene-carrying samples.</p>
 */
public enum GenePhenotypeClass {
    APPEARANCE_ONLY("appearance_only", "tooltip.genecore.gene.class.appearance_only"),
    FUNCTION_ONLY("function_only", "tooltip.genecore.gene.class.function_only"),
    BOTH("both", "tooltip.genecore.gene.class.both");

    private final String id;
    private final String labelKey;

    GenePhenotypeClass(String id, String labelKey) {
        this.id = id;
        this.labelKey = labelKey;
    }

    public String id() {
        return this.id;
    }

    public String labelKey() {
        return this.labelKey;
    }

    public boolean changesAppearance() {
        return this != FUNCTION_ONLY;
    }

    public boolean changesFunction() {
        return this != APPEARANCE_ONLY;
    }

    /** Derives the scope from metadata; a gene with neither scope is treated as function-only. */
    public static GenePhenotypeClass of(GeneMetadata metadata) {
        if (metadata == null) {
            return FUNCTION_ONLY;
        }
        boolean appearance = !metadata.appearanceTraits().isEmpty();
        boolean function = !metadata.effects().isEmpty()
                || !metadata.production().isEmpty()
                || !metadata.environment().isEmpty();
        if (appearance && function) {
            return BOTH;
        }
        if (appearance) {
            return APPEARANCE_ONLY;
        }
        return FUNCTION_ONLY;
    }
}
