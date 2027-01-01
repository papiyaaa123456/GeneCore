package com.genecore.genecore;

import com.genecore.extension.ExtensionPlatform;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Pure-Java validation and spawn-offset rules for the single embryo pipeline
 * ({@code genecore:embryo_culture_chamber} / {@code genecore:incubator}). Edited embryos hatch
 * exclusively inside the growth chamber; direct hotbar use is rejected. Kept free of Minecraft
 * classes so the logic can be checked without launching the game.
 *
 * <p>All embryo-capable species (the five vanilla hosts plus the seven naturally occurring
 * mutant species) have base embryos, embryo-culture recipes, native genes and spawnable
 * entities. Embryo culture and incubation share this one gate; vanilla hosts no longer provide
 * biological samples, their species-tagged base embryos remain available for legacy stacks.</p>
 */
public final class EmbryoIncubationLogic {
    public static final Set<String> SUPPORTED_SPECIES = Set.of(
            GeneCatalog.SPECIES_CHICKEN, GeneCatalog.SPECIES_COW, GeneCatalog.SPECIES_SHEEP,
            GeneCatalog.SPECIES_HORSE, GeneCatalog.SPECIES_VILLAGER,
            GeneCatalog.SPECIES_LUMINOUS_CHICKEN, GeneCatalog.SPECIES_THORN_COW,
            GeneCatalog.SPECIES_FROST_CRYSTAL_SHEEP, GeneCatalog.SPECIES_FROSTHORN_RAM,
            GeneCatalog.SPECIES_EMBERBACK_BOAR, GeneCatalog.SPECIES_CRYSTALBACK_BORER,
            GeneCatalog.SPECIES_LUMEN_WEAVER);
    /** Backwards-compatible alias emphasizing that finished embryos share the same species gate. */
    public static final Set<String> HATCHABLE_SPECIES = SUPPORTED_SPECIES;
    public static final Set<String> OPTIONAL_MATERIAL_IDS = Set.of(
            "genecore:embryo_capsule", "genecore:culture_medium");
    public static final int INCUBATION_TIME = 200;
    public static final int SPAWN_SEARCH_RADIUS = 3;

    public enum Result {
        OK,
        UNSUPPORTED_SPECIES,
        SAMPLE_NOT_EDITED,
        EMPTY_GENES,
        UNKNOWN_GENE
    }

    public record Outcome(Result result, String species, List<String> genes) {
        public Outcome {
            species = species == null ? "" : species;
            genes = genes == null ? List.of() : List.copyOf(genes);
        }

        public boolean ok() {
            return this.result == Result.OK;
        }
    }

    private static final List<int[]> SPAWN_OFFSETS = buildSpawnOffsets();

    private EmbryoIncubationLogic() {
    }

    /**
     * Shared validation helper for an edited sample payload (species + stored gene list), retained
     * for compatibility with callers/addons. Active embryo production uses the data-driven
     * embryo-culture chamber and incubator, which both apply the same species gate.
     */
    public static Outcome validate(String species, boolean edited, List<String> genes) {
        return validate(species, edited, genes, SUPPORTED_SPECIES);
    }

    /**
     * Validates a finished cultured embryo for hatching inside the Embryo Growth Chamber.
     * Uses the same unified species gate as embryo culture and the Incubator machine.
     */
    public static Outcome validateEmbryo(String species, List<String> genes) {
        return validate(species, genes != null, genes, HATCHABLE_SPECIES);
    }

    private static Outcome validate(String species, boolean edited, List<String> genes,
            Set<String> baseSpecies) {
        if (!isSpeciesIn(species, baseSpecies)) {
            return new Outcome(Result.UNSUPPORTED_SPECIES, species, List.of());
        }
        if (!edited) {
            return new Outcome(Result.SAMPLE_NOT_EDITED, species, List.of());
        }
        if (genes == null || genes.isEmpty()) {
            return new Outcome(Result.EMPTY_GENES, species, List.of());
        }
        List<String> normalized = new ArrayList<>(genes.size());
        for (String raw : genes) {
            if (raw == null || raw.isBlank()) {
                return new Outcome(Result.UNKNOWN_GENE, species, List.of());
            }
            String id = GeneCatalog.normalize(raw);
            if (!GeneCatalog.exists(id)) {
                return new Outcome(Result.UNKNOWN_GENE, species, List.of());
            }
            normalized.add(id);
        }
        return new Outcome(Result.OK, species, normalized);
    }

    public static boolean isSupportedSpecies(String species) {
        return isSpeciesIn(species, SUPPORTED_SPECIES);
    }

    public static boolean isHatchableSpecies(String species) {
        return isSupportedSpecies(species);
    }

    private static boolean isSpeciesIn(String species, Set<String> baseSpecies) {
        return species != null && (baseSpecies.contains(species) || ExtensionPlatform.isSpeciesSupported(species));
    }

    public static boolean isOptionalMaterialId(String itemId) {
        return itemId != null && OPTIONAL_MATERIAL_IDS.contains(itemId);
    }

    /** Ordered horizontal offsets from the player, nearest first, including the centre (0,0). */
    public static List<int[]> spawnOffsets() {
        return SPAWN_OFFSETS;
    }

    private static List<int[]> buildSpawnOffsets() {
        List<int[]> offsets = new ArrayList<>();
        for (int dx = -SPAWN_SEARCH_RADIUS; dx <= SPAWN_SEARCH_RADIUS; dx++) {
            for (int dz = -SPAWN_SEARCH_RADIUS; dz <= SPAWN_SEARCH_RADIUS; dz++) {
                offsets.add(new int[]{dx, dz});
            }
        }
        offsets.sort(Comparator.comparingInt((int[] o) -> o[0] * o[0] + o[1] * o[1])
                .thenComparingInt(o -> Math.abs(o[1]))
                .thenComparingInt(o -> o[0])
                .thenComparingInt(o -> o[1]));
        List<int[]> frozen = new ArrayList<>(offsets.size());
        for (int[] offset : offsets) {
            frozen.add(new int[]{offset[0], offset[1]});
        }
        return List.copyOf(frozen);
    }
}