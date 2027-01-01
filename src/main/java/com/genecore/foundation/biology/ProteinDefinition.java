package com.genecore.foundation.biology;

import com.genecore.foundation.gene.GeneRegistry;

/**
 * Functional protein translated from one gene's transcript.
 *
 * @param id         protein id, e.g. {@code crystal_lattice_protein}
 * @param type       internal (metabolism / organ / ability) or industrial (player-facing product)
 * @param sourceGene gene id whose transcript translates into this protein
 * @param organRole  organ/appearance role of an internal protein ("" when not an organ protein)
 * @param abilityId  biological ability granted by an internal protein ("" when none)
 * @param itemId     item produced from an industrial protein ("" for internal proteins)
 */
public record ProteinDefinition(String id, ProteinType type, String sourceGene, String organRole, String abilityId,
        String itemId) {

    public ProteinDefinition {
        id = id == null ? "" : id.trim();
        type = type == null ? ProteinType.INTERNAL : type;
        sourceGene = GeneRegistry.normalize(sourceGene);
        organRole = organRole == null ? "" : organRole.trim();
        abilityId = abilityId == null ? "" : abilityId.trim();
        itemId = itemId == null ? "" : itemId.trim();
    }

    public static ProteinDefinition internal(String id, String sourceGene, String organRole, String abilityId) {
        return new ProteinDefinition(id, ProteinType.INTERNAL, sourceGene, organRole, abilityId, "");
    }

    public static ProteinDefinition industrial(String id, String sourceGene, String itemId) {
        return new ProteinDefinition(id, ProteinType.INDUSTRIAL, sourceGene, "", "", itemId);
    }

    public boolean isIndustrial() {
        return this.type == ProteinType.INDUSTRIAL;
    }

    public boolean producesItem() {
        return this.isIndustrial() && !this.itemId.isEmpty();
    }
}
