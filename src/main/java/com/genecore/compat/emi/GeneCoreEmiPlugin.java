package com.genecore.compat.emi;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

import com.genecore.GeneCore;
import com.genecore.compat.RecipeSpectrum;
import com.genecore.genecore.Gene;
import com.genecore.genecore.GeneCatalog;
import com.genecore.items.GeneCoreStacks;
import com.genecore.machine.BioFuel;
import com.genecore.recipe.ElectrophoresisRecipe;
import com.genecore.recipe.EmbryoCultureRecipe;
import com.genecore.recipe.GeneExtractionRecipe;
import com.genecore.recipe.GeneScanRecipe;
import com.genecore.recipe.IncubationRecipe;
import com.genecore.recipe.PcrRecipe;
import com.genecore.recipe.ReverseTranscriptionRecipe;
import com.genecore.registry.ModBlocks;
import com.genecore.registry.ModItems;
import com.genecore.registry.ModRecipes;

import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.BasicEmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;

/** Native EMI recipe browsing for every GeneCore machine recipe type with concrete tagged variants. */
@EmiEntrypoint
public class GeneCoreEmiPlugin implements EmiPlugin {
    private static final int TEXT = 0xFF000000;
    private static final int ENERGY = 0xFF000000;
    private static final int MUTED = 0xFF000000;

    public static final EmiRecipeCategory GENE_EXTRACTION = category("gene_extraction", ModBlocks.GENE_EXTRACTOR.get());
    public static final EmiRecipeCategory PCR = category("pcr", ModBlocks.PCR_CYCLER.get());
    public static final EmiRecipeCategory REVERSE_TRANSCRIPTION =
            category("reverse_transcription", ModBlocks.REVERSE_TRANSCRIPTION_MACHINE.get());
    public static final EmiRecipeCategory ELECTROPHORESIS =
            category("electrophoresis", ModBlocks.ELECTROPHORESIS_UNIT.get());
    public static final EmiRecipeCategory EMBRYO_CULTURE =
            category("embryo_culture", ModBlocks.EMBRYO_EDITOR.get());
    public static final EmiRecipeCategory INCUBATION = category("incubation", ModBlocks.EMBRYO_CULTURE_CHAMBER.get());
    public static final EmiRecipeCategory GENE_SCANNING = category("gene_scan", ModBlocks.GENE_SCANNER.get());
    public static final EmiRecipeCategory DNA_TRANSCRIPTION =
            category("dna_transcription", ModBlocks.DNA_TRANSCRIBER.get());
    public static final EmiRecipeCategory PROTEIN_SYNTHESIS =
            category("protein_synthesis", ModBlocks.PROTEIN_SYNTHESIZER.get());
    public static final EmiRecipeCategory BIO_GENERATOR = category("bio_generator", ModBlocks.BIO_GENERATOR.get());
    public static final EmiRecipeCategory BIO_PRODUCTION =
            category("bio_production", ModBlocks.BIO_PRODUCTION_CHAMBER.get());
    public static final EmiRecipeCategory MATING_CHAMBER =
            category("mating_chamber", ModBlocks.MATING_CHAMBER.get());

    private static EmiRecipeCategory category(String path, net.minecraft.world.level.ItemLike icon) {
        return new EmiRecipeCategory(GeneCore.rl(path), EmiStack.of(new ItemStack(icon.asItem())));
    }

