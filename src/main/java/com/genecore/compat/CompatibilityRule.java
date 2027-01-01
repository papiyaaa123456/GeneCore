package com.genecore.compat;

/**
 * One immutable compatibility rule for an unordered pair of gene ids. Rules are registered only
 * through {@link GeneCompatibilityRules}.
 */
public record CompatibilityRule(String geneA, String geneB, GeneCompatibility relation) {
    public CompatibilityRule {
        if (geneA == null || geneB == null || geneA.isBlank() || geneB.isBlank()) {
            throw new IllegalArgumentException("compatibility rule gene ids must not be blank");
        }
        if (relation == null) {
            relation = GeneCompatibility.NEUTRAL;
        }
        if (geneA.compareTo(geneB) > 0) {
            String swap = geneA;
            geneA = geneB;
            geneB = swap;
        }
    }

    public boolean matches(String first, String second) {
        if (first == null || second == null) {
            return false;
        }
        return (this.geneA.equals(first) && this.geneB.equals(second))
                || (this.geneA.equals(second) && this.geneB.equals(first));
    }

    public boolean isConflict() {
        return this.relation == GeneCompatibility.CONFLICT;
    }

    public boolean isSynergy() {
        return this.relation == GeneCompatibility.COMPATIBLE;
    }

    public String id() {
        return "compat:" + this.geneA + "+" + this.geneB;
    }
}
