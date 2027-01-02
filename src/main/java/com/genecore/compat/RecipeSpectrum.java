package com.genecore.compat;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.genecore.foundation.animal.AnimalData;
import com.genecore.foundation.animal.GrowthStageId;
import com.genecore.foundation.biology.ProteinDefinition;
import com.genecore.foundation.biology.ProteinRegistry;
import com.genecore.foundation.biology.ProteinSynthesis;
import com.genecore.foundation.biology.RnaData;
import com.genecore.foundation.biology.RnaType;
import com.genecore.foundation.biology.RnaTypeRegistry;
import com.genecore.foundation.breeding.BreedingRules;
import com.genecore.foundation.core.ProductionCapability;
import com.genecore.foundation.dna.BiologicalExtractData;
import com.genecore.foundation.gene.Genome;
import com.genecore.genecore.EmbryoIncubationLogic;
import com.genecore.genecore.Gene;
import com.genecore.genecore.GeneCatalog;
import com.genecore.items.AnimalFeeds;
import com.genecore.items.DnaStacks;
import com.genecore.items.ExtractStacks;
import com.genecore.items.GeneCoreStacks;
import com.genecore.items.ProteinStacks;
import com.genecore.items.SampleTubeStacks;
import com.genecore.items.Stage20Stacks;
import com.genecore.machine.BioProductionChamberBlockEntity;
import com.genecore.machine.PcrCyclerBlockEntity;
import com.genecore.recipe.ElectrophoresisRecipe;
import com.genecore.recipe.EmbryoCultureRecipe;
import com.genecore.recipe.GeneExtractionRecipe;
import com.genecore.recipe.GeneScanRecipe;
import com.genecore.recipe.IncubationRecipe;
import com.genecore.recipe.PcrRecipe;
import com.genecore.recipe.ReverseTranscriptionRecipe;
import com.genecore.registry.ModItems;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Builds concrete, data-component-tagged recipe-viewer entries for every GeneCore machine that
 * handles genes, RNA, proteins or embryos. Each entry carries the actual tagged input and output
 * stacks instead of a generic empty tube/embryo or a hard-coded chicken example, so JEI/EMI show
 * which raw material a gene comes from and which specific product a tagged input yields.
 */
public final class RecipeSpectrum {
    private RecipeSpectrum() {
    }

    public record ScanEntry(GeneScanRecipe base, ItemStack extract, ItemStack dna, String geneId,
            String sourceSpecies) {
    }

    public record PcrEntry(PcrRecipe base, ItemStack template, ItemStack product, String geneId,
            String sourceSpecies, boolean copyMode) {
        public int energy() {
            return this.copyMode ? PcrCyclerBlockEntity.COPY_ENERGY : this.base.energy();
        }

        public int time() {
            return this.copyMode ? PcrCyclerBlockEntity.COPY_TICKS : this.base.time();
        }
    }

    public record RtEntry(ReverseTranscriptionRecipe base, ItemStack rna, ItemStack dna, RnaType type) {
    }

    public record GelEntry(ElectrophoresisRecipe base, ItemStack dna, String geneId) {
    }

    public record EmbryoEntry(EmbryoCultureRecipe base, String species, ItemStack baseEmbryo,
            ItemStack geneDna, ItemStack culturedEmbryo, String geneId) {
    }

    public record IncubationEntry(IncubationRecipe base, String species, ItemStack culturedEmbryo, String geneId) {
    }

    public record TranscriptionEntry(ItemStack dna, ItemStack rna, RnaType type) {
    }

    public record ProteinEntry(ItemStack rna, ItemStack protein, String proteinId, String geneId,
            int energy, int ticks) {
    }

    /** Bio-production chamber entry: a photosynthesis-gene creature turns water into biomass. */
    public record BioProductionEntry(ItemStack creature, ItemStack water, ItemStack output,
            int waterUnitsPerCycle, int cycleTicks, int energyPerCycle) {
    }

    /** Mating chamber entry: two adult individuals of one species produce one juvenile offspring. */
    public record MatingEntry(String species, ItemStack parentA, ItemStack parentB, ItemStack food,
            ItemStack offspring, int cycleTicks, int foodPerCycle) {
    }

