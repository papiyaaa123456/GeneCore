package com.genecore.foundation.cell;

import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import com.genecore.foundation.core.FoundationVersion;
import com.genecore.foundation.gene.Genome;

/**
 * Totipotent cell value object (Stage 20). A cell keeps the original species identity and a full
 * genome that may be edited or mutagenised before culture. Cross-species DNA fusion, hybrid cells
 * and artificial species creation are explicitly out of scope for the main mod.
 */
public record TotipotentCell(int schemaVersion, String cellId, String speciesId, Genome genome,
        CellOrigin origin) {

    public static final Codec<TotipotentCell> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.INT.optionalFieldOf("schema", FoundationVersion.TOTIPOTENT_CELL_SCHEMA)
                    .forGetter(TotipotentCell::schemaVersion),
            Codec.STRING.optionalFieldOf("cell_id", "").forGetter(TotipotentCell::cellId),
            Codec.STRING.optionalFieldOf("species", "").forGetter(TotipotentCell::speciesId),
            Genome.CODEC.optionalFieldOf("genome", Genome.empty()).forGetter(TotipotentCell::genome),
            Codec.STRING.optionalFieldOf("origin", CellOrigin.FERTILIZED_EGG.name())
                    .forGetter(cell -> cell.origin().name())
    ).apply(inst, (schema, id, species, genome, origin) -> new TotipotentCell(schema, id, species, genome,
            CellOrigin.byName(origin))));

    public TotipotentCell {
        schemaVersion = schemaVersion <= 0 ? FoundationVersion.TOTIPOTENT_CELL_SCHEMA : schemaVersion;
        cellId = cellId == null ? "" : cellId.trim();
        speciesId = speciesId == null ? "" : speciesId.trim();
        genome = genome == null ? Genome.empty() : genome;
        origin = origin == null ? CellOrigin.FERTILIZED_EGG : origin;
    }

    public static TotipotentCell create(String cellId, String speciesId, Genome genome, CellOrigin origin) {
        return new TotipotentCell(FoundationVersion.TOTIPOTENT_CELL_SCHEMA, cellId, speciesId, genome, origin);
    }

    public static TotipotentCell fromFertilizedEgg(String cellId, String speciesId, Genome genome) {
        return create(cellId, speciesId, genome, CellOrigin.FERTILIZED_EGG);
    }

    public static TotipotentCell fromEmbryo(String cellId, String speciesId, Genome genome) {
        return create(cellId, speciesId, genome, CellOrigin.EMBRYO);
    }

    /** High-tier device path: somatic genomes can be reprogrammed into a totipotent cell. */
    public static Optional<TotipotentCell> reprogramFromSomatic(String cellId, String speciesId, Genome genome) {
        if (speciesId == null || speciesId.isBlank() || genome == null) {
            return Optional.empty();
        }
        return Optional.of(create(cellId, speciesId, genome, CellOrigin.REPROGRAMMED_SOMATIC));
    }

    public boolean valid() {
        return !this.cellId.isEmpty() && !this.speciesId.isEmpty();
    }

    /** Returns a copy with an edited / mutated genome (cell identity and species stay untouched). */
    public TotipotentCell withGenome(Genome newGenome) {
        return new TotipotentCell(this.schemaVersion, this.cellId, this.speciesId, newGenome, this.origin);
    }

    public TotipotentCell withCellId(String newCellId) {
        return new TotipotentCell(this.schemaVersion, newCellId, this.speciesId, this.genome, this.origin);
    }
}
