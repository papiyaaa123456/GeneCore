package com.genecore.foundation.dna;

import java.util.Locale;

/**
 * Pure planning service for the DNA Editor machine.
 *
 * <p>Every mode produces an immutable {@link Plan}. Planning never consumes items or mutates the
 * input payloads; callers only consume the target/reagent/selector items described by the plan
 * after {@link Plan#ok()} is true.</p>
 */
public final class DnaEditorService {
    public enum Mode {
        ADD("add", true, true),
        REMOVE("remove", true, false),
        REPLACE("replace", true, true),
        INCREASE("increase", true, true),
        DECREASE("decrease", true, false);

        private final String id;
        private final boolean consumesTarget;
        private final boolean consumesReagent;

        Mode(String id, boolean consumesTarget, boolean consumesReagent) {
            this.id = id;
            this.consumesTarget = consumesTarget;
            this.consumesReagent = consumesReagent;
        }

        public String id() {
            return this.id;
        }

        public boolean consumesTarget() {
            return this.consumesTarget;
        }

        public boolean consumesReagent() {
            return this.consumesReagent;
        }

        public static Mode fromId(String raw) {
            if (raw == null || raw.isBlank()) {
                return null;
            }
            String key = raw.trim().toLowerCase(Locale.ROOT);
            for (Mode mode : values()) {
                if (mode.id.equals(key) || mode.name().toLowerCase(Locale.ROOT).equals(key)) {
                    return mode;
                }
            }
            return null;
        }

        public static Mode byOrdinal(int ordinal) {
            Mode[] values = values();
            if (ordinal < 0 || ordinal >= values.length) {
                return null;
            }
            return values[ordinal];
        }
    }

    public record Plan(boolean ok, boolean consumesTarget, boolean consumesReagent, DnaData result,
            DnaService.Status status, String reagentGene, String selectorGene) {
        public Plan {
            status = status == null ? DnaService.Status.MALFORMED : status;
            reagentGene = reagentGene == null ? "" : reagentGene;
            selectorGene = selectorGene == null ? "" : selectorGene;
        }

        private static Plan fail(DnaService.Status status) {
            return new Plan(false, false, false, null, status, "", "");
        }

        private static Plan success(DnaData result, Mode mode, String reagentGene, String selectorGene) {
            return new Plan(true, mode.consumesTarget(), mode.consumesReagent(), result, DnaService.Status.OK,
                    reagentGene, selectorGene);
        }
    }

    private DnaEditorService() {
    }

    /** Returns the single distinct gene id carried by the payload, or null when empty/multi-gene. */
    public static String singleDistinctGene(DnaData data) {
        if (data == null || data.genes() == null || data.genes().size() != 1) {
            return null;
        }
        return data.genes().get(0).geneId();
    }

    /**
     * Computes an immutable edit plan for the given target DNA, optional reagent DNA and optional
     * selector DNA. A null mode falls back to {@link Mode#ADD}.
     */
    public static Plan plan(DnaData target, DnaData reagent, DnaData selector, Mode mode) {
        Mode effectiveMode = mode == null ? Mode.ADD : mode;
        DnaService.Result targetCheck = DnaService.validate(target);
        if (!targetCheck.ok()) {
            return Plan.fail(targetCheck.status());
        }
        DnaData base = targetCheck.data();
        DnaData safeReagent = reagent == null ? null : reagent;
        DnaData safeSelector = selector == null ? null : selector;
        return switch (effectiveMode) {
            case ADD -> planAdd(base, safeReagent);
            case REMOVE -> planRemove(base, safeSelector);
            case REPLACE -> planReplace(base, safeReagent, safeSelector);
            case INCREASE -> planIncrease(base, safeReagent);
            case DECREASE -> planDecrease(base, safeSelector);
        };
    }

    private static Plan planAdd(DnaData base, DnaData reagent) {
        if (reagent == null) {
            return Plan.fail(DnaService.Status.NEEDS_REAGENT);
        }
        if (reagent != base) {
            DnaService.Result reagentCheck = DnaService.validate(reagent);
            if (!reagentCheck.ok()) {
                return Plan.fail(reagentCheck.status());
            }
        }
        String gene = singleDistinctGene(reagent);
        if (gene == null) {
            return Plan.fail(DnaService.Status.REAGENT_NOT_SINGLE);
        }
        if (base.contains(gene)) {
            return Plan.fail(DnaService.Status.DUPLICATE_GENE);
        }
        DnaService.Result result = DnaService.addGene(base, gene, 1);
        if (!result.ok()) {
            return Plan.fail(result.status());
        }
        return Plan.success(result.data(), Mode.ADD, gene, "");
    }