    /** One scanner entry per distinct crude extract: extract -> concrete single-gene DNA. */
    public static List<ScanEntry> scans(GeneScanRecipe base, List<GeneExtractionRecipe> extractionRecipes) {
        Map<String, ScanEntry> entries = new LinkedHashMap<>();
        if (base == null) {
            return List.of();
        }
        for (GeneExtractionRecipe recipe : extractionRecipes) {
            if (recipe == null || recipe.outputs() == null) {
                continue;
            }
            for (GeneExtractionRecipe.Output output : recipe.outputs()) {
                if (output == null || output.stack() == null || output.stack().isEmpty()) {
                    continue;
                }
                BiologicalExtractData data = ExtractStacks.dataOf(output.stack());
                if (data == null || data.isEmpty() || !GeneCatalog.exists(data.geneId())) {
                    continue;
                }
                ItemStack dna = DnaStacks.ofGene(data.geneId(), "extract_purification",
                        data.sourceSpecies(), data.sourceDetail());
                if (dna.isEmpty()) {
                    continue;
                }
                entries.putIfAbsent(data.fingerprint(),
                        new ScanEntry(base, output.stack().copy(), dna, data.geneId(), data.sourceSpecies()));
            }
        }
        return List.copyOf(entries.values());
    }

    /** Amplification and copy-mode PCR entries for every registered gene. */
    public static List<PcrEntry> pcr(PcrRecipe base) {
        List<PcrEntry> entries = new ArrayList<>();
        if (base == null) {
            return entries;
        }
        for (Gene gene : GeneCatalog.all()) {
            ItemStack template = DnaStacks.ofGene(gene.id(), "extract_purification",
                    gene.sourceSpecies(), "");
            if (template.isEmpty()) {
                continue;
            }
            ItemStack amplified = DnaStacks.ofGene(gene.id(), "pcr_amplification",
                    gene.sourceSpecies(), "");
            if (!amplified.isEmpty()) {
                entries.add(new PcrEntry(base, template.copy(), amplified, gene.id(),
                        gene.sourceSpecies(), false));
            }
            entries.add(new PcrEntry(base, template.copy(), template.copy(), gene.id(),
                    gene.sourceSpecies(), true));
        }
        return entries;
    }

    /** One reverse-transcription entry per natural RNA type: concrete RNA tube -> matching DNA. */
    public static List<RtEntry> reverseTranscriptions(ReverseTranscriptionRecipe base) {
        List<RtEntry> entries = new ArrayList<>();
        if (base == null) {
            return entries;
        }
        for (RnaType type : RnaTypeRegistry.all()) {
            ItemStack rna = rnaTube(type);
            Gene gene = GeneCatalog.get(type.sourceGeneId());
            if (rna.isEmpty() || gene == null) {
                continue;
            }
            ItemStack dna = DnaStacks.ofGene(gene.id(), "reverse_transcription", "", "");
            if (!dna.isEmpty()) {
                entries.add(new RtEntry(base, rna, dna, type));
            }
        }
        return entries;
    }

    /** One gel-electrophoresis entry per gene with a concrete DNA sample input. */
    public static List<GelEntry> gels(ElectrophoresisRecipe base) {
        List<GelEntry> entries = new ArrayList<>();
        if (base == null) {
            return entries;
        }
        for (Gene gene : GeneCatalog.all()) {
            ItemStack dna = DnaStacks.ofGene(gene.id(), "extract_purification", gene.sourceSpecies(), "");
            if (!dna.isEmpty()) {
                entries.add(new GelEntry(base, dna, gene.id()));
            }
        }
        return entries;
    }

