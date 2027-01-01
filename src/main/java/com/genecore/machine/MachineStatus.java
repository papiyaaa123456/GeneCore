package com.genecore.machine;

import net.minecraft.network.chat.Component;

/** Machine status codes synchronised to the GUI via ContainerData. */
public final class MachineStatus {
    public static final int IDLE = 0;
    public static final int WORKING = 1;
    public static final int NO_ENERGY = 2;
    public static final int NO_RECIPE = 3;
    public static final int OUTPUT_BLOCKED = 4;
    public static final int INVALID_INPUT = 5;
    public static final int CONFLICT = 6;
    public static final int INCOMPATIBLE = 7;
    public static final int NO_SPACE = 8;
    public static final int COMPLETE = 9;
    public static final int NO_VECTOR = 10;
    // ---- Stage 4 Gene Editor statuses ----
    public static final int READY = 11;
    public static final int UNSUPPORTED_SAMPLE = 12;
    public static final int UNKNOWN_GENE = 13;
    public static final int UNSUPPORTED_GENE = 14;
    public static final int DUPLICATE_GENE = 15;
    public static final int GENE_NOT_PRESENT = 16;
    // ---- Stage 5 Embryo Incubator statuses ----
    public static final int SAMPLE_NOT_EDITED = 17;
    public static final int EMPTY_GENES = 18;
    public static final int READY_START = 19;
    public static final int SAMPLE_REQUIRED = 20;
    /** Shared "material missing" status used by automation diagnostics. */
    public static final int NO_MATERIAL = 21;
    // ---- Stage 9 Automation Controller statuses ----
    public static final int MISSING_MATERIAL = 22;
    public static final int CONFIG_ERROR = 23;
    /** No owner is online (or the placer/owner is unknown) so the automated cycle pauses safely. */
    public static final int NO_OWNER = 25;
    // ---- Stage 21 DNA / RNA / protein central dogma statuses ----
    public static final int COPY_TIER_TOO_LOW = 29;
    public static final int RNA_UNAVAILABLE = 30;
    public static final int RNA_EXPIRED = 31;
    public static final int PROTEIN_NOT_DEFINED = 32;
    public static final int PROTEIN_NOT_MATERIALIZABLE = 33;
    public static final int NEEDS_REAGENT = 34;
    public static final int REAGENT_NOT_SINGLE = 35;
    public static final int SELECTOR_REQUIRED = 36;
    public static final int SELECTOR_NOT_SINGLE = 37;
    public static final int LAST_COPY = 38;
    public static final int GENE_LIMIT_REACHED = 39;
    public static final int SAME_GENE = 40;

    private static final String[] KEYS = {
            "idle", "working", "no_energy", "no_recipe", "output_blocked", "invalid_input",
            "conflict", "incompatible", "no_space", "complete", "no_vector",
            "ready", "unsupported_sample", "unknown_gene", "unsupported_gene", "duplicate_gene", "gene_not_present",
            "sample_not_edited", "empty_genes", "ready_start", "sample_required", "no_material"};

    private MachineStatus() {
    }

    public static Component describe(int status) {
        if (status == NO_MATERIAL) {
            return Component.translatable("gui.genecore.status.no_material");
        }
        if (status == MISSING_MATERIAL) {
            return Component.translatable("gui.genecore.status.missing_material");
        }
        if (status == CONFIG_ERROR) {
            return Component.translatable("gui.genecore.status.config_error");
        }
        if (status == NO_OWNER) {
            return Component.translatable("gui.genecore.status.no_owner");
        }
        if (status == COPY_TIER_TOO_LOW) {
            return Component.translatable("gui.genecore.status.copy_tier_too_low");
        }
        if (status == RNA_UNAVAILABLE) {
            return Component.translatable("gui.genecore.status.rna_unavailable");
        }
        if (status == RNA_EXPIRED) {
            return Component.translatable("gui.genecore.status.rna_expired");
        }
        if (status == PROTEIN_NOT_DEFINED) {
            return Component.translatable("gui.genecore.status.protein_not_defined");
        }
        if (status == PROTEIN_NOT_MATERIALIZABLE) {
            return Component.translatable("gui.genecore.status.protein_not_materializable");
        }
        if (status == NEEDS_REAGENT) {
            return Component.translatable("gui.genecore.status.needs_reagent");
        }
        if (status == REAGENT_NOT_SINGLE) {
            return Component.translatable("gui.genecore.status.reagent_not_single");
        }
        if (status == SELECTOR_REQUIRED) {
            return Component.translatable("gui.genecore.status.selector_required");
        }
        if (status == SELECTOR_NOT_SINGLE) {
            return Component.translatable("gui.genecore.status.selector_not_single");
        }
        if (status == LAST_COPY) {
            return Component.translatable("gui.genecore.status.last_copy");
        }
        if (status == GENE_LIMIT_REACHED) {
            return Component.translatable("gui.genecore.status.gene_limit_reached");
        }
        if (status == SAME_GENE) {
            return Component.translatable("gui.genecore.status.same_gene");
        }
        if (status < 0 || status >= KEYS.length) {
            return Component.translatable("gui.genecore.status.idle");
        }
        return Component.translatable("gui.genecore.status." + KEYS[status]);
    }

    /** ARGB text colour for a status code. */
    public static int color(int status) {
        return switch (status) {
            case WORKING, READY, READY_START -> 0xFF7DF0BE;
            case COMPLETE -> 0xFF7FE9F2;
            case NO_ENERGY, CONFLICT, INCOMPATIBLE, INVALID_INPUT, NO_SPACE,
                    UNSUPPORTED_SAMPLE, UNKNOWN_GENE, UNSUPPORTED_GENE, DUPLICATE_GENE, GENE_NOT_PRESENT,
                    SAMPLE_NOT_EDITED, EMPTY_GENES, SAMPLE_REQUIRED, NO_MATERIAL, CONFIG_ERROR,
                    COPY_TIER_TOO_LOW, RNA_EXPIRED, PROTEIN_NOT_DEFINED,
                    PROTEIN_NOT_MATERIALIZABLE, NEEDS_REAGENT, REAGENT_NOT_SINGLE, SELECTOR_REQUIRED,
                    SELECTOR_NOT_SINGLE, LAST_COPY, GENE_LIMIT_REACHED, SAME_GENE -> 0xFFFF7A6B;
            case OUTPUT_BLOCKED, NO_RECIPE, NO_VECTOR, MISSING_MATERIAL,
                    NO_OWNER, RNA_UNAVAILABLE -> 0xFFFFC45C;
            default -> 0xFFB8C4CE;
        };
    }
}