    @Override
    public void register(EmiRegistry registry) {
        registry.addCategory(GENE_EXTRACTION);
        registry.addCategory(PCR);
        registry.addCategory(REVERSE_TRANSCRIPTION);
        registry.addCategory(ELECTROPHORESIS);
        registry.addCategory(EMBRYO_CULTURE);
        registry.addCategory(INCUBATION);
        registry.addCategory(GENE_SCANNING);
        registry.addCategory(DNA_TRANSCRIPTION);
        registry.addCategory(PROTEIN_SYNTHESIS);
        registry.addCategory(BIO_GENERATOR);
        registry.addCategory(BIO_PRODUCTION);
        registry.addCategory(MATING_CHAMBER);

        registry.addWorkstation(GENE_EXTRACTION, EmiStack.of(ModBlocks.GENE_EXTRACTOR.get()));
        registry.addWorkstation(PCR, EmiStack.of(ModBlocks.PCR_CYCLER.get()));
        registry.addWorkstation(REVERSE_TRANSCRIPTION, EmiStack.of(ModBlocks.REVERSE_TRANSCRIPTION_MACHINE.get()));
        registry.addWorkstation(ELECTROPHORESIS, EmiStack.of(ModBlocks.ELECTROPHORESIS_UNIT.get()));
        registry.addWorkstation(EMBRYO_CULTURE, EmiStack.of(ModBlocks.EMBRYO_EDITOR.get()));
        registry.addWorkstation(INCUBATION, EmiStack.of(ModBlocks.EMBRYO_CULTURE_CHAMBER.get()));
        registry.addWorkstation(GENE_SCANNING, EmiStack.of(ModBlocks.GENE_SCANNER.get()));
        registry.addWorkstation(DNA_TRANSCRIPTION, EmiStack.of(ModBlocks.DNA_TRANSCRIBER.get()));
        registry.addWorkstation(PROTEIN_SYNTHESIS, EmiStack.of(ModBlocks.PROTEIN_SYNTHESIZER.get()));
        registry.addWorkstation(BIO_GENERATOR, EmiStack.of(ModBlocks.BIO_GENERATOR.get()));
        registry.addWorkstation(BIO_PRODUCTION, EmiStack.of(ModBlocks.BIO_PRODUCTION_CHAMBER.get()));
        registry.addWorkstation(MATING_CHAMBER, EmiStack.of(ModBlocks.MATING_CHAMBER.get()));

        RecipeManager manager = registry.getRecipeManager();
        AtomicInteger ids = new AtomicInteger();
        List<GeneExtractionRecipe> extractions = all(manager, ModRecipes.GENE_EXTRACTION_TYPE.get());
        for (GeneExtractionRecipe recipe : extractions) {
            registry.addRecipe(new ExtractionEmiRecipe(GeneCore.rl("emi/extraction/" + ids.getAndIncrement()), recipe));
        }
        List<GeneScanRecipe> scans = all(manager, ModRecipes.GENE_SCAN_TYPE.get());
        if (!scans.isEmpty()) {
            for (RecipeSpectrum.ScanEntry entry : RecipeSpectrum.scans(scans.get(0), extractions)) {
                registry.addRecipe(new ScanEmiRecipe(GeneCore.rl("emi/gene_scan/" + ids.getAndIncrement()), entry));
            }
        }
        List<PcrRecipe> pcr = all(manager, ModRecipes.PCR_TYPE.get());
        if (!pcr.isEmpty()) {
            for (RecipeSpectrum.PcrEntry entry : RecipeSpectrum.pcr(pcr.get(0))) {
                registry.addRecipe(new PcrEmiRecipe(GeneCore.rl("emi/pcr/" + ids.getAndIncrement()), entry));
            }
        }
        List<ReverseTranscriptionRecipe> rt = all(manager, ModRecipes.REVERSE_TRANSCRIPTION_TYPE.get());
        if (!rt.isEmpty()) {
            for (RecipeSpectrum.RtEntry entry : RecipeSpectrum.reverseTranscriptions(rt.get(0))) {
                registry.addRecipe(new RtEmiRecipe(GeneCore.rl("emi/reverse_transcription/" + ids.getAndIncrement()), entry));
            }
        }
        List<ElectrophoresisRecipe> gel = all(manager, ModRecipes.ELECTROPHORESIS_TYPE.get());
        if (!gel.isEmpty()) {
            for (RecipeSpectrum.GelEntry entry : RecipeSpectrum.gels(gel.get(0))) {
                registry.addRecipe(new GelEmiRecipe(GeneCore.rl("emi/electrophoresis/" + ids.getAndIncrement()), entry));
            }
        }
        List<EmbryoCultureRecipe> embryo = all(manager, ModRecipes.EMBRYO_CULTURE_TYPE.get());
        if (!embryo.isEmpty()) {
            for (RecipeSpectrum.EmbryoEntry entry : RecipeSpectrum.embryos(embryo)) {
                registry.addRecipe(new EmbryoEmiRecipe(GeneCore.rl("emi/embryo_culture/" + ids.getAndIncrement()), entry));
            }
        }
        List<IncubationRecipe> incubation = all(manager, ModRecipes.INCUBATION_TYPE.get());
        if (!incubation.isEmpty()) {
            for (RecipeSpectrum.IncubationEntry entry : RecipeSpectrum.incubations(incubation.get(0))) {
                registry.addRecipe(new IncubationEmiRecipe(GeneCore.rl("emi/incubation/" + ids.getAndIncrement()), entry));
            }
        }
        for (RecipeSpectrum.TranscriptionEntry entry : RecipeSpectrum.transcriptions()) {
            registry.addRecipe(new TranscriptionEmiRecipe(GeneCore.rl("emi/dna_transcription/" + ids.getAndIncrement()), entry));
        }
        for (RecipeSpectrum.ProteinEntry entry : RecipeSpectrum.proteins()) {
            registry.addRecipe(new ProteinEmiRecipe(GeneCore.rl("emi/protein_synthesis/" + ids.getAndIncrement()), entry));
        }
        for (BioFuel.FuelView fuel : BioFuel.displayFuels()) {
            registry.addRecipe(new BioGeneratorEmiRecipe(GeneCore.rl("emi/bio_generator/" + ids.getAndIncrement()), fuel));
        }
        for (RecipeSpectrum.BioProductionEntry entry : RecipeSpectrum.bioProduction()) {
            registry.addRecipe(new BioProductionEmiRecipe(GeneCore.rl("emi/bio_production/" + ids.getAndIncrement()), entry));
        }
        for (RecipeSpectrum.MatingEntry entry : RecipeSpectrum.mating()) {
            registry.addRecipe(new MatingEmiRecipe(GeneCore.rl("emi/mating_chamber/" + ids.getAndIncrement()), entry));
        }
    }

