package com.genecore.genecore;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.genecore.api.MechanicOutcome;
import com.genecore.api.MechanicPoint;
import com.genecore.compat.CombinationEngine;
import com.genecore.extension.ExtensionHooks;
import com.genecore.foundation.expression.ExpressionInput;
import com.genecore.foundation.expression.ExpressionResult;
import com.genecore.foundation.expression.ExpressionService;

/**
 * Pure-Java prediction used by the Embryo Editor GUI and by logic tests.
 *
 * <p>It combines an embryo's already stored genes (if the input is an edited embryo) with the
 * genes supplied by the DNA tubes, validates species compatibility / duplicates / conflicts,
 * evaluates the same unified expression rules used by living creatures and returns the predicted
 * active genes, combination and per-gene function lines. It never rolls the 4% random mutation
 * (that roll stays server-authoritative in the editor block entity), so the GUI always shows the
 * guaranteed base prediction.</p>
 */
public final class EmbryoEditorPreview {
    public enum Status {
        OK("gui.genecore.embryo_editor.status.ok"),
        NO_EMBRYO("gui.genecore.embryo_editor.status.no_embryo"),
        NO_GENE("gui.genecore.embryo_editor.status.no_gene"),
        INVALID_INPUT("gui.genecore.embryo_editor.status.invalid_input"),
        INCOMPATIBLE("gui.genecore.embryo_editor.status.incompatible"),
        CONFLICT("gui.genecore.embryo_editor.status.conflict");

        private final String translationKey;

        Status(String translationKey) {
            this.translationKey = translationKey;
        }

        public String translationKey() {
            return this.translationKey;
        }
    }

    public record FunctionView(String geneId, String nameKey, String descriptionKey, boolean active) {
    }

    public record Result(Status status, String species, List<String> baseGenes, List<String> addedGenes,
            List<String> genes, List<String> activeGenes, List<FunctionView> functions,
            String combinationId, GeneticProfile profile) {
        public Result {
            species = species == null ? "" : species;
            baseGenes = List.copyOf(baseGenes);
            addedGenes = List.copyOf(addedGenes);
            genes = List.copyOf(genes);
            activeGenes = List.copyOf(activeGenes);
            functions = List.copyOf(functions);
            combinationId = combinationId == null ? "" : combinationId;
        }

        public boolean ok() {
            return this.status == Status.OK;
        }

        public boolean hasModel() {
            return !this.species.isBlank() && this.profile != null && !this.genes.isEmpty();
        }

        public boolean hasCombination() {
            return !this.combinationId.isBlank();
        }

        /** Unified phenotype resolved through the exact same pipeline as living entities. */
        public com.genecore.foundation.phenotype.ResolvedPhenotype phenotype() {
            return this.profile == null ? null : this.profile.resolvedPhenotype();
        }

        public com.genecore.foundation.phenotype.ResolvedAppearance appearance() {
            com.genecore.foundation.phenotype.ResolvedPhenotype p = phenotype();
            return p == null ? null : p.appearance();
        }

        public List<com.genecore.foundation.phenotype.ResolvedAttributeEffect> attributeEffects() {
            com.genecore.foundation.phenotype.ResolvedPhenotype p = phenotype();
            return p == null ? List.of() : p.attributes();
        }

        public List<com.genecore.foundation.phenotype.ResolvedMobEffect> mobEffects() {
            com.genecore.foundation.phenotype.ResolvedPhenotype p = phenotype();
            return p == null ? List.of() : p.mobEffects();
        }

        public List<com.genecore.foundation.phenotype.ResolvedAbility> abilities() {
            com.genecore.foundation.phenotype.ResolvedPhenotype p = phenotype();
            return p == null ? List.of() : p.resolvedAbilities();
        }
    }

    private EmbryoEditorPreview() {
    }

    public static Result compute(String species, List<String> baseGenes, List<String> addedGenes) {
        String safeSpecies = species == null ? "" : species.trim();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("species", safeSpecies);
        data.put("baseGenes", baseGenes == null ? List.of() : List.copyOf(baseGenes));
        data.put("addedGenes", addedGenes == null ? List.of() : List.copyOf(addedGenes));
        final Result[] originalResult = new Result[1];
        java.util.function.Supplier<Result> original = () -> {
            if (originalResult[0] == null) {
                originalResult[0] = computeDefault(safeSpecies, baseGenes, addedGenes);
            }
            return originalResult[0];
        };
        MechanicOutcome outcome = ExtensionHooks.mechanicLazy(MechanicPoint.EMBRYO_PREVIEW, safeSpecies, data,
                () -> original.get());
        if (outcome.failed()) {
            return new Result(Status.INVALID_INPUT, safeSpecies, List.of(), List.of(), List.of(), List.of(),
                    List.of(), "", null);
        }
        if (outcome.cancelled()) {
            return original.get();
        }
        return outcome.value() instanceof Result replaced ? replaced : original.get();
    }

