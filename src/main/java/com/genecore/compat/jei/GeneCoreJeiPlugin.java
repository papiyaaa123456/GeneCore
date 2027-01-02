package com.genecore.compat.jei;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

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
import com.genecore.registry.ModDataComponents;
import com.genecore.registry.ModItems;
import com.genecore.registry.ModRecipes;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;

/**
 * JEI integration. Every gene/RNA/protein/embryo recipe is expanded into concrete data-component
 * tagged variants (DNA with a gene and source species, RNA with a protein, species-tagged embryos)
 * so recipe viewers never fall back to a generic empty carrier or a hard-coded chicken example.
 * Unified carrier items still print the concrete carried name under the slot.
 */
@JeiPlugin
public class GeneCoreJeiPlugin implements IModPlugin {
    private static final ResourceLocation UID = GeneCore.rl("jei_plugin");
    private static final int TEXT_COLOR = 0xFF000000;

    public static final RecipeType<GeneExtractionRecipe> GENE_EXTRACTION =
            RecipeType.create("genecore", "gene_extraction", GeneExtractionRecipe.class);
    public static final RecipeType<RecipeSpectrum.PcrEntry> PCR =
            RecipeType.create("genecore", "pcr", RecipeSpectrum.PcrEntry.class);
    public static final RecipeType<RecipeSpectrum.RtEntry> REVERSE_TRANSCRIPTION =
            RecipeType.create("genecore", "reverse_transcription", RecipeSpectrum.RtEntry.class);
    public static final RecipeType<RecipeSpectrum.GelEntry> ELECTROPHORESIS =
            RecipeType.create("genecore", "electrophoresis", RecipeSpectrum.GelEntry.class);
    public static final RecipeType<RecipeSpectrum.EmbryoEntry> EMBRYO_CULTURE =
            RecipeType.create("genecore", "embryo_culture", RecipeSpectrum.EmbryoEntry.class);
    public static final RecipeType<RecipeSpectrum.IncubationEntry> INCUBATION =
            RecipeType.create("genecore", "incubation", RecipeSpectrum.IncubationEntry.class);
    public static final RecipeType<RecipeSpectrum.ScanEntry> GENE_SCANNING =
            RecipeType.create("genecore", "gene_scan", RecipeSpectrum.ScanEntry.class);
    public static final RecipeType<RecipeSpectrum.TranscriptionEntry> DNA_TRANSCRIPTION =
            RecipeType.create("genecore", "dna_transcription", RecipeSpectrum.TranscriptionEntry.class);
    public static final RecipeType<RecipeSpectrum.ProteinEntry> PROTEIN_SYNTHESIS =
            RecipeType.create("genecore", "protein_synthesis", RecipeSpectrum.ProteinEntry.class);
    public static final RecipeType<BioFuel.FuelView> BIO_GENERATOR =
            RecipeType.create("genecore", "bio_generator", BioFuel.FuelView.class);
    public static final RecipeType<RecipeSpectrum.BioProductionEntry> BIO_PRODUCTION =
            RecipeType.create("genecore", "bio_production", RecipeSpectrum.BioProductionEntry.class);
    public static final RecipeType<RecipeSpectrum.MatingEntry> MATING_CHAMBER =
            RecipeType.create("genecore", "mating_chamber", RecipeSpectrum.MatingEntry.class);
    public static final RecipeType<UnifiedCraftingRecipe> UNIFIED_CRAFTING =
            RecipeType.create("genecore", "unified_crafting", UnifiedCraftingRecipe.class);

    /** Display-only wrapper for crafting recipes whose result belongs to a unified species/carrier item. */
    public record UnifiedCraftingRecipe(List<Ingredient> ingredients, ItemStack result) {
    }

    @Override
    public ResourceLocation getPluginUid() {
        return UID;
    }

    // ------------------------------------------------------------------ categories
    @FunctionalInterface
    private interface Layout<T> {
        void setRecipe(IRecipeLayoutBuilder builder, T recipe);
    }

    @FunctionalInterface
    private interface Drawer<T> {
        void draw(T recipe, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY);
    }