    /** One embryo-editor entry per supported species for each base-embryo or re-edit recipe. */
    public static List<EmbryoEntry> embryos(List<EmbryoCultureRecipe> bases) {
        List<EmbryoEntry> entries = new ArrayList<>();
        ItemStack baseProbe = GeneCoreStacks.baseEmbryo(GeneCatalog.SPECIES_CHICKEN);
        ItemStack culturedProbe = GeneCoreStacks.culturedEmbryo(ModItems.CULTURED_EMBRYO.get(),
                GeneCatalog.SPECIES_CHICKEN, List.of(GeneCatalog.CHICKEN_FEATHER));
        for (EmbryoCultureRecipe base : bases) {
            if (base == null) {
                continue;
            }
            boolean acceptsBase = base.embryo().test(baseProbe);
            boolean acceptsCultured = base.embryo().test(culturedProbe);
            if (!acceptsBase && !acceptsCultured) {
                continue;
            }
            for (String species : supportedSpecies()) {
                String geneId = representativeGene(species);
                if (geneId.isEmpty()) {
                    continue;
                }
                ItemStack inputEmbryo = acceptsBase
                        ? GeneCoreStacks.baseEmbryo(species)
                        : GeneCoreStacks.culturedEmbryo(ModItems.CULTURED_EMBRYO.get(), species, List.of(geneId));
                ItemStack geneDna = DnaStacks.ofGene(geneId, "embryo_editor",
                        GeneCatalog.get(geneId).sourceSpecies(), "");
                ItemStack cultured = GeneCoreStacks.culturedEmbryo(ModItems.CULTURED_EMBRYO.get(), species,
                        List.of(geneId));
                if (inputEmbryo.isEmpty() || geneDna.isEmpty() || cultured.isEmpty()) {
                    continue;
                }
                entries.add(new EmbryoEntry(base, species, inputEmbryo, geneDna, cultured, geneId));
            }
        }
        return entries;
    }

    /** One embryo-culture-chamber entry per supported species with a concrete cultured embryo. */
    public static List<IncubationEntry> incubations(IncubationRecipe base) {
        List<IncubationEntry> entries = new ArrayList<>();
        if (base == null) {
            return entries;
        }
        for (String species : supportedSpecies()) {
            String geneId = representativeGene(species);
            if (geneId.isEmpty()) {
                continue;
            }
            ItemStack embryo = GeneCoreStacks.culturedEmbryo(ModItems.CULTURED_EMBRYO.get(), species,
                    List.of(geneId));
            if (!embryo.isEmpty()) {
                entries.add(new IncubationEntry(base, species, embryo, geneId));
            }
        }
        return entries;
    }

    /** One DNA-transcriber entry per natural RNA type: concrete gene DNA -> concrete internal RNA. */
    public static List<TranscriptionEntry> transcriptions() {
        List<TranscriptionEntry> entries = new ArrayList<>();
        for (RnaType type : RnaTypeRegistry.all()) {
            Gene gene = GeneCatalog.get(type.sourceGeneId());
            ItemStack rna = rnaTube(type);
            if (gene == null || rna.isEmpty()) {
                continue;
            }
            ItemStack dna = DnaStacks.ofGene(gene.id(), "extract_purification", gene.sourceSpecies(), "");
            if (!dna.isEmpty()) {
                entries.add(new TranscriptionEntry(dna, rna, type));
            }
        }
        return entries;
    }

    /** One protein-synthesizer entry per materializable natural protein. */
    public static List<ProteinEntry> proteins() {
        List<ProteinEntry> entries = new ArrayList<>();
        for (RnaType type : RnaTypeRegistry.all()) {
            ProteinDefinition protein = ProteinRegistry.get(type.proteinId());
            if (protein == null || !ProteinRegistry.materializable(protein)) {
                continue;
            }
            ProteinSynthesis.Profile profile = ProteinSynthesis.profileOf(protein.id());
            ItemStack rna = rnaTube(type);
            ItemStack product = ProteinStacks.of(protein.id(), 1);
            if (profile == null || rna.isEmpty() || product.isEmpty()) {
                continue;
            }
            entries.add(new ProteinEntry(rna, product, protein.id(), type.sourceGeneId(),
                    profile.energy(), profile.ticks()));
        }
        return entries;
    }

