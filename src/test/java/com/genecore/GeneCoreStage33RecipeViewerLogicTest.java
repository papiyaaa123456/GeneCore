package com.genecore;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import com.genecore.genecore.EmbryoIncubationLogic;
import com.genecore.genecore.Gene;
import com.genecore.genecore.GeneCatalog;

/**
 * Stage 33 pure-Java checks: concrete tagged recipe-viewer variants, untagged default DNA/embryo,
 * removal of the vanilla-host biological sample, and native mutant species samples/embryos.
 */
public final class GeneCoreStage33RecipeViewerLogicTest {
    private static int checks = 0;
    private static final Path ROOT = locateRoot();
    private static final List<String> VANILLA_HOSTS = List.of("chicken", "cow", "sheep", "horse", "villager");
    private static final List<String> NATIVE_SPECIES = List.of("luminous_chicken", "thorn_cow",
            "frost_crystal_sheep", "frosthorn_ram", "emberback_boar", "crystalback_borer", "lumen_weaver");

    public static void main(String[] args) {
        sampleRemovalChecks();
        defaultCarrierChecks();
        recipeViewerChecks();
        embryoGateChecks();
        languageChecks();
        System.out.println("Stage 33 Recipe Viewer Logic: " + checks + " checks passed");
    }

    private static Path locateRoot() {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.exists(p.resolve("src/main/java/com/genecore"))) {
            p = p.getParent();
        }
        if (p == null) {
            throw new IllegalStateException("Cannot locate project root");
        }
        return p;
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Stage 33 check failed: " + message);
        }
    }

    private static void eq(Object expected, Object actual, String message) {
        checks++;
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError("Stage 33 check failed: " + message
                    + " (expected " + expected + ", got " + actual + ")");
        }
    }

    private static String read(String relative) {
        try {
            return Files.readString(ROOT.resolve(relative), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new AssertionError("Cannot read " + relative, e);
        }
    }

    private static boolean exists(String relative) {
        return Files.exists(ROOT.resolve(relative));
    }

    private static void sampleRemovalChecks() {
        String items = read("src/main/java/com/genecore/registry/ModItems.java");
        check(!items.contains("BIOLOGICAL_SAMPLE") && !items.contains("register(\"biological_sample\""),
                "vanilla biological_sample item must be gone");
        for (String host : VANILLA_HOSTS) {
            check(!items.contains("ITEMS.addAlias(GeneCore.rl(\"" + host + "_sample\"), GeneCore.rl(\"biological_sample\"))"),
                    "legacy vanilla sample alias must be gone: " + host);
            check(!exists("src/main/resources/data/genecore/recipe/embryo_from_" + host + "_sample.json"),
                    "vanilla host embryo recipe must be gone: " + host);
            check(!exists("src/main/resources/data/genecore/recipe/gene_extraction_" + host + "_sample.json"),
                    "vanilla host extraction recipe must be gone: " + host);
        }
        check(!exists("src/main/resources/assets/genecore/models/item/biological_sample.json")
                        && !exists("src/main/resources/assets/genecore/textures/item/biological_sample.png"),
                "biological_sample model and texture must be gone");
        String sampler = read("src/main/java/com/genecore/items/SamplerItem.java");
        check(sampler.contains("naturally occurring mutant species") && !sampler.contains("shared biological_sample"),
                "sampler comments must describe native mutant samples only");
        String tab = read("src/main/java/com/genecore/registry/ModCreativeTab.java");
        check(!tab.contains("sampleOf(GeneCatalog") && !tab.contains("SPECIES_CHICKEN"),
                "creative tab must not show a chicken biological sample");
        for (String species : NATIVE_SPECIES) {
            String id = species.toUpperCase();
            check(tab.contains("ModItems." + id + "_SAMPLE.get()"), "creative tab keeps native sample: " + species);
            check(items.contains("case GeneCatalog.SPECIES_" + id + " -> " + id + "_SAMPLE.get();"),
                    "sample lookup keeps native species: " + species);
            check(exists("src/main/resources/data/genecore/recipe/gene_extraction_" + id.toLowerCase() + "_sample.json"),
                    "native extraction recipe exists: " + species);
        }
        String sampleForSpecies = items.substring(items.indexOf("public static Item sampleForSpecies"));
        check(!sampleForSpecies.contains("SPECIES_CHICKEN") && !sampleForSpecies.contains("SPECIES_COW")
                        && !sampleForSpecies.contains("SPECIES_SHEEP") && !sampleForSpecies.contains("SPECIES_HORSE")
                        && !sampleForSpecies.contains("SPECIES_VILLAGER"),
                "sampleForSpecies must reject vanilla hosts");
        for (String species : NATIVE_SPECIES) {
            String recipePath = "src/main/resources/data/genecore/recipe/embryo_from_" + species + "_sample.json";
            check(exists(recipePath), "native base embryo recipe exists: " + species);
            JsonObject recipe = JsonParser.parseString(read(recipePath)).getAsJsonObject();
            String ingredients = recipe.getAsJsonArray("ingredients").toString();
            check(ingredients.contains("\"genecore:" + species + "_sample\""),
                    "native embryo recipe consumes dedicated sample: " + species);
            JsonObject result = recipe.getAsJsonObject("result");
            eq("genecore:embryo", result.get("id").getAsString(), "native embryo result item: " + species);
            eq("genecore:" + species, result.getAsJsonObject("components").get("genecore:species").getAsString(),
                    "native embryo species component: " + species);
        }
    }

    private static void defaultCarrierChecks() {
        for (String recipe : List.of("GeneScanRecipe", "PcrRecipe", "ReverseTranscriptionRecipe", "VectorAssemblyRecipe")) {
            String source = read("src/main/java/com/genecore/recipe/" + recipe + ".java");
            check(source.contains("new ItemStack(com.genecore.registry.ModItems.DNA_SAMPLE_TUBE.get())"),
                    recipe + " default result must be untagged DNA");
            check(!source.contains("CHICKEN_FEATHER") && !source.contains("CHICKEN_LAY_EGG"),
                    recipe + " must not hard-code a chicken example");
        }
        String tab = read("src/main/java/com/genecore/registry/ModCreativeTab.java");
        check(tab.contains("output.accept(ModItems.EMBRYO.get());"),
                "creative tab must expose untagged base embryo");
        check(!tab.contains("baseEmbryo(GeneCatalog"), "creative tab must not hard-code a chicken embryo");
        check(!tab.contains("output.accept(GeneCoreStacks."), "creative tab must not expose tagged carrier examples");
    }

    private static void recipeViewerChecks() {
        String spectrum = read("src/main/java/com/genecore/compat/RecipeSpectrum.java");
        check(spectrum.contains("DnaStacks.ofGene("), "spectrum must build tagged DNA stacks");
        check(spectrum.contains("SampleTubeStacks.rnaTube("), "spectrum must build tagged RNA stacks");
        check(spectrum.contains("ProteinStacks.of("), "spectrum must build tagged protein stacks");
        check(spectrum.contains("GeneCoreStacks.baseEmbryo(") && spectrum.contains("GeneCoreStacks.culturedEmbryo("),
                "spectrum must build tagged embryos");
        check(spectrum.contains("ExtractStacks.dataOf("), "scanner spectrum must read concrete crude extracts");
        check(spectrum.contains("copyMode") && spectrum.contains("pcr_amplification"),
                "PCR spectrum must cover amplification and copy mode");
        check(spectrum.contains("RnaTypeRegistry.all()") && spectrum.contains("ProteinSynthesis.profileOf("),
                "spectrum must cover RNA/protein machines");
        check(spectrum.contains("List<EmbryoCultureRecipe> bases") && spectrum.contains("acceptsBase")
                        && spectrum.contains("acceptsCultured"),
                "embryo spectrum must cover both base-embryo and cultured-embryo re-edit recipes");
        String jei = read("src/main/java/com/genecore/compat/jei/GeneCoreJeiPlugin.java");
        String emi = read("src/main/java/com/genecore/compat/emi/GeneCoreEmiPlugin.java");
        for (String method : List.of("RecipeSpectrum.scans(", "RecipeSpectrum.pcr(", "RecipeSpectrum.reverseTranscriptions(",
                "RecipeSpectrum.gels(", "RecipeSpectrum.vectors(", "RecipeSpectrum.embryos(", "RecipeSpectrum.incubations(",
                "RecipeSpectrum.transcriptions(", "RecipeSpectrum.proteins(")) {
            check(jei.contains(method), "JEI must use concrete spectrum: " + method);
        }
        for (String method : List.of("RecipeSpectrum.scans(", "RecipeSpectrum.pcr(", "RecipeSpectrum.reverseTranscriptions(",
                "RecipeSpectrum.gels(", "RecipeSpectrum.vectors(", "RecipeSpectrum.embryos(", "RecipeSpectrum.incubations(",
                "RecipeSpectrum.transcriptions(", "RecipeSpectrum.proteins(")) {
            check(emi.contains(method), "EMI must use concrete spectrum: " + method);
        }
        check(jei.contains("RecipeSpectrum.embryos(embryo)") && emi.contains("RecipeSpectrum.embryos(embryo)"),
                "JEI/EMI must pass every embryo-culture recipe to the concrete spectrum");
        check(!jei.contains("exampleCulturedEmbryo") && !emi.contains("exampleCulturedEmbryo"),
                "recipe viewers must not use a hard-coded example embryo");
        check(!jei.contains("CHICKEN_FEATHER") && !emi.contains("CHICKEN_FEATHER"),
                "recipe viewers must not use a hard-coded chicken gene");
        check(!jei.contains("rt_display_only") && !emi.contains("rt_display_only"),
                "recipe viewers must not show the old generic RNA note");
        check(jei.contains("DNA_TRANSCRIPTION") && jei.contains("PROTEIN_SYNTHESIS")
                        && jei.contains("container.genecore.dna_transcriber")
                        && jei.contains("container.genecore.protein_synthesizer"),
                "JEI must expose DNA transcription and protein synthesis categories");
        check(emi.contains("DNA_TRANSCRIPTION") && emi.contains("PROTEIN_SYNTHESIS")
                        && emi.contains("ModBlocks.DNA_TRANSCRIBER.get()")
                        && emi.contains("ModBlocks.PROTEIN_SYNTHESIZER.get()"),
                "EMI must expose DNA transcription and protein synthesis categories");
        check(jei.contains("gui.genecore.jei.product") && jei.contains("gui.genecore.jei.input")
                        && jei.contains("gui.genecore.jei.pcr_copy") && jei.contains("gui.genecore.jei.pcr_amplify")
                        && emi.contains("gui.genecore.jei.product") && emi.contains("gui.genecore.jei.internal_data"),
                "concrete labels must be rendered in JEI/EMI");
        check(jei.contains("Math.min(7") && emi.contains("Math.min(7"),
                "extraction recipes must display all seven possible outputs");
        String tube = read("src/main/java/com/genecore/items/SampleTubeItem.java");
        check(tube.contains("tooltip.genecore.rna.name") && tube.contains("tooltip.genecore.protein.name"),
                "RNA and protein tubes must show concrete payload names");
    }

    private static void embryoGateChecks() {
        eq(12, EmbryoIncubationLogic.SUPPORTED_SPECIES.size(), "embryo gate includes native mutant species");
        for (String species : NATIVE_SPECIES) {
            String id = "genecore:" + species;
            check(EmbryoIncubationLogic.isSupportedSpecies(id), "native species embryo supported: " + species);
            List<Gene> natural = GeneCatalog.naturalGenesOf(id);
            check(!natural.isEmpty(), "native species has natural genes: " + species);
            check(EmbryoIncubationLogic.validateEmbryo(id, List.of(natural.get(0).id())).ok(),
                    "native cultured embryo validates: " + species);
        }
        for (String pseudo : List.of("genecore:engineered", "genecore:mutation")) {
            check(!EmbryoIncubationLogic.isSupportedSpecies(pseudo), "pseudo species is not embryo-capable: " + pseudo);
        }
        check(GeneCatalog.exists(GeneCatalog.LUMINOUS), "native gene registry still works");
    }

    private static void languageChecks() {
        JsonObject zh = JsonParser.parseString(read("src/main/resources/assets/genecore/lang/zh_cn.json")).getAsJsonObject();
        JsonObject en = JsonParser.parseString(read("src/main/resources/assets/genecore/lang/en_us.json")).getAsJsonObject();
        eq(846, zh.size(), "zh language key count");
        eq(846, en.size(), "en language key count");
        for (String removed : List.of("item.genecore.biological_sample", "item.genecore.biological_sample.named",
                "gui.genecore.jei.example_product", "gui.genecore.jei.rt_display_only")) {
            check(!zh.has(removed) && !en.has(removed), "removed key absent from both languages: " + removed);
        }
        for (String added : List.of("tooltip.genecore.rna.name", "tooltip.genecore.protein.name",
                "gui.genecore.jei.pcr_copy", "gui.genecore.jei.pcr_amplify", "gui.genecore.jei.internal_data")) {
            check(zh.has(added) && en.has(added), "new key present in both languages: " + added);
        }
        String sampling = zh.get("guide.genecore.page.sampling_1.body").getAsString();
        check(sampling.contains("自然变异物种") && sampling.contains("七种")
                        && !sampling.contains("鸡、牛、羊、马、村民共用"),
                "handbook sampling page must describe native mutant samples only");
        String embryos = zh.get("guide.genecore.page.embryos_1.body").getAsString();
        check(embryos.contains("自然变异物种样本"), "handbook embryo page must describe native sample embryos");
        String tutorial = read("src/main/java/com/genecore/tutorial/TutorialCatalog.java");
        check(!tutorial.contains("genecore:biological_sample")
                        && tutorial.contains("genecore:luminous_chicken_sample")
                        && tutorial.contains("genecore:frost_crystal_sheep_sample"),
                "handbook icons must not reference removed biological_sample");
        // Keep the embedded JSON map check meaningful for key equality.
        check(zh.keySet().equals(en.keySet()), "zh/en keys must match after edits");
        Map<String, ?> zhMap = zh.asMap();
        check(zhMap.size() == 846, "zh map size matches");
    }
}