    private static class Category<T> implements IRecipeCategory<T> {
        private final RecipeType<T> type;
        private final Component title;
        private final IDrawable icon;
        private final int width;
        private final int height;
        private final Layout<T> layout;
        private final Drawer<T> drawer;

        Category(RecipeType<T> type, Component title, IDrawable icon, int width, int height, Layout<T> layout, Drawer<T> drawer) {
            this.type = type;
            this.title = title;
            this.icon = icon;
            this.width = width;
            this.height = height;
            this.layout = layout;
            this.drawer = drawer;
        }

        @Override
        public RecipeType<T> getRecipeType() {
            return this.type;
        }

        @Override
        public Component getTitle() {
            return this.title;
        }

        @Override
        public IDrawable getIcon() {
            return this.icon;
        }

        @Override
        public int getWidth() {
            return this.width;
        }

        @Override
        public int getHeight() {
            return this.height;
        }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, T recipe, IFocusGroup focuses) {
            this.layout.setRecipe(builder, recipe);
        }

        @Override
        public void draw(T recipe, IRecipeSlotsView slotsView, GuiGraphics graphics, double mouseX, double mouseY) {
            this.drawer.draw(recipe, slotsView, graphics, mouseX, mouseY);
        }
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        IGuiHelper gui = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(
                new Category<>(GENE_EXTRACTION, Component.translatable("container.genecore.gene_extractor"),
                        gui.createDrawableItemStack(new ItemStack(ModBlocks.GENE_EXTRACTOR.get())), 240, 146,
                        GeneCoreJeiPlugin::layoutExtraction, GeneCoreJeiPlugin::drawExtraction),
                new Category<>(PCR, Component.translatable("container.genecore.pcr_cycler"),
                        gui.createDrawableItemStack(new ItemStack(ModBlocks.PCR_CYCLER.get())), 220, 92,
                        GeneCoreJeiPlugin::layoutPcr, GeneCoreJeiPlugin::drawPcr),
                new Category<>(REVERSE_TRANSCRIPTION, Component.translatable("container.genecore.reverse_transcription_machine"),
                        gui.createDrawableItemStack(new ItemStack(ModBlocks.REVERSE_TRANSCRIPTION_MACHINE.get())), 220, 92,
                        GeneCoreJeiPlugin::layoutRt, GeneCoreJeiPlugin::drawRt),
                new Category<>(ELECTROPHORESIS, Component.translatable("container.genecore.electrophoresis_unit"),
                        gui.createDrawableItemStack(new ItemStack(ModBlocks.ELECTROPHORESIS_UNIT.get())), 220, 72,
                        GeneCoreJeiPlugin::layoutGel, GeneCoreJeiPlugin::drawGel),
                new Category<>(EMBRYO_CULTURE, Component.translatable("container.genecore.embryo_editor"),
                        gui.createDrawableItemStack(new ItemStack(ModBlocks.EMBRYO_EDITOR.get())), 220, 86,
                        GeneCoreJeiPlugin::layoutEmbryo, GeneCoreJeiPlugin::drawEmbryo),
                new Category<>(INCUBATION, Component.translatable("container.genecore.embryo_culture_chamber"),
                        gui.createDrawableItemStack(new ItemStack(ModBlocks.EMBRYO_CULTURE_CHAMBER.get())), 220, 76,
                        GeneCoreJeiPlugin::layoutIncubation, GeneCoreJeiPlugin::drawIncubation),
                new Category<>(GENE_SCANNING, Component.translatable("container.genecore.gene_scanner"),
                        gui.createDrawableItemStack(new ItemStack(ModBlocks.GENE_SCANNER.get())), 240, 96,
                        GeneCoreJeiPlugin::layoutScan, GeneCoreJeiPlugin::drawScan),
                new Category<>(DNA_TRANSCRIPTION, Component.translatable("container.genecore.dna_transcriber"),
                        gui.createDrawableItemStack(new ItemStack(ModBlocks.DNA_TRANSCRIBER.get())), 240, 86,
                        GeneCoreJeiPlugin::layoutTranscription, GeneCoreJeiPlugin::drawTranscription),
                new Category<>(PROTEIN_SYNTHESIS, Component.translatable("container.genecore.protein_synthesizer"),
                        gui.createDrawableItemStack(new ItemStack(ModBlocks.PROTEIN_SYNTHESIZER.get())), 240, 92,
                        GeneCoreJeiPlugin::layoutProtein, GeneCoreJeiPlugin::drawProtein),
                new Category<>(BIO_GENERATOR, Component.translatable("container.genecore.bio_generator"),
                        gui.createDrawableItemStack(new ItemStack(ModBlocks.BIO_GENERATOR.get())), 204, 46,
                        GeneCoreJeiPlugin::layoutBioGenerator, GeneCoreJeiPlugin::drawBioGenerator),
                new Category<>(BIO_PRODUCTION, Component.translatable("container.genecore.bio_production_chamber"),
                        gui.createDrawableItemStack(new ItemStack(ModBlocks.BIO_PRODUCTION_CHAMBER.get())), 220, 86,
                        GeneCoreJeiPlugin::layoutBioProduction, GeneCoreJeiPlugin::drawBioProduction),
                new Category<>(MATING_CHAMBER, Component.translatable("container.genecore.mating_chamber"),
                        gui.createDrawableItemStack(new ItemStack(ModBlocks.MATING_CHAMBER.get())), 220, 94,
                        GeneCoreJeiPlugin::layoutMating, GeneCoreJeiPlugin::drawMating),
                new Category<>(UNIFIED_CRAFTING, Component.translatable("container.genecore.unified_crafting"),
                        gui.createDrawableItemStack(new ItemStack(ModItems.EMBRYO.get())), 200, 68,
                        GeneCoreJeiPlugin::layoutUnifiedCrafting, GeneCoreJeiPlugin::drawUnifiedCrafting));
    }

    // ------------------------------------------------------------------ layouts
    private static void layoutExtraction(IRecipeLayoutBuilder builder, GeneExtractionRecipe recipe) {
        builder.addInputSlot(4, 12).addIngredients(recipe.input());
        List<GeneExtractionRecipe.Output> outputs = recipe.outputs();
        for (int i = 0; i < Math.min(7, outputs.size()); i++) {
            builder.addOutputSlot(72 + i * 24, 6).addItemStack(outputs.get(i).stack());
        }
    }

    private static void drawExtraction(GeneExtractionRecipe recipe, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        drawText(graphics, Component.literal("→"), 36, 14);
        drawText(graphics, inputLabel(firstStack(recipe.input())), 4, 36);
        List<GeneExtractionRecipe.Output> outputs = recipe.outputs();
        for (int i = 0; i < Math.min(7, outputs.size()); i++) {
            int x = 72 + i * 24;
            drawText(graphics, Component.literal(Math.round(outputs.get(i).chance() * 100.0f) + "%"), x, 26);
            drawText(graphics, productLabel(outputs.get(i).stack()), 4, 50 + i * 10);
        }
        drawEnergy(graphics, recipe.energy(), recipe.time(), 4, 132);
    }

    private static void layoutPcr(IRecipeLayoutBuilder builder, RecipeSpectrum.PcrEntry entry) {
        builder.addInputSlot(2, 0).addItemStack(entry.template());
        if (!entry.copyMode()) {
            builder.addInputSlot(2, 20).addIngredients(entry.base().primer());
        }
        builder.addInputSlot(24, 0).addIngredients(entry.base().polymerase());
        builder.addInputSlot(24, 20).addIngredients(entry.base().buffer());
        builder.addOutputSlot(160, 8).addItemStack(entry.product());
    }

    private static void drawPcr(RecipeSpectrum.PcrEntry entry, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        drawText(graphics, Component.literal("→"), 58, 12);
        drawText(graphics, Component.translatable(entry.copyMode()
                ? "gui.genecore.jei.pcr_copy" : "gui.genecore.jei.pcr_amplify"), 78, 4);
        drawText(graphics, inputLabel(entry.template()), 4, 44);
        drawEnergy(graphics, entry.energy(), entry.time(), 4, 56);
        drawText(graphics, productLabel(entry.product()), 4, 68);
    }

    private static void layoutRt(IRecipeLayoutBuilder builder, RecipeSpectrum.RtEntry entry) {
        builder.addInputSlot(2, 0).addItemStack(entry.rna());
        builder.addInputSlot(2, 20).addIngredients(entry.base().enzyme());
        builder.addInputSlot(24, 20).addIngredients(entry.base().buffer());
        builder.addOutputSlot(160, 8).addItemStack(entry.dna());
    }

    private static void drawRt(RecipeSpectrum.RtEntry entry, IRecipeSlotsView slots, GuiGraphics graphics,
            double mouseX, double mouseY) {
        drawText(graphics, Component.literal("→"), 58, 12);
        drawText(graphics, inputLabel(entry.rna()), 4, 44);
        drawText(graphics, sourceGeneLine(entry.type().sourceGeneId()), 4, 56);
        drawEnergy(graphics, entry.base().energy(), entry.base().time(), 4, 68);
        drawText(graphics, productLabel(entry.dna()), 4, 80);
    }

    private static void layoutGel(IRecipeLayoutBuilder builder, RecipeSpectrum.GelEntry entry) {
        builder.addInputSlot(2, 10).addItemStack(entry.dna());
        builder.addInputSlot(24, 10).addIngredients(entry.base().buffer());
    }

    private static void drawGel(RecipeSpectrum.GelEntry entry, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        // Blueprint D8: visual-only display; JEI deliberately shows no output slot.
        drawText(graphics, Component.translatable("gui.genecore.jei.gel_display_only"), 46, 22);
        drawText(graphics, inputLabel(entry.dna()), 4, 44);
        drawEnergy(graphics, entry.base().energy(), entry.base().time(), 4, 56);
    }

    private static void layoutEmbryo(IRecipeLayoutBuilder builder, RecipeSpectrum.EmbryoEntry entry) {
        builder.addInputSlot(2, 10).addItemStack(entry.baseEmbryo());
        builder.addInputSlot(24, 10).addItemStack(entry.geneDna());
        builder.addInputSlot(46, 10).addItemStack(new ItemStack(ModItems.CULTURE_MEDIUM.get(), Math.max(1, entry.base().medium())));
        builder.addOutputSlot(160, 10).addItemStack(entry.culturedEmbryo());
    }

    private static void drawEmbryo(RecipeSpectrum.EmbryoEntry entry, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        drawText(graphics, Component.translatable("gui.genecore.embryo_editor.jei_vectors"), 70, 2);
        drawText(graphics, Component.literal("→"), 136, 12);
        drawEnergy(graphics, entry.base().energy(), entry.base().time(), 4, 42);
        drawText(graphics, inputLabel(entry.baseEmbryo().getHoverName().copy()
                .append(" + ").append(entry.geneDna().getHoverName())), 4, 54);
        drawText(graphics, productLabel(entry.culturedEmbryo()), 4, 68);
    }

    private static void layoutIncubation(IRecipeLayoutBuilder builder, RecipeSpectrum.IncubationEntry entry) {
        builder.addInputSlot(4, 10).addItemStack(entry.culturedEmbryo());
        builder.addInputSlot(26, 10).addItemStack(new ItemStack(ModItems.CULTURE_MEDIUM.get(), Math.max(1, entry.base().medium())));
    }

    private static void drawIncubation(RecipeSpectrum.IncubationEntry entry, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        drawText(graphics, Component.literal("→"), 50, 12);
        drawText(graphics, Component.translatable("gui.genecore.hint.embryo_hatching"), 62, 12);
        drawEnergy(graphics, entry.base().energy(), entry.base().time(), 4, 34);
        drawText(graphics, inputLabel(entry.culturedEmbryo().getHoverName().copy().append(" + ")
                .append(new ItemStack(ModItems.CULTURE_MEDIUM.get()).getHoverName())), 4, 46);
        drawText(graphics, productLabel(GeneCoreStacks.speciesName(entry.species())), 4, 60);
    }

    private static void layoutScan(IRecipeLayoutBuilder builder, RecipeSpectrum.ScanEntry entry) {
        builder.addInputSlot(2, 10).addItemStack(entry.extract());
        builder.addOutputSlot(160, 10).addItemStack(entry.dna());
    }

    private static void drawScan(RecipeSpectrum.ScanEntry entry, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        drawText(graphics, Component.literal("→"), 58, 12);
        drawEnergy(graphics, entry.base().energy(), entry.base().time(), 4, 42);
        drawText(graphics, inputLabel(entry.extract()), 4, 54);
        if (entry.sourceSpecies() != null && !entry.sourceSpecies().isBlank()) {
            drawText(graphics, Component.translatable("tooltip.genecore.extract.species",
                    GeneCoreStacks.speciesName(entry.sourceSpecies())), 4, 66);
        }
        drawText(graphics, productLabel(entry.dna()), 4, 80);
    }

    private static void layoutTranscription(IRecipeLayoutBuilder builder, RecipeSpectrum.TranscriptionEntry entry) {
        builder.addInputSlot(2, 10).addItemStack(entry.dna());
        builder.addOutputSlot(160, 10).addItemStack(entry.rna());
    }

    private static void drawTranscription(RecipeSpectrum.TranscriptionEntry entry, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        drawText(graphics, Component.literal("→"), 58, 12);
        drawText(graphics, inputLabel(entry.dna()), 4, 44);
        drawText(graphics, sourceGeneLine(entry.type().sourceGeneId()), 4, 56);
        drawText(graphics, Component.translatable("gui.genecore.jei.internal_data", entry.rna().getHoverName()), 4, 70);
    }

    private static void layoutProtein(IRecipeLayoutBuilder builder, RecipeSpectrum.ProteinEntry entry) {
        builder.addInputSlot(2, 10).addItemStack(entry.rna());
        builder.addOutputSlot(160, 10).addItemStack(entry.protein());
    }

    private static void drawProtein(RecipeSpectrum.ProteinEntry entry, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        drawText(graphics, Component.literal("→"), 58, 12);
        drawText(graphics, inputLabel(entry.rna()), 4, 44);
        drawEnergy(graphics, entry.energy(), entry.ticks(), 4, 56);
        drawText(graphics, productLabel(entry.protein()), 4, 70);
    }

    private static void layoutBioGenerator(IRecipeLayoutBuilder builder, BioFuel.FuelView fuel) {
        builder.addInputSlot(2, 8).addItemStack(fuel.input());
    }

    private static void drawBioGenerator(BioFuel.FuelView fuel, IRecipeSlotsView slots, GuiGraphics graphics,
            double mouseX, double mouseY) {
        drawText(graphics, Component.literal("→"), 24, 11);
        drawText(graphics, Component.translatable("gui.genecore.jei.bio_generator.total",
                formatNumber(fuel.totalFe())), 40, 4);
        drawText(graphics, Component.translatable("gui.genecore.jei.bio_generator.burn",
                formatSeconds(fuel.burnTicks()), formatNumber(fuel.fePerTick())), 40, 17);
        int barWidth = 160;
        int filled = (int) Math.round(barWidth * Math.max(0.0, Math.min(1.0,
                fuel.totalFe() / (double) Math.max(1, fuel.maxTotalFe()))));
        graphics.fill(40, 32, 40 + barWidth, 37, 0xFF3A4E66);
        if (filled > 0) {
            graphics.fill(40, 32, 40 + filled, 37, 0xFF44D17A);
            graphics.fill(40, 32, 40 + filled, 33, 0xFF9FF3B5);
        }
    }

    private static void layoutBioProduction(IRecipeLayoutBuilder builder, RecipeSpectrum.BioProductionEntry entry) {
        builder.addInputSlot(2, 10).addItemStack(entry.creature());
        builder.addInputSlot(24, 10).addItemStack(entry.water());
        builder.addOutputSlot(160, 10).addItemStack(entry.output());
    }

    private static void drawBioProduction(RecipeSpectrum.BioProductionEntry entry, IRecipeSlotsView slots,
            GuiGraphics graphics, double mouseX, double mouseY) {
        drawText(graphics, Component.literal("→"), 58, 12);
        drawText(graphics, Component.literal(entry.energyPerCycle() + " FE · "
                + formatSeconds(entry.cycleTicks()) + "s"), 4, 34);
        drawText(graphics, Component.translatable("gui.genecore.jei.photosynthesis.rule"), 4, 46);
        drawText(graphics, productLabel(entry.output()), 4, 64);
    }

    private static void layoutMating(IRecipeLayoutBuilder builder, RecipeSpectrum.MatingEntry entry) {
        builder.addInputSlot(2, 10).addItemStack(entry.parentA());
        builder.addInputSlot(24, 10).addItemStack(entry.parentB());
        builder.addInputSlot(46, 10).addItemStack(entry.food());
        builder.addOutputSlot(160, 10).addItemStack(entry.offspring());
    }

    private static void drawMating(RecipeSpectrum.MatingEntry entry, IRecipeSlotsView slots,
            GuiGraphics graphics, double mouseX, double mouseY) {
        drawText(graphics, Component.literal("→"), 76, 12);
        drawText(graphics, Component.translatable("gui.genecore.jei.mating.rule"), 4, 36);
        Component species = GeneCoreStacks.speciesName(entry.species());
        drawText(graphics, Component.translatable("gui.genecore.jei.input",
                Component.translatable("tooltip.genecore.bio_container.species", species)), 4, 50);
        drawText(graphics, Component.translatable("gui.genecore.jei.input", entry.food().getHoverName()), 4, 62);
        drawText(graphics, productLabel(entry.offspring()), 4, 76);
    }

    private static String formatNumber(int value) {
        return String.format(Locale.ROOT, "%,d", value);
    }

    private static String formatSeconds(int ticks) {
        return String.format(Locale.ROOT, "%.1f", ticks / 20.0D);
    }

    private static void layoutUnifiedCrafting(IRecipeLayoutBuilder builder, UnifiedCraftingRecipe recipe) {
        for (int i = 0; i < Math.min(6, recipe.ingredients().size()); i++) {
            int x = 4 + (i % 3) * 22;
            int y = 8 + (i / 3) * 22;
            builder.addInputSlot(x, y).addIngredients(recipe.ingredients().get(i));
        }
        builder.addOutputSlot(116, 8).addItemStack(recipe.result());
    }

    private static void drawUnifiedCrafting(UnifiedCraftingRecipe recipe, IRecipeSlotsView slots,
            GuiGraphics graphics, double mouseX, double mouseY) {
        drawText(graphics, Component.literal("→"), 86, 12);
        drawText(graphics, productLabel(recipe.result()), 4, 56);
    }

    // ------------------------------------------------------------------ drawing helpers
    private static void drawText(GuiGraphics graphics, Component text, int x, int y) {
        graphics.drawString(Minecraft.getInstance().font, text, x, y, TEXT_COLOR, false);
    }

    private static void drawEnergy(GuiGraphics graphics, int energy, int time, int x, int y) {
        drawText(graphics, Component.literal(energy + " FE · " + time + "t"), x, y);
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

    private static ItemStack firstStack(Ingredient ingredient) {
        ItemStack[] stacks = ingredient.getItems();
        return stacks.length == 0 ? ItemStack.EMPTY : stacks[0];
    }

    // ------------------------------------------------------------------ recipes & catalysts
    private static <I extends net.minecraft.world.item.crafting.RecipeInput, T extends Recipe<I>> List<T> all(RecipeManager manager, net.minecraft.world.item.crafting.RecipeType<T> type) {
        return manager.getAllRecipesFor(type).stream().map(RecipeHolder::value).toList();
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        Level level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        RecipeManager manager = level.getRecipeManager();
        List<GeneExtractionRecipe> extractions = all(manager, ModRecipes.GENE_EXTRACTION_TYPE.get());
        registration.addRecipes(GENE_EXTRACTION, extractions);
        List<GeneScanRecipe> scans = all(manager, ModRecipes.GENE_SCAN_TYPE.get());
        if (!scans.isEmpty()) {
            registration.addRecipes(GENE_SCANNING, RecipeSpectrum.scans(scans.get(0), extractions));
        }

        List<PcrRecipe> pcr = all(manager, ModRecipes.PCR_TYPE.get());
        if (!pcr.isEmpty()) {
            registration.addRecipes(PCR, RecipeSpectrum.pcr(pcr.get(0)));
        }
        List<ReverseTranscriptionRecipe> rt = all(manager, ModRecipes.REVERSE_TRANSCRIPTION_TYPE.get());
        if (!rt.isEmpty()) {
            registration.addRecipes(REVERSE_TRANSCRIPTION, RecipeSpectrum.reverseTranscriptions(rt.get(0)));
        }
        List<ElectrophoresisRecipe> gel = all(manager, ModRecipes.ELECTROPHORESIS_TYPE.get());
        if (!gel.isEmpty()) {
            registration.addRecipes(ELECTROPHORESIS, RecipeSpectrum.gels(gel.get(0)));
        }
        List<EmbryoCultureRecipe> embryo = all(manager, ModRecipes.EMBRYO_CULTURE_TYPE.get());
        if (!embryo.isEmpty()) {
            registration.addRecipes(EMBRYO_CULTURE, RecipeSpectrum.embryos(embryo));
        }
        List<IncubationRecipe> incubation = all(manager, ModRecipes.INCUBATION_TYPE.get());
        if (!incubation.isEmpty()) {
            registration.addRecipes(INCUBATION, RecipeSpectrum.incubations(incubation.get(0)));
        }
        registration.addRecipes(DNA_TRANSCRIPTION, RecipeSpectrum.transcriptions());
        registration.addRecipes(PROTEIN_SYNTHESIS, RecipeSpectrum.proteins());
        registration.addRecipes(BIO_GENERATOR, BioFuel.displayFuels());
        registration.addRecipes(BIO_PRODUCTION, RecipeSpectrum.bioProduction());
        registration.addRecipes(MATING_CHAMBER, RecipeSpectrum.mating());

        List<UnifiedCraftingRecipe> unifiedCrafting = new ArrayList<>();
        for (RecipeHolder<?> holder : manager.getRecipes()) {
            if (!(holder.value() instanceof CraftingRecipe crafting)) {
                continue;
            }
            ItemStack result = crafting.getResultItem(level.registryAccess());
            if (result.isEmpty() || !result.has(ModDataComponents.SPECIES.get())) {
                continue;
            }
            List<Ingredient> ingredients = crafting.getIngredients().stream().filter(i -> !i.isEmpty()).toList();
            if (!ingredients.isEmpty()) {
                unifiedCrafting.add(new UnifiedCraftingRecipe(ingredients, result.copy()));
            }
        }
        registration.addRecipes(UNIFIED_CRAFTING, unifiedCrafting);
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.GENE_EXTRACTOR.get()), GENE_EXTRACTION);
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.PCR_CYCLER.get()), PCR);
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.REVERSE_TRANSCRIPTION_MACHINE.get()), REVERSE_TRANSCRIPTION);
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.ELECTROPHORESIS_UNIT.get()), ELECTROPHORESIS);
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.EMBRYO_EDITOR.get()), EMBRYO_CULTURE);
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.EMBRYO_CULTURE_CHAMBER.get()), INCUBATION);
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.GENE_SCANNER.get()), GENE_SCANNING);
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.DNA_TRANSCRIBER.get()), DNA_TRANSCRIPTION);
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.PROTEIN_SYNTHESIZER.get()), PROTEIN_SYNTHESIS);
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.BIO_GENERATOR.get()), BIO_GENERATOR);
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.BIO_PRODUCTION_CHAMBER.get()), BIO_PRODUCTION);
        registration.addRecipeCatalyst(new ItemStack(ModBlocks.MATING_CHAMBER.get()), MATING_CHAMBER);
        registration.addRecipeCatalyst(new ItemStack(Items.CRAFTING_TABLE), UNIFIED_CRAFTING);
    }

    // No registerGuiHandlers / addRecipeClickArea: all machines share MachineScreen, and JEI's
    // "show recipes" click areas sit directly on our progress/status/visual regions. JEI then
    // draws its own tooltip over ours and registers several recipe types on the same rectangle.
    // Recipes remain browsable from the JEI item list and machine catalysts registered above.
}
