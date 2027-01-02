package com.genecore.api;

/**
 * Gameplay mechanics that expose an open hook point to addons/integration mods.
 *
 * <p>Every point runs through one deterministic pipeline: hooks are sorted by priority
 * (higher first), then addon load order (later loaded first), then hook id. A hook can mutate
 * {@link MechanicContext#data()}, change {@link MechanicContext#value()}, return
 * {@link MechanicResult#replace(Object)} to finish immediately with a replacement, or return
 * {@link MechanicResult#cancel()} to disable the core default. {@link ExtensionOverrides#replaceMechanic}
 * registers a hook that owns the point and skips the core default unless it itself passes the
 * decision to lower hooks.</p>
 */
public enum MechanicPoint {
    /** Active gene expression decision. Context data: species, stage. Value: ExpressionResult. */
    GENE_EXPRESSION("genecore:gene_expression"),
    /** Species compatibility of a single gene. Context data: gene, species. Value: Boolean. */
    GENE_COMPATIBILITY("genecore:gene_compatibility"),
    /** Pair compatibility/conflict relation. Context data: geneA, geneB. Value: GeneCompatibility. */
    GENE_CONFLICT("genecore:gene_conflict"),
    /** Mutation roll resolution. Context data: species, genes, source, roll, pick. Value: MutationRiskEngine.Result. */
    MUTATION_RESULT("genecore:mutation_result"),
    /** Sample extraction outputs. Context data: mode ("extra"/"guaranteed"), species, storedGenes. Value: gene id collection. */
    SAMPLE_EXTRACTION("genecore:sample_extraction"),
    /** Embryo editor prediction. Context data: species, baseGenes, addedGenes. Value: EmbryoEditorPreview.Result. */
    EMBRYO_PREVIEW("genecore:embryo_preview"),
    /** Machine processing duration. Context data: machine, baseTime. Value: Integer ticks. */
    MACHINE_PROCESSING("genecore:machine_processing"),
    /** Machine cycle energy cost. Context data: machine, baseEnergy. Value: Integer FE. */
    MACHINE_ENERGY("genecore:machine_energy"),
    /** Unified effect resolution. Context data: species, input, expression, context. Value: EffectResolution. */
    EFFECT_RESOLUTION("genecore:effect_resolution"),
    /** Unified appearance resolution. Context data: species, input, expression. Value: ResolvedAppearance. */
    APPEARANCE_RESOLUTION("genecore:appearance_resolution"),
    /** Final phenotype resolution. Context data: species, input, expression, resolution, appearance. Value: ResolvedPhenotype. */
    PHENOTYPE_RESOLUTION("genecore:phenotype_resolution"),
    /** Ability execution entry. Context data: species, ability, executable. Value: Boolean allowed. */
    ABILITY_EXECUTION("genecore:ability_execution"),
    /** Appearance adapter extension hook (client/renderer safe data only). Context data: species, trait. Value: adapter spec. */
    APPEARANCE_ADAPTATION("genecore:appearance_adaptation");

    private final String id;

    MechanicPoint(String id) {
        this.id = id;
    }

    public String id() {
        return this.id;
    }
}