    private static <I extends RecipeInput, T extends Recipe<I>> List<T> all(RecipeManager manager, RecipeType<T> type) {
        return manager.getAllRecipesFor(type).stream().map(holder -> holder.value()).toList();
    }

    private static void addEnergy(WidgetHolder widgets, int energy, int time, int x, int y) {
        widgets.addText(Component.literal(energy + " FE · " + time + "t"), x, y, ENERGY, false);
    }

    private static Component productLabel(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return Component.empty();
        }
        return Component.translatable("gui.genecore.jei.product", stack.getHoverName());
    }

    private static Component productLabel(Component name) {
        return Component.translatable("gui.genecore.jei.product", name);
    }

    private static Component inputLabel(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return Component.empty();
        }
        return Component.translatable("gui.genecore.jei.input", stack.getHoverName());
    }

    private static Component inputLabel(MutableComponent name) {
        return Component.translatable("gui.genecore.jei.input", name);
    }

    private static Component sourceGeneLine(String geneId) {
        Gene gene = GeneCatalog.get(geneId);
        Component name = gene == null ? Component.literal(String.valueOf(geneId)) : Component.translatable(gene.nameKey());
        return Component.translatable("tooltip.genecore.sample_tube.source_gene", name);
    }

    private static ItemStack firstStack(net.minecraft.world.item.crafting.Ingredient ingredient) {
        ItemStack[] stacks = ingredient.getItems();
        return stacks.length == 0 ? ItemStack.EMPTY : stacks[0];
    }

    private static class ExtractionEmiRecipe extends BasicEmiRecipe {
        private final GeneExtractionRecipe recipe;

        ExtractionEmiRecipe(ResourceLocation id, GeneExtractionRecipe recipe) {
            super(GENE_EXTRACTION, id, 240, 146);
            this.recipe = recipe;
            this.inputs.add(EmiIngredient.of(recipe.input()));
            for (GeneExtractionRecipe.Output output : recipe.outputs()) {
                this.outputs.add(EmiStack.of(output.stack()).setChance(output.chance()));
            }
        }

        @Override
        public void addWidgets(WidgetHolder widgets) {
            widgets.addSlot(EmiIngredient.of(this.recipe.input()), 4, 12);
            widgets.addText(Component.literal("→"), 36, 14, TEXT, false);
            widgets.addText(inputLabel(firstStack(this.recipe.input())), 4, 36, TEXT, false);
            List<GeneExtractionRecipe.Output> recipeOutputs = this.recipe.outputs();
            for (int i = 0; i < Math.min(7, recipeOutputs.size()); i++) {
                int x = 72 + i * 24;
                widgets.addSlot(EmiStack.of(recipeOutputs.get(i).stack()).setChance(recipeOutputs.get(i).chance()), x, 6);
                widgets.addText(Component.literal(Math.round(recipeOutputs.get(i).chance() * 100.0f) + "%"), x, 26, MUTED, false);
                widgets.addText(productLabel(recipeOutputs.get(i).stack()), 4, 50 + i * 10, TEXT, false);
            }
            addEnergy(widgets, this.recipe.energy(), this.recipe.time(), 4, 132);
        }
    }

    private static class ScanEmiRecipe extends BasicEmiRecipe {
        private final RecipeSpectrum.ScanEntry entry;

        ScanEmiRecipe(ResourceLocation id, RecipeSpectrum.ScanEntry entry) {
            super(GENE_SCANNING, id, 240, 96);
            this.entry = entry;
            this.inputs.add(EmiStack.of(entry.extract()));
            this.outputs.add(EmiStack.of(entry.dna()));
        }

        @Override
        public void addWidgets(WidgetHolder widgets) {
            widgets.addSlot(EmiStack.of(this.entry.extract()), 2, 10);
            widgets.addText(Component.literal("→"), 58, 12, TEXT, false);
            widgets.addSlot(EmiStack.of(this.entry.dna()), 160, 10).recipeContext(this);
            addEnergy(widgets, this.entry.base().energy(), this.entry.base().time(), 4, 42);
            widgets.addText(inputLabel(this.entry.extract()), 4, 54, TEXT, false);
            if (this.entry.sourceSpecies() != null && !this.entry.sourceSpecies().isBlank()) {
                widgets.addText(Component.translatable("tooltip.genecore.extract.species",
                        GeneCoreStacks.speciesName(this.entry.sourceSpecies())), 4, 66, TEXT, false);
            }
            widgets.addText(productLabel(this.entry.dna()), 4, 80, TEXT, false);
        }
    }

    private static class PcrEmiRecipe extends BasicEmiRecipe {
        private final RecipeSpectrum.PcrEntry entry;

        PcrEmiRecipe(ResourceLocation id, RecipeSpectrum.PcrEntry entry) {
            super(PCR, id, 220, 92);
            this.entry = entry;
            this.inputs.add(EmiStack.of(entry.template()));
            if (!entry.copyMode()) {
                this.inputs.add(EmiIngredient.of(entry.base().primer()));
            }
            this.inputs.add(EmiIngredient.of(entry.base().polymerase()));
            this.inputs.add(EmiIngredient.of(entry.base().buffer()));
            this.outputs.add(EmiStack.of(entry.product()));
        }

        @Override
        public void addWidgets(WidgetHolder widgets) {
            widgets.addSlot(EmiStack.of(this.entry.template()), 2, 0);
            if (!this.entry.copyMode()) {
                widgets.addSlot(EmiIngredient.of(this.entry.base().primer()), 2, 20);
            }
            widgets.addSlot(EmiIngredient.of(this.entry.base().polymerase()), 24, 0);
            widgets.addSlot(EmiIngredient.of(this.entry.base().buffer()), 24, 20);
            widgets.addText(Component.literal("→"), 58, 12, TEXT, false);
            widgets.addText(Component.translatable(this.entry.copyMode()
                    ? "gui.genecore.jei.pcr_copy" : "gui.genecore.jei.pcr_amplify"), 78, 4, TEXT, false);
            widgets.addSlot(EmiStack.of(this.entry.product()), 160, 8).recipeContext(this);
            widgets.addText(inputLabel(this.entry.template()), 4, 44, TEXT, false);
            addEnergy(widgets, this.entry.energy(), this.entry.time(), 4, 56);
            widgets.addText(productLabel(this.entry.product()), 4, 68, TEXT, false);
        }
    }

    private static class RtEmiRecipe extends BasicEmiRecipe {
        private final RecipeSpectrum.RtEntry entry;

        RtEmiRecipe(ResourceLocation id, RecipeSpectrum.RtEntry entry) {
            super(REVERSE_TRANSCRIPTION, id, 220, 92);
            this.entry = entry;
            this.inputs.add(EmiStack.of(entry.rna()));
            this.inputs.add(EmiIngredient.of(entry.base().enzyme()));
            this.inputs.add(EmiIngredient.of(entry.base().buffer()));
            this.outputs.add(EmiStack.of(entry.dna()));
        }

        @Override
        public void addWidgets(WidgetHolder widgets) {
            widgets.addSlot(EmiStack.of(this.entry.rna()), 2, 0);
            widgets.addSlot(EmiIngredient.of(this.entry.base().enzyme()), 2, 20);
            widgets.addSlot(EmiIngredient.of(this.entry.base().buffer()), 24, 20);
            widgets.addText(Component.literal("→"), 58, 12, TEXT, false);
            widgets.addSlot(EmiStack.of(this.entry.dna()), 160, 8).recipeContext(this);
            widgets.addText(inputLabel(this.entry.rna()), 4, 44, TEXT, false);
            widgets.addText(sourceGeneLine(this.entry.type().sourceGeneId()), 4, 56, TEXT, false);
            addEnergy(widgets, this.entry.base().energy(), this.entry.base().time(), 4, 68);
            widgets.addText(productLabel(this.entry.dna()), 4, 80, TEXT, false);
        }
    }

    private static class GelEmiRecipe extends BasicEmiRecipe {
        private final RecipeSpectrum.GelEntry entry;

        GelEmiRecipe(ResourceLocation id, RecipeSpectrum.GelEntry entry) {
            super(ELECTROPHORESIS, id, 220, 72);
            this.entry = entry;
            this.inputs.add(EmiStack.of(entry.dna()));
            this.inputs.add(EmiIngredient.of(entry.base().buffer()));
        }

        @Override
        public void addWidgets(WidgetHolder widgets) {
            widgets.addSlot(EmiStack.of(this.entry.dna()), 2, 10);
            widgets.addSlot(EmiIngredient.of(this.entry.base().buffer()), 24, 10);
            widgets.addText(Component.translatable("gui.genecore.jei.gel_display_only"), 46, 22, TEXT, false);
            widgets.addText(inputLabel(this.entry.dna()), 4, 44, TEXT, false);
            addEnergy(widgets, this.entry.base().energy(), this.entry.base().time(), 4, 56);
        }
    }

    private static class EmbryoEmiRecipe extends BasicEmiRecipe {
        private final RecipeSpectrum.EmbryoEntry entry;

        EmbryoEmiRecipe(ResourceLocation id, RecipeSpectrum.EmbryoEntry entry) {
            super(EMBRYO_CULTURE, id, 220, 86);
            this.entry = entry;
            this.inputs.add(EmiStack.of(entry.baseEmbryo()));
            this.inputs.add(EmiStack.of(entry.geneDna()));
            this.inputs.add(EmiStack.of(new ItemStack(ModItems.CULTURE_MEDIUM.get(), Math.max(1, entry.base().medium()))));
            this.outputs.add(EmiStack.of(entry.culturedEmbryo()));
        }

        @Override
        public void addWidgets(WidgetHolder widgets) {
            widgets.addSlot(EmiStack.of(this.entry.baseEmbryo()), 2, 10);
            widgets.addSlot(EmiStack.of(this.entry.geneDna()), 24, 10);
            widgets.addSlot(EmiStack.of(new ItemStack(ModItems.CULTURE_MEDIUM.get(), Math.max(1, this.entry.base().medium()))), 46, 10);
            widgets.addSlot(EmiStack.of(this.entry.culturedEmbryo()), 160, 10).recipeContext(this);
            widgets.addText(Component.translatable("gui.genecore.embryo_editor.jei_vectors"), 70, 2, MUTED, false);
            widgets.addText(Component.literal("→"), 136, 12, TEXT, false);
            addEnergy(widgets, this.entry.base().energy(), this.entry.base().time(), 4, 42);
            widgets.addText(inputLabel(this.entry.baseEmbryo().getHoverName().copy()
                    .append(" + ").append(this.entry.geneDna().getHoverName())), 4, 54, TEXT, false);
            widgets.addText(productLabel(this.entry.culturedEmbryo()), 4, 68, TEXT, false);
        }
    }

    private static class IncubationEmiRecipe extends BasicEmiRecipe {
        private final RecipeSpectrum.IncubationEntry entry;

        IncubationEmiRecipe(ResourceLocation id, RecipeSpectrum.IncubationEntry entry) {
            super(INCUBATION, id, 220, 76);
            this.entry = entry;
            this.inputs.add(EmiStack.of(entry.culturedEmbryo()));
            this.inputs.add(EmiStack.of(new ItemStack(ModItems.CULTURE_MEDIUM.get(), Math.max(1, entry.base().medium()))));
        }

        @Override
        public void addWidgets(WidgetHolder widgets) {
            widgets.addSlot(EmiStack.of(this.entry.culturedEmbryo()), 4, 10);
            widgets.addSlot(EmiStack.of(new ItemStack(ModItems.CULTURE_MEDIUM.get(), Math.max(1, this.entry.base().medium()))), 26, 10);
            widgets.addText(Component.literal("→"), 50, 12, TEXT, false);
            widgets.addText(Component.translatable("gui.genecore.hint.embryo_hatching"), 62, 12, TEXT, false);
            addEnergy(widgets, this.entry.base().energy(), this.entry.base().time(), 4, 34);
            widgets.addText(inputLabel(this.entry.culturedEmbryo().getHoverName().copy().append(" + ")
                    .append(new ItemStack(ModItems.CULTURE_MEDIUM.get()).getHoverName())), 4, 46, TEXT, false);
            widgets.addText(productLabel(GeneCoreStacks.speciesName(this.entry.species())), 4, 60, TEXT, false);
        }
    }

    private static class TranscriptionEmiRecipe extends BasicEmiRecipe {
        private final RecipeSpectrum.TranscriptionEntry entry;

        TranscriptionEmiRecipe(ResourceLocation id, RecipeSpectrum.TranscriptionEntry entry) {
            super(DNA_TRANSCRIPTION, id, 240, 86);
            this.entry = entry;
            this.inputs.add(EmiStack.of(entry.dna()));
            this.outputs.add(EmiStack.of(entry.rna()));
        }

        @Override
        public void addWidgets(WidgetHolder widgets) {
            widgets.addSlot(EmiStack.of(this.entry.dna()), 2, 10);
            widgets.addText(Component.literal("→"), 58, 12, TEXT, false);
            widgets.addSlot(EmiStack.of(this.entry.rna()), 160, 10);
            widgets.addText(inputLabel(this.entry.dna()), 4, 44, TEXT, false);
            widgets.addText(sourceGeneLine(this.entry.type().sourceGeneId()), 4, 56, TEXT, false);
            widgets.addText(Component.translatable("gui.genecore.jei.internal_data", this.entry.rna().getHoverName()), 4, 70, TEXT, false);
        }
    }

    private static class ProteinEmiRecipe extends BasicEmiRecipe {
        private final RecipeSpectrum.ProteinEntry entry;

        ProteinEmiRecipe(ResourceLocation id, RecipeSpectrum.ProteinEntry entry) {
            super(PROTEIN_SYNTHESIS, id, 240, 92);
            this.entry = entry;
            this.inputs.add(EmiStack.of(entry.rna()));
            this.outputs.add(EmiStack.of(entry.protein()));
        }

        @Override
        public void addWidgets(WidgetHolder widgets) {
            widgets.addSlot(EmiStack.of(this.entry.rna()), 2, 10);
            widgets.addText(Component.literal("→"), 58, 12, TEXT, false);
            widgets.addSlot(EmiStack.of(this.entry.protein()), 160, 10).recipeContext(this);
            widgets.addText(inputLabel(this.entry.rna()), 4, 44, TEXT, false);
            addEnergy(widgets, this.entry.energy(), this.entry.ticks(), 4, 56);
            widgets.addText(productLabel(this.entry.protein()), 4, 70, TEXT, false);
        }
    }

    private static class BioProductionEmiRecipe extends BasicEmiRecipe {
        private final RecipeSpectrum.BioProductionEntry entry;

        BioProductionEmiRecipe(ResourceLocation id, RecipeSpectrum.BioProductionEntry entry) {
            super(BIO_PRODUCTION, id, 220, 86);
            this.entry = entry;
            this.inputs.add(EmiStack.of(entry.creature()));
            this.inputs.add(EmiStack.of(entry.water()));
            this.outputs.add(EmiStack.of(entry.output()));
        }

        @Override
        public void addWidgets(WidgetHolder widgets) {
            widgets.addSlot(EmiStack.of(this.entry.creature()), 2, 10);
            widgets.addSlot(EmiStack.of(this.entry.water()), 24, 10);
            widgets.addText(Component.literal("→"), 58, 12, TEXT, false);
            widgets.addSlot(EmiStack.of(this.entry.output()), 160, 10).recipeContext(this);
            widgets.addText(Component.literal(this.entry.energyPerCycle() + " FE · "
                    + String.format(Locale.ROOT, "%.1f", this.entry.cycleTicks() / 20.0D) + "s"), 4, 34, TEXT, false);
            widgets.addText(Component.translatable("gui.genecore.jei.photosynthesis.rule"), 4, 46, TEXT, false);
            widgets.addText(productLabel(this.entry.output()), 4, 64, TEXT, false);
        }
    }

    private static class MatingEmiRecipe extends BasicEmiRecipe {
        private final RecipeSpectrum.MatingEntry entry;

        MatingEmiRecipe(ResourceLocation id, RecipeSpectrum.MatingEntry entry) {
            super(MATING_CHAMBER, id, 220, 94);
            this.entry = entry;
            this.inputs.add(EmiStack.of(entry.parentA()));
            this.inputs.add(EmiStack.of(entry.parentB()));
            this.inputs.add(EmiStack.of(entry.food()));
            this.outputs.add(EmiStack.of(entry.offspring()));
        }

        @Override
        public void addWidgets(WidgetHolder widgets) {
            widgets.addSlot(EmiStack.of(this.entry.parentA()), 2, 10);
            widgets.addSlot(EmiStack.of(this.entry.parentB()), 24, 10);
            widgets.addSlot(EmiStack.of(this.entry.food()), 46, 10);
            widgets.addText(Component.literal("→"), 76, 12, TEXT, false);
            widgets.addSlot(EmiStack.of(this.entry.offspring()), 160, 10).recipeContext(this);
            widgets.addText(Component.translatable("gui.genecore.jei.mating.rule"), 4, 36, TEXT, false);
            Component species = GeneCoreStacks.speciesName(this.entry.species());
            widgets.addText(Component.translatable("gui.genecore.jei.input",
                    Component.translatable("tooltip.genecore.bio_container.species", species)), 4, 50, TEXT, false);
            widgets.addText(Component.translatable("gui.genecore.jei.input", this.entry.food().getHoverName()),
                    4, 62, TEXT, false);
            widgets.addText(productLabel(this.entry.offspring()), 4, 76, TEXT, false);
        }
    }

    private static class BioGeneratorEmiRecipe extends BasicEmiRecipe {
        private final BioFuel.FuelView fuel;

        BioGeneratorEmiRecipe(ResourceLocation id, BioFuel.FuelView fuel) {
            super(BIO_GENERATOR, id, 204, 46);
            this.fuel = fuel;
            this.inputs.add(EmiStack.of(fuel.input()));
        }

        @Override
        public void addWidgets(WidgetHolder widgets) {
            widgets.addSlot(EmiStack.of(this.fuel.input()), 2, 8);
            widgets.addText(Component.literal("→"), 24, 11, TEXT, false);
            widgets.addText(Component.translatable("gui.genecore.jei.bio_generator.total",
                    String.format(Locale.ROOT, "%,d", this.fuel.totalFe())), 40, 4, TEXT, false);
            widgets.addText(Component.translatable("gui.genecore.jei.bio_generator.burn",
                    String.format(Locale.ROOT, "%.1f", this.fuel.burnTicks() / 20.0D),
                    String.format(Locale.ROOT, "%,d", this.fuel.fePerTick())), 40, 17, TEXT, false);
            int barWidth = 160;
            int filled = (int) Math.round(barWidth * Math.max(0.0, Math.min(1.0,
                    this.fuel.totalFe() / (double) Math.max(1, this.fuel.maxTotalFe()))));
            widgets.addDrawable(40, 32, barWidth, 5, (graphics, mouseX, mouseY, delta) -> {
                graphics.fill(0, 0, barWidth, 5, 0xFF3A4E66);
                if (filled > 0) {
                    graphics.fill(0, 0, filled, 5, 0xFF44D17A);
                    graphics.fill(0, 0, filled, 1, 0xFF9FF3B5);
                }
            });
        }
    }
}