    /**
     * Predicts the result of editing {@code species} with {@code baseGenes} (may be empty for a
     * base embryo) and {@code addedGenes} (from the 1-3 DNA slots, in slot order).
     */
    private static Result computeDefault(String species, List<String> baseGenes, List<String> addedGenes) {
        String safeSpecies = species == null ? "" : species.trim();
        List<String> safeBase = baseGenes == null ? List.of() : baseGenes;
        List<String> safeAdded = addedGenes == null ? List.of() : addedGenes;
        if (safeSpecies.isBlank()) {
            return new Result(Status.NO_EMBRYO, safeSpecies, List.of(), List.of(), List.of(), List.of(),
                    List.of(), "", null);
        }

        List<String> base = new ArrayList<>();
        for (String raw : safeBase) {
            Gene gene = GeneCatalog.get(raw);
            if (gene == null) {
                return new Result(Status.INVALID_INPUT, safeSpecies, base, List.of(), base, List.of(),
                        List.of(), "", null);
            }
            if (!base.contains(gene.id())) {
                base.add(gene.id());
            }
        }

        List<String> added = new ArrayList<>();
        List<String> combined = new ArrayList<>(base);
        for (String raw : safeAdded) {
            Gene gene = GeneCatalog.get(raw);
            if (gene == null) {
                return buildResult(Status.INVALID_INPUT, safeSpecies, base, added, combined);
            }
            if (!gene.isCompatibleWith(safeSpecies)) {
                return buildResult(Status.INCOMPATIBLE, safeSpecies, base, added, combined);
            }
            if (combined.contains(gene.id())) {
                return buildResult(Status.CONFLICT, safeSpecies, base, added, combined);
            }
            for (String other : combined) {
                if (GeneticProfile.conflicts(other, gene.id())) {
                    return buildResult(Status.CONFLICT, safeSpecies, base, added, combined);
                }
            }
            added.add(gene.id());
            combined.add(gene.id());
        }
        if (combined.isEmpty()) {
            return buildResult(Status.NO_GENE, safeSpecies, base, added, combined);
        }
        return buildResult(Status.OK, safeSpecies, base, added, combined);
    }

    private static Result buildResult(Status status, String species, List<String> base, List<String> added,
            List<String> combined) {
        // On an error, never show a misleading partial result from genes accepted before the
        // error: fall back to the already-existing embryo genes (empty for a base embryo).
        List<String> effective = status == Status.OK ? combined : base;
        if (effective.isEmpty()) {
            return new Result(status, species, base, added, List.of(), List.of(), List.of(), "", null);
        }
        GeneticProfile profile = new GeneticProfile();
        for (String geneId : effective) {
            profile.addInherited(geneId);
        }
        CombinationEngine.apply(profile, CombinationEngine.SOURCE_GENE_EDITING);
        ExpressionInput input = new ExpressionInput(species, profile.genome(), ExpressionInput.DEFAULT_STAGE,
                1.0f, profile.combinationId(), profile.expressionVersion());
        // Deterministic preview using the same unified expression + phenotype pipeline as living creatures.
        ExpressionResult evaluated = ExpressionService.evaluate(input);
        com.genecore.foundation.phenotype.ResolvedPhenotype phenotype =
                com.genecore.foundation.phenotype.PhenotypeResolver.resolve(input, evaluated);
        profile.updateActiveStates(evaluated.activeGenes());
        profile.setResolvedPhenotype(phenotype);
        profile.forceRefresh = false;

        Set<String> active = new LinkedHashSet<>(evaluated.activeGenes());
        List<FunctionView> functions = new ArrayList<>();
        for (String geneId : effective) {
            Gene gene = GeneCatalog.get(geneId);
            if (gene == null) {
                continue;
            }
            functions.add(new FunctionView(gene.id(), gene.nameKey(), gene.descriptionKey(),
                    active.contains(gene.id())));
        }
        List<String> activeList = new ArrayList<>();
        for (String geneId : effective) {
            if (active.contains(geneId)) {
                activeList.add(geneId);
            }
        }
        return new Result(status, species, base, added, effective, activeList, functions,
                profile.combinationId(), profile);
    }

    /** Whether the species id has a registered entity type on the current side (string-safe helper). */
    public static boolean looksLikeResourceLocation(String species) {
        if (species == null || species.isBlank() || !species.contains(":")) {
            return false;
        }
        String[] parts = species.split(":", 2);
        return !parts[0].isBlank() && !parts[1].isBlank();
    }
}