    /**
     * Bio-production chamber entries. Photosynthesis expresses a biomass production line:
     * water is consumed once per cycle, food is not required, and the product is bio mass.
     */
    public static List<BioProductionEntry> bioProduction() {
        int outputCount = 2;
        int cycleTicks = 400;
        Gene photosynthesis = GeneCatalog.get(GeneCatalog.PHOTOSYNTHESIS);
        if (photosynthesis != null) {
            for (ProductionCapability capability : photosynthesis.productionCapabilities()) {
                if ("genecore:bio_mass".equals(capability.outputItemId())) {
                    outputCount = Math.max(1, capability.outputCount());
                    cycleTicks = Math.max(1, capability.cycleTicks());
                    break;
                }
            }
        }
        AnimalData example = AnimalData.of("jei_photosynthesis", GeneCatalog.SPECIES_COW,
                Stage20Stacks.genomeFromGenes(List.of(GeneCatalog.PHOTOSYNTHESIS)));
        ItemStack creature = Stage20Stacks.bioContainer(example);
        if (creature.isEmpty()) {
            return List.of();
        }
        return List.of(new BioProductionEntry(creature, new ItemStack(Items.WATER_BUCKET),
                new ItemStack(ModItems.BIO_MASS.get(), outputCount), 1, cycleTicks,
                BioProductionChamberBlockEntity.ENERGY_PER_CYCLE));
    }

    /**
     * Mating chamber entries, one per supported species. Only same-species pairs can breed; the two
     * parents may carry different genes and the juvenile offspring inherits from both.
     */
    public static List<MatingEntry> mating() {
        List<MatingEntry> entries = new ArrayList<>();
        for (String species : supportedSpecies()) {
            String first = representativeGene(species);
            String second = secondRepresentativeGene(species, first);
            Genome genomeA = first.isEmpty() ? Genome.empty() : Stage20Stacks.genomeFromGenes(List.of(first));
            Genome genomeB = second.isEmpty() ? Genome.empty() : Stage20Stacks.genomeFromGenes(List.of(second));
            String path = species.replace(':', '_');
            AnimalData parentA = AnimalData.of("jei_mating_a_" + path, species, genomeA);
            AnimalData parentB = AnimalData.of("jei_mating_b_" + path, species, genomeB);
            AnimalData offspring = AnimalData.of("jei_mating_child_" + path, species, Genome.empty(),
                    GrowthStageId.JUVENILE, GrowthStageId.expressionFactor(GrowthStageId.JUVENILE), 1);
            ItemStack food = representativeFood(species);
            entries.add(new MatingEntry(species, Stage20Stacks.bioContainer(parentA),
                    Stage20Stacks.bioContainer(parentB), food, Stage20Stacks.bioContainer(offspring),
                    BreedingRules.CHAMBER_CYCLE_TICKS, BreedingRules.FOOD_PER_CYCLE));
        }
        return entries;
    }

    private static String secondRepresentativeGene(String species, String first) {
        for (Gene gene : GeneCatalog.naturalGenesOf(species)) {
            if (gene != null && !gene.id().equals(first) && GeneCatalog.exists(gene.id())) {
                return gene.id();
            }
        }
        return "";
    }

    private static ItemStack representativeFood(String species) {
        Item food = AnimalFeeds.foodsFor(species).stream()
                .min(Comparator.comparing(item -> BuiltInRegistries.ITEM.getKey(item).toString()))
                .orElse(ModItems.GENERAL_FEED.get());
        return new ItemStack(food);
    }

    public static List<String> supportedSpecies() {
        List<String> ordered = new ArrayList<>();
        for (String species : GeneCatalog.ALL_SPECIES) {
            if (EmbryoIncubationLogic.isSupportedSpecies(species)) {
                ordered.add(species);
            }
        }
        return ordered;
    }

    private static ItemStack rnaTube(RnaType type) {
        RnaData data = RnaData.of(type, "recipe_viewer", 0L, RnaTypeRegistry.DEFAULT_TTL_TICKS);
        return SampleTubeStacks.rnaTube(data);
    }

    private static String representativeGene(String species) {
        List<Gene> natural = GeneCatalog.naturalGenesOf(species);
        for (Gene gene : natural) {
            if (gene != null && GeneCatalog.exists(gene.id())) {
                return gene.id();
            }
        }
        Collection<Gene> all = GeneCatalog.all();
        for (Gene gene : all) {
            if (gene != null && species.equals(gene.sourceSpecies())) {
                return gene.id();
            }
        }
        return "";
    }
}