    private static Plan planRemove(DnaData base, DnaData selector) {
        String gene;
        if (selector == null) {
            if (base.distinctGenes() > 1) {
                return Plan.fail(DnaService.Status.NEEDS_SELECTOR);
            }
            gene = singleDistinctGene(base);
            if (gene == null) {
                return Plan.fail(DnaService.Status.EMPTY);
            }
        } else {
            gene = singleDistinctGene(selector);
            if (gene == null) {
                return Plan.fail(DnaService.Status.SELECTOR_NOT_SINGLE);
            }
            if (!base.contains(gene)) {
                return Plan.fail(DnaService.Status.GENE_ABSENT);
            }
        }
        DnaService.Result result = DnaService.removeGene(base, gene);
        if (!result.ok()) {
            return Plan.fail(result.status());
        }
        return Plan.success(result.data(), Mode.REMOVE, "", gene);
    }

    private static Plan planIncrease(DnaData base, DnaData reagent) {
        if (reagent == null) {
            return Plan.fail(DnaService.Status.NEEDS_REAGENT);
        }
        if (reagent != base) {
            DnaService.Result reagentCheck = DnaService.validate(reagent);
            if (!reagentCheck.ok()) {
                return Plan.fail(reagentCheck.status());
            }
        }
        String gene = singleDistinctGene(reagent);
        if (gene == null) {
            return Plan.fail(DnaService.Status.REAGENT_NOT_SINGLE);
        }
        if (!base.contains(gene)) {
            return Plan.fail(DnaService.Status.GENE_ABSENT);
        }
        DnaService.Result result = DnaService.addGene(base, gene, 1);
        if (!result.ok()) {
            return Plan.fail(result.status());
        }
        return Plan.success(result.data(), Mode.INCREASE, gene, gene);
    }

    private static Plan planDecrease(DnaData base, DnaData selector) {
        String gene;
        if (selector == null) {
            if (base.distinctGenes() > 1) {
                return Plan.fail(DnaService.Status.NEEDS_SELECTOR);
            }
            gene = singleDistinctGene(base);
            if (gene == null) {
                return Plan.fail(DnaService.Status.EMPTY);
            }
        } else {
            gene = singleDistinctGene(selector);
            if (gene == null) {
                return Plan.fail(DnaService.Status.SELECTOR_NOT_SINGLE);
            }
        }
        if (!base.contains(gene)) {
            return Plan.fail(DnaService.Status.GENE_ABSENT);
        }
        if (base.countOf(gene) <= 1) {
            return Plan.fail(DnaService.Status.LAST_COPY);
        }
        DnaService.Result result = DnaService.decreaseGene(base, gene, 1);
        if (!result.ok()) {
            return Plan.fail(result.status());
        }
        return Plan.success(result.data(), Mode.DECREASE, "", gene);
    }

    private static Plan planReplace(DnaData base, DnaData reagent, DnaData selector) {
        if (reagent == null) {
            return Plan.fail(DnaService.Status.NEEDS_REAGENT);
        }
        if (reagent != base) {
            DnaService.Result reagentCheck = DnaService.validate(reagent);
            if (!reagentCheck.ok()) {
                return Plan.fail(reagentCheck.status());
            }
        }
        String newGene = singleDistinctGene(reagent);
        if (newGene == null) {
            return Plan.fail(DnaService.Status.REAGENT_NOT_SINGLE);
        }
        String oldGene;
        if (selector == null) {
            if (base.distinctGenes() > 1) {
                return Plan.fail(DnaService.Status.NEEDS_SELECTOR);
            }
            oldGene = singleDistinctGene(base);
            if (oldGene == null) {
                return Plan.fail(DnaService.Status.EMPTY);
            }
        } else {
            oldGene = singleDistinctGene(selector);
            if (oldGene == null) {
                return Plan.fail(DnaService.Status.SELECTOR_NOT_SINGLE);
            }
            if (!base.contains(oldGene)) {
                return Plan.fail(DnaService.Status.GENE_ABSENT);
            }
        }
        if (oldGene.equals(newGene)) {
            return Plan.fail(DnaService.Status.SAME_GENE);
        }
        if (base.contains(newGene)) {
            return Plan.fail(DnaService.Status.DUPLICATE_GENE);
        }
        DnaService.Result result = DnaService.replaceGene(base, oldGene, newGene);
        if (!result.ok()) {
            return Plan.fail(result.status());
        }
        return Plan.success(result.data(), Mode.REPLACE, newGene, oldGene);
    }

    /** Convenience for UI helpers: validates that a gene id occurs exactly once in a payload. */
    public static boolean hasSingleCopy(DnaData data, String geneId) {
        if (data == null || geneId == null) {
            return false;
        }
        String only = singleDistinctGene(data);
        return only != null && only.equals(com.genecore.foundation.gene.GeneRegistry.normalize(geneId))
                && data.totalCopies() == 1;
    }
}
