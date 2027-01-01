package com.genecore.items;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import com.genecore.foundation.core.FoundationVersion;
import com.genecore.foundation.dna.DnaData;
import com.genecore.foundation.dna.DnaDataType;
import com.genecore.foundation.dna.DnaGeneEntry;
import com.genecore.foundation.dna.DnaSample;
import com.genecore.foundation.dna.DnaSampleService;
import com.genecore.foundation.dna.DnaService;
import com.genecore.foundation.gene.GeneAllele;
import com.genecore.foundation.gene.GeneRegistry;
import com.genecore.foundation.gene.Genome;
import com.genecore.genecore.Gene;
import com.genecore.genecore.GeneCatalog;
import com.genecore.registry.ModDataComponents;
import com.genecore.registry.ModItems;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Helpers to read/write genetic data stored on item stacks.
 */
public final class GeneCoreStacks {
    private GeneCoreStacks() {
    }

    public static ItemStack withGene(Item item, String geneId) {
        if (item == ModItems.DNA_SAMPLE_TUBE.get()) {
            DnaService.Result single = DnaService.single(geneId, "gene_sample", "", "");
            if (single.ok()) {
                return DnaStacks.of(single.data());
            }
        }
        ItemStack stack = new ItemStack(item);
        stack.set(ModDataComponents.GENE.get(), GeneCatalog.normalize(geneId));
        return stack;
    }

