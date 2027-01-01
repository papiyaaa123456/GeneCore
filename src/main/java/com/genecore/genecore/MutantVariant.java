package com.genecore.genecore;

import java.util.List;

import javax.annotation.Nullable;

/**
 * The three original natural mutant species. Each is now a real native GeneCore entity (with its
 * own entity type, spawn egg, dedicated sample and natural signature gene) while retaining legacy
 * classification for pre-Stage-32 vanilla animals that still express a trigger gene.
 */
public enum MutantVariant {
    LUMINOUS_CHICKEN("luminous_chicken", GeneCatalog.SPECIES_LUMINOUS_CHICKEN, GeneCatalog.LUMINOUS,
            List.of(GeneCatalog.LUMINOUS)),
    THORN_COW("thorn_cow", GeneCatalog.SPECIES_THORN_COW, GeneCatalog.THORN_ARMOR,
            List.of(GeneCatalog.THORN_ARMOR, GeneCatalog.ARMOR)),
    FROST_CRYSTAL_SHEEP("frost_crystal_sheep", GeneCatalog.SPECIES_FROST_CRYSTAL_SHEEP, GeneCatalog.FROST_ADAPTATION,
            List.of(GeneCatalog.FROST_ADAPTATION, GeneCatalog.CRYSTAL));

    private final String id;
    private final String species;
    private final String primaryTriggerGene;
    private final List<String> triggerGenes;

    MutantVariant(String id, String species, String primaryTriggerGene, List<String> triggerGenes) {
        this.id = id;
        this.species = species;
        this.primaryTriggerGene = primaryTriggerGene;
        this.triggerGenes = List.copyOf(triggerGenes);
    }

    public String id() {
        return this.id;
    }

    public String species() {
        return this.species;
    }

    /** Deterministic natural signature gene carried by this species. */
    public String primaryTriggerGene() {
        return this.primaryTriggerGene;
    }

    /** Any one of these active genes produces the variant (see {@link MutantVariantEngine}). */
    public List<String> triggerGenes() {
        return this.triggerGenes;
    }

    public String nameKey() {
        return "gui.genecore.variant." + this.id + ".name";
    }

    public String effectKey() {
        return "gui.genecore.variant." + this.id + ".effect";
    }

    public String sourceKey() {
        return "gui.genecore.variant." + this.id + ".source";
    }

    @Nullable
    public static MutantVariant byId(String id) {
        if (id == null) {
            return null;
        }
        for (MutantVariant variant : values()) {
            if (variant.id.equals(id)) {
                return variant;
            }
        }
        return null;
    }
}
