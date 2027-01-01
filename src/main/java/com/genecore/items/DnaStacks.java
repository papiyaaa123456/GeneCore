package com.genecore.items;

import java.util.ArrayList;
import java.util.List;

import com.genecore.foundation.core.FoundationVersion;
import com.genecore.foundation.dna.DnaData;
import com.genecore.foundation.dna.DnaDataType;
import com.genecore.foundation.dna.DnaGeneEntry;
import com.genecore.foundation.dna.DnaService;
import com.genecore.genecore.GeneticProfile;
import com.genecore.foundation.gene.GeneRegistry;
import com.genecore.foundation.gene.Genome;
import com.genecore.registry.ModDataComponents;
import com.genecore.registry.ModItems;

import net.minecraft.world.item.ItemStack;

/**
 * Helpers for the single fixed DNA sample-tube item {@code genecore:dna_sample_tube}. The immutable
 * {@link DnaData} component is canonical; legacy single-gene {@code genecore:gene} / multi-gene
 * {@code genecore:genes} components are only read as a fallback when migrating old saves and old
 * datapack extraction recipes. Single-gene, multi-gene and complete-genome DNA all use this one id.
 */
public final class DnaStacks {
    private DnaStacks() {
    }

    public static boolean isDna(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.is(ModItems.DNA_SAMPLE_TUBE.get());
    }

    public static ItemStack of(DnaData data) {
        if (data == null || data.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = new ItemStack(ModItems.DNA_SAMPLE_TUBE.get());
        write(stack, data);
        return stack;
    }

    public static ItemStack ofGene(String geneId, String sourceKind, String speciesId, String detail) {
        DnaService.Result result = DnaService.single(geneId, sourceKind, speciesId, detail);
        return result.ok() ? of(result.data()) : ItemStack.EMPTY;
    }

    public static ItemStack ofExtraction(String geneId, String speciesId, String individualDetail) {
        return ofGene(geneId, "animal_extraction", speciesId, individualDetail);
    }

    /** Writes canonical DNA data onto a DNA sample tube and clears legacy carrier components. */
    public static void write(ItemStack stack, DnaData data) {
        if (stack == null || stack.isEmpty() || data == null) {
            return;
        }
        stack.set(ModDataComponents.DNA_DATA.get(), data);
        stack.remove(ModDataComponents.GENE.get());
        stack.remove(ModDataComponents.GENES.get());
        stack.remove(ModDataComponents.SPECIES.get());
    }

    /** Reads unified DNA payload from a DNA sample tube, adapting legacy components when needed. */
    public static DnaData dataOf(ItemStack stack) {
        if (!isDna(stack)) {
            return null;
        }
        DnaData stored = stack.get(ModDataComponents.DNA_DATA.get());
        if (stored != null && !stored.isEmpty()) {
            return stored;
        }
        String species = stack.get(ModDataComponents.SPECIES.get());
        String legacyGene = stack.get(ModDataComponents.GENE.get());
        if (legacyGene != null && !legacyGene.isBlank() && GeneRegistry.exists(legacyGene)) {
            return DnaData.single(legacyGene, "legacy_gene_component", species == null ? "" : species, "");
        }
        List<String> legacyGenes = stack.get(ModDataComponents.GENES.get());
        if (legacyGenes != null && !legacyGenes.isEmpty()) {
            List<String> valid = new ArrayList<>();
            for (String id : legacyGenes) {
                if (GeneRegistry.exists(id)) {
                    valid.add(GeneRegistry.normalize(id));
                }
            }
            if (!valid.isEmpty()) {
                return DnaData.fromGeneIds(valid, "legacy_genes_component", species == null ? "" : species, "");
            }
        }
        return null;
    }

    public static DnaData validDataOf(ItemStack stack) {
        DnaData data = dataOf(stack);
        if (data == null) {
            return null;
        }
        DnaService.Result check = DnaService.validate(data);
        return check.ok() ? check.data() : null;
    }

    /** Returns a DNA payload with identical genes/type/species but new provenance metadata. */
    public static DnaData withSource(DnaData data, String sourceKind, String sourceDetail) {
        if (data == null) {
            return null;
        }
        return new DnaData(data.schemaVersion(), data.type(), data.genes(), sourceKind,
                data.sourceSpecies(), sourceDetail);
    }

    public static String summary(DnaData data) {
        if (data == null || data.isEmpty()) {
            return "empty";
        }
        if (data.isSingleGene()) {
            return data.geneIds().get(0);
        }
        if (data.type() == DnaDataType.COMPLETE_GENOME) {
            return "complete_genome:" + data.distinctGenes();
        }
        return "multi_gene:" + data.distinctGenes();
    }

    /** Adapts a legacy GeneticProfile into a complete-genome DNA payload (for migration adapters). */
    public static DnaData fromProfile(GeneticProfile profile) {
        if (profile == null) {
            return null;
        }
        Genome genome = profile.genome();
        List<DnaGeneEntry> entries = new ArrayList<>();
        for (String geneId : genome.allGeneIds()) {
            if (GeneRegistry.exists(geneId)) {
                entries.add(new DnaGeneEntry(geneId, 1));
            }
        }
        if (entries.isEmpty()) {
            return null;
        }
        return new DnaData(FoundationVersion.DNA_DATA_SCHEMA, DnaDataType.COMPLETE_GENOME, entries,
                "genome_import", "", "");
    }
}