    /** Gene id stored on a single-gene carrier (DNA sample tube, injector, legacy component), or null. */
    public static String geneOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        if (DnaStacks.isDna(stack)) {
            DnaData data = DnaStacks.dataOf(stack);
            if (data == null) {
                return null;
            }
            return data.distinctGenes() == 1 ? data.geneIds().get(0) : null;
        }
        if (SampleTubeStacks.isRnaTube(stack)) {
            return SampleTubeStacks.rnaGeneId(stack);
        }
        String id = stack.get(ModDataComponents.GENE.get());
        return id == null ? null : GeneCatalog.normalize(id);
    }

    /** All gene ids encoded in an item stack (single-gene items, embryos, scan reports, samples). */
    public static List<String> genesOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return List.of();
        }
        Item item = stack.getItem();
        if (DnaStacks.isDna(stack)) {
            DnaData data = DnaStacks.dataOf(stack);
            if (data == null) {
                return List.of();
            }
            List<String> out = new ArrayList<>();
            for (String id : data.geneIds()) {
                if (GeneCatalog.exists(id)) {
                    out.add(id);
                }
            }
            return out;
        }
        if (SampleTubeStacks.isRnaTube(stack)) {
            String g = SampleTubeStacks.rnaGeneId(stack);
            return g != null && GeneCatalog.exists(g) ? List.of(g) : List.of();
        }
        if (SampleTubeStacks.isProteinTube(stack)) {
            var protein = SampleTubeStacks.proteinData(stack);
            if (protein == null) {
                return List.of();
            }
            var def = com.genecore.foundation.biology.ProteinRegistry.get(protein.proteinId());
            return def != null && GeneCatalog.exists(def.sourceGene()) ? List.of(def.sourceGene()) : List.of();
        }
        if (item instanceof CulturedEmbryoItem || item instanceof SampleItem) {
            List<String> stored = stack.get(ModDataComponents.GENES.get());
            if (stored != null) {
                List<String> out = new ArrayList<>();
                for (String id : stored) {
                    String norm = GeneCatalog.normalize(id);
                    if (GeneCatalog.exists(norm)) {
                        out.add(norm);
                    }
                }
                return out;
            }
            if (item instanceof SampleItem sample) {
                String species = sample.species(stack);
                if (species == null) {
                    return List.of();
                }
                List<String> out = new ArrayList<>();
                for (Gene g : GeneCatalog.naturalGenesOf(species)) {
                    out.add(g.id());
                }
                return out;
            }
            return List.of();
        }
        return List.of();
    }

    /**
     * Raw gene ids carried by a sample stack: the stored {@code genecore:genes} component for an
     * edited/cultured sample, or the species' natural genes for an unedited sample. Used by the
     * Gene Editor so the output keeps every existing gene in order, including ones it cannot edit.
     */
    public static List<String> rawGenesOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return List.of();
        }
        List<String> stored = stack.get(ModDataComponents.GENES.get());
        if (stored != null) {
            return List.copyOf(stored);
        }
        if (stack.getItem() instanceof SampleItem sample) {
            String species = sample.species(stack);
            if (species == null) {
                return List.of();
            }
            List<String> out = new ArrayList<>();
            for (Gene g : GeneCatalog.naturalGenesOf(species)) {
                out.add(g.id());
            }
            return out;
        }
        return List.of();
    }

    /** Species id encoded in an item stack, or null. */
    public static String speciesOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        Item item = stack.getItem();
        if (DnaStacks.isDna(stack)) {
            DnaData data = DnaStacks.dataOf(stack);
            if (data != null && data.hasSourceSpecies()) {
                return data.sourceSpecies();
            }
            String legacy = stack.get(ModDataComponents.GENE.get());
            Gene gene = GeneCatalog.get(legacy);
            return gene == null ? null : gene.sourceSpecies();
        }
        if (SampleTubeStacks.isSampleTube(stack)) {
            Gene gene = GeneCatalog.get(geneOf(stack));
            return gene == null ? null : gene.sourceSpecies();
        }
        if (item instanceof SampleItem sample) {
            return sample.species(stack);
        }
        if (item instanceof EmbryoItem embryo) {
            return embryo.species(stack);
        }
        if (item instanceof CulturedEmbryoItem) {
            return stack.get(ModDataComponents.SPECIES.get());
        }
        return null;
    }

    /** Stage 12 hybrid embryo factory carrying species, genes, mutation trace and parents. */
    public static ItemStack hybridEmbryo(Item item, String species, List<String> genes,
            String mutationSource, String mutationGene, String parentsSummary) {
        ItemStack stack = culturedEmbryo(item, species, genes, mutationSource, mutationGene);
        if (parentsSummary != null && !parentsSummary.isBlank()) {
            String safe = parentsSummary.length() <= 256 ? parentsSummary : parentsSummary.substring(0, 256);
            stack.set(ModDataComponents.HYBRID_PARENTS.get(), safe);
        }
        return stack;
    }

    /**
     * Creates a dedicated biological-sample stack for a naturally occurring mutant species, or an
     * empty stack when the species has no sample item (vanilla hosts no longer carry samples).
     */
    public static ItemStack sampleOf(String species) {
        return sampleOf(species, List.of());
    }

    /**
     * Creates a biological-sample stack carrying its species and an explicit captured gene list.
     * The sampler uses this overload so samples taken from mutated or edited creatures keep both
     * the species' natural genes and the individual's extra profile genes.
     */
    public static ItemStack sampleOf(String species, List<String> capturedGenes) {
        Item item = ModItems.sampleForSpecies(species);
        if (item == null) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = new ItemStack(item);
        if (species != null && !species.isBlank()) {
            stack.set(ModDataComponents.SPECIES.get(), species);
        }
        if (capturedGenes != null && !capturedGenes.isEmpty()) {
            stack.set(ModDataComponents.GENES.get(), List.copyOf(capturedGenes));
        }
        return stack;
    }

    /** Creates a unified base-embryo stack carrying its species in the data component. */
    public static ItemStack baseEmbryo(String species) {
        ItemStack stack = new ItemStack(ModItems.EMBRYO.get());
        if (species != null && !species.isBlank()) {
            stack.set(ModDataComponents.SPECIES.get(), species);
        }
        return stack;
    }

    public static Component speciesName(String speciesId) {
        if (speciesId == null) {
            return Component.translatable("species.genecore.unknown");
        }
        return Component.translatable("species." + speciesId.replace(':', '.').replace('/', '.'));
    }

    /** Gene display name, used in messages and the codex. */
    public static Component geneLabel(String geneId) {
        Gene gene = GeneCatalog.get(geneId);
        if (gene == null) {
            return Component.literal(String.valueOf(geneId));
        }
        return Component.translatable(gene.nameKey());
    }

    /** Stage 12 combination names currently matching a real gene list (empty if none). */
    public static MutableComponent combinationNames(Collection<String> genes) {
        MutableComponent out = Component.empty();
        boolean first = true;
        for (com.genecore.compat.CombinationGene combo : com.genecore.compat.CombinationGeneRegistry.matchAll(genes)) {
            if (!first) {
                out.append(Component.literal(", ").withStyle(ChatFormatting.DARK_GRAY));
            }
            out.append(Component.translatable("gui.genecore.combination." + combo.id() + ".name"));
            first = false;
        }
        return out;
    }

    public static MutableComponent geneList(Collection<String> geneIds) {
        MutableComponent out = Component.empty();
        boolean first = true;
        for (String id : geneIds) {
            if (!first) {
                out.append(Component.literal(", ").withStyle(ChatFormatting.DARK_GRAY));
            }
            out.append(geneLabel(id));
            first = false;
        }
        if (first) {
            out.append(Component.translatable("tooltip.genecore.none").withStyle(ChatFormatting.DARK_GRAY));
        }
        return out;
    }

    /** Creates a cultured embryo stack with species + genes components. */
    public static ItemStack culturedEmbryo(Item item, String species, List<String> genes) {
        return culturedEmbryo(item, species, genes, "", "");
    }

    public static ItemStack culturedEmbryo(Item item, String species, List<String> genes,
            String mutationSource, String mutationGene) {
        ItemStack stack = new ItemStack(item);
        stack.set(ModDataComponents.SPECIES.get(), species);
        stack.set(ModDataComponents.GENES.get(), List.copyOf(genes));
        applyMutationMetadata(stack, mutationSource, mutationGene);
        stack.set(DataComponents.RARITY, net.minecraft.world.item.Rarity.UNCOMMON);
        return stack;
    }

    private static void applyMutationMetadata(ItemStack stack, String mutationSource, String mutationGene) {
        if (mutationSource != null && !mutationSource.isBlank()
                && mutationGene != null && !mutationGene.isBlank()) {
            stack.set(ModDataComponents.MUTATION_SOURCE.get(), mutationSource);
            stack.set(ModDataComponents.MUTATION_GENE.get(), GeneCatalog.normalize(mutationGene));
        }
    }
    /**
     * Creates a new edited sample stack from an input sample without mutating the input. The
     * output keeps the same sample item/species and stores its complete gene list through the
     * same {@code genecore:species} + {@code genecore:genes} components used by cultured embryos
     * and scan reports.
     */
    public static ItemStack editedSample(ItemStack input, List<String> genes) {
        return editedSample(input, genes, "", "");
    }

    public static ItemStack editedSample(ItemStack input, List<String> genes,
            String mutationSource, String mutationGene) {
        ItemStack stack = input.copyWithCount(1);
        String species = speciesOf(input);
        if (species != null) {
            stack.set(ModDataComponents.SPECIES.get(), species);
        }
        stack.set(ModDataComponents.GENES.get(), List.copyOf(genes));
        // Preserve an earlier trace unless this edit introduced a new mutation.
        applyMutationMetadata(stack, mutationSource, mutationGene);
        stack.set(DataComponents.RARITY, net.minecraft.world.item.Rarity.UNCOMMON);
        return stack;
    }

    // ---- Stage 19: unified DNA sample view over the existing item component layout ----
    // The legacy components (species/genes/mutation_*) remain the storage format, so old
    // saves keep loading. These helpers expose the same data as the foundation DnaSample model.

    /** Builds the unified foundation DNA sample from the item's existing data components. */
    public static DnaSample dnaSampleOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return DnaSample.extract("", Genome.empty());
        }
        if (DnaStacks.isDna(stack)) {
            DnaData data = DnaStacks.dataOf(stack);
            if (data != null) {
                String species = data.hasSourceSpecies() ? data.sourceSpecies() : speciesOf(stack);
                List<GeneAllele> alleles = new ArrayList<>(data.distinctGenes());
                for (String id : data.geneIds()) {
                    alleles.add(new GeneAllele(id, false));
                }
                return new DnaSample(FoundationVersion.DNA_SAMPLE_SCHEMA, species == null ? "" : species, alleles,
                        data.sourceKind(), "");
            }
        }
        String species = speciesOf(stack);
        List<String> genes = genesOf(stack);
        List<GeneAllele> alleles = new ArrayList<>(genes.size());
        for (String id : genes) {
            alleles.add(new GeneAllele(id, false));
        }
        String source = stack.get(ModDataComponents.MUTATION_SOURCE.get());
        String mutationGene = stack.get(ModDataComponents.MUTATION_GENE.get());
        return new DnaSample(FoundationVersion.DNA_SAMPLE_SCHEMA, species == null ? "" : species, alleles,
                source == null ? "" : source, mutationGene == null ? "" : mutationGene);
    }

    /** Writes a unified DNA sample back onto a copy of the stack (same component layout). */
    public static ItemStack withDnaSample(ItemStack stack, DnaSample sample) {
        if (stack == null || stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack out = stack.copyWithCount(1);
        writeDnaSample(out, sample);
        return out;
    }

    /** Applies a successful {@link DnaSampleService} edit result onto the stack in place. */
    public static boolean applySampleEdit(ItemStack stack, DnaSampleService.EditResult result) {
        if (stack == null || stack.isEmpty() || result == null || !result.success() || result.sample() == null) {
            return false;
        }
        writeDnaSample(stack, result.sample());
        return true;
    }

    private static void writeDnaSample(ItemStack out, DnaSample sample) {
        DnaSample safe = sample == null ? DnaSample.extract("", Genome.empty()) : sample;
        boolean unifiedDna = DnaStacks.isDna(out) || out.has(ModDataComponents.DNA_DATA.get());
        if (unifiedDna) {
            DnaData old = out.get(ModDataComponents.DNA_DATA.get());
            List<DnaGeneEntry> entries = new ArrayList<>();
            for (String geneId : safe.geneIds()) {
                if (!GeneRegistry.exists(geneId)) {
                    continue;
                }
                int count = old == null ? 1 : Math.max(1, old.countOf(geneId));
                entries.add(new DnaGeneEntry(geneId, count));
            }
            String sourceKind = old != null ? old.sourceKind()
                    : (safe.hasMutationTrace() ? "mutagen_edit" : "sample_edit");
            String detail = safe.hasMutationTrace()
                    ? safe.mutationSource() + ":" + safe.mutationGene() : (old != null ? old.sourceDetail() : "");
            DnaData next = new DnaData(old != null ? old.schemaVersion() : FoundationVersion.DNA_DATA_SCHEMA,
                    old != null && old.isCompleteGenome() ? DnaDataType.COMPLETE_GENOME : null,
                    entries, sourceKind, safe.speciesId(), detail);
            DnaStacks.write(out, next);
        }
        if (!safe.speciesId().isEmpty()) {
            out.set(ModDataComponents.SPECIES.get(), safe.speciesId());
        }
        out.set(ModDataComponents.GENES.get(), List.copyOf(safe.geneIds()));
        if (safe.hasMutationTrace()) {
            applyMutationMetadata(out, safe.mutationSource(), safe.mutationGene());
        } else {
            out.remove(ModDataComponents.MUTATION_SOURCE.get());
            out.remove(ModDataComponents.MUTATION_GENE.get());
        }
        out.set(DataComponents.RARITY, net.minecraft.world.item.Rarity.UNCOMMON);
    }
}

