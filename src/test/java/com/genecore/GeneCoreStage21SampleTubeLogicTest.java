package com.genecore;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import javax.imageio.ImageIO;

import com.genecore.foundation.biology.BiologicalTags;
import com.genecore.foundation.biology.ProteinData;
import com.genecore.foundation.biology.ProteinDefinition;
import com.genecore.foundation.biology.ProteinRegistry;
import com.genecore.foundation.biology.RnaData;
import com.genecore.foundation.biology.RnaType;
import com.genecore.foundation.biology.RnaTypeRegistry;
import com.genecore.foundation.biology.SampleTubeContent;
import com.genecore.foundation.biology.SampleTubeKind;
import com.genecore.foundation.core.FoundationVersion;
import com.genecore.foundation.dna.BiologicalExtractData;
import com.genecore.foundation.dna.DnaData;
import com.genecore.foundation.dna.DnaDataType;
import com.genecore.foundation.dna.DnaGeneEntry;
import com.genecore.foundation.dna.DnaService;
import com.genecore.foundation.dna.DnaTags;
import com.genecore.genecore.GeneCatalog;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

/**
 * Stage 22 unified DNA sample-tube pure-Java checks. No Minecraft launch, no Minecraft classes.
 * Verifies the final design: three independent fixed sample-tube items sharing one container class,
 * DNA always on {@code genecore:dna_sample_tube} with canonical {@code dna_data}, legacy carrier ids
 * aliased away and no legacy item left in recipes/tags/models/language.
 */
public final class GeneCoreStage21SampleTubeLogicTest {
    private static int checks = 0;
    private static final Path ROOT = locateRoot();
    private static final Path RES = ROOT.resolve("src/main/resources");
    private static final Path JAVA = ROOT.resolve("src/main/java/com/genecore");

    public static void main(String[] args) {
        GeneCatalog.all();
        kindChecks();
        dnaChecks();
        rnaChecks();
        proteinChecks();
        queryChecks();
        resourceChecks();
        recipeComponentChecks();
        registrationChecks();
        System.out.println("Stage 22 Unified Sample Tube Logic: " + checks + " checks passed");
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
            throw new AssertionError("Stage 22 sample tube check failed: " + message);
        }
    }

    private static void eq(Object expected, Object actual, String message) {
        checks++;
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError("Stage 22 sample tube check failed: " + message
                    + " (expected " + expected + ", got " + actual + ")");
        }
    }

    private static void kindChecks() {
        eq(3, SampleTubeKind.values().length, "three independent payload kinds");
        eq("genecore:dna_sample_tube", SampleTubeKind.DNA.itemId(), "DNA fixed item id");
        eq("genecore:rna_sample_tube", SampleTubeKind.RNA.itemId(), "RNA fixed item id");
        eq("genecore:protein_sample_tube", SampleTubeKind.PROTEIN.itemId(), "protein fixed item id");
        for (SampleTubeKind kind : SampleTubeKind.values()) {
            eq("genecore:" + kind.contentNoun() + "_sample_tube", kind.itemId(),
                    "distinct fixed item id for " + kind);
            eq("item.genecore." + kind.contentNoun() + "_sample_tube", kind.nameKey(),
                    "fixed item name key " + kind);
            eq(kind.nameKey(), kind.emptyNameKey(), "empty tube uses fixed item name " + kind);
            eq("tooltip.genecore.sample_tube.empty_" + kind.contentNoun(), kind.emptyTooltipKey(),
                    "empty tooltip key " + kind);
        }
    }

    private static void dnaChecks() {
        DnaData single = DnaData.single("crystal", "gene_extraction", "minecraft:cow", "");
        eq(DnaDataType.SINGLE_GENE, single.type(), "single-gene DNA type");
        DnaData multi = DnaData.of(DnaDataType.MULTI_GENE,
                List.of(new DnaGeneEntry("crystal", 1), new DnaGeneEntry("hyper_metabolism", 2)),
                "sample_tube_test", "minecraft:cow", "detail");
        JsonObject json = DnaData.CODEC.encodeStart(JsonOps.INSTANCE, multi).result().orElseThrow().getAsJsonObject();
        check(json.has("schema_version"), "DNA tube payload stores schema version");
        eq(FoundationVersion.DNA_DATA_SCHEMA, json.get("schema_version").getAsInt(), "DNA schema version value");
        check(json.has("genes") && json.getAsJsonArray("genes").size() == 2, "DNA payload stores genes and counts");
        DnaData back = DnaData.CODEC.parse(JsonOps.INSTANCE, json).result().orElseThrow();
        eq(multi, back, "DNA tube payload codec round trip");
        eq(2, back.countOf("hyper_metabolism"), "DNA count preserved");
        DnaData complete = DnaData.of(DnaDataType.COMPLETE_GENOME,
                List.of(new DnaGeneEntry("crystal", 1), new DnaGeneEntry("cow_milk", 1), new DnaGeneEntry("swift", 3)),
                "genome_import", "minecraft:cow", "");
        eq(DnaDataType.COMPLETE_GENOME, complete.type(), "complete-genome DNA type");
        check(complete.distinctGenes() >= 3 && complete.countOf("swift") == 3, "complete genome keeps counts");

        Set<String> expected = DnaTags.tagsOf(multi);
        eq(expected, SampleTubeContent.dnaTags(multi), "DNA tube inherits DNA content tags");
        check(SampleTubeContent.dnaTags(multi).contains(DnaTags.CRYSTALLIZATION), "crystal tag present");
        check(SampleTubeContent.dnaTags(multi).contains(DnaTags.METABOLISM), "metabolism tag present");
        check(SampleTubeContent.dnaTags(null).isEmpty(), "null DNA has no tags");
        check(SampleTubeContent.dnaTags(DnaData.of(null, List.of(), "x", "", "")).isEmpty(), "empty DNA has no tags");
    }

    private static void rnaChecks() {
        RnaType type = RnaTypeRegistry.forProtein("crystal_nucleation_enzyme");
        check(type != null, "industrial RNA type exists");
        RnaData rna = RnaData.of(type, "tube_test", 100L, 2400);
        JsonObject json = RnaData.CODEC.encodeStart(JsonOps.INSTANCE, rna).result().orElseThrow().getAsJsonObject();
        check(json.has("schema_version"), "RNA tube payload stores schema version");
        eq(FoundationVersion.RNA_DATA_SCHEMA, json.get("schema_version").getAsInt(), "RNA schema version value");
        eq(type.id(), json.get("rna_type").getAsString(), "RNA payload stores RNA type");
        eq(type.sourceGeneId(), json.get("source_gene").getAsString(), "RNA payload stores source gene");
        eq(type.proteinId(), json.get("protein").getAsString(), "RNA payload stores target protein");
        RnaData back = RnaData.CODEC.parse(JsonOps.INSTANCE, json).result().orElseThrow();
        eq(rna, back, "RNA tube payload codec round trip");

        Set<String> expected = BiologicalTags.tagsForRna(type);
        eq(expected, SampleTubeContent.rnaTags(rna), "RNA tube inherits RNA type classification");
        check(!SampleTubeContent.rnaTags(rna).isEmpty(), "RNA tags non-empty");
        check(SampleTubeContent.rnaTags(new RnaData(1, "unknown_rna", "crystal", "x", "", true, 0L, 2400)).isEmpty(),
                "unknown RNA type has no tags");
        check(!rna.rnaTypeId().isEmpty(), "RNA payload is not DNA payload");
    }

    private static void proteinChecks() {
        ProteinDefinition def = ProteinRegistry.get("crystal_nucleation_enzyme");
        check(def != null, "industrial protein exists");
        ProteinData protein = ProteinData.of(def.id(), "sample_tube_test");
        JsonObject json = ProteinData.CODEC.encodeStart(JsonOps.INSTANCE, protein).result().orElseThrow().getAsJsonObject();
        check(json.has("schema_version"), "protein tube payload stores schema version");
        eq(FoundationVersion.PROTEIN_DATA_SCHEMA, json.get("schema_version").getAsInt(), "protein schema version");
        eq(def.id(), json.get("protein").getAsString(), "protein payload stores protein id");
        eq("sample_tube_test", json.get("source").getAsString(), "protein payload stores source");
        ProteinData back = ProteinData.CODEC.parse(JsonOps.INSTANCE, json).result().orElseThrow();
        eq(protein, back, "protein tube payload codec round trip");

        Set<String> expected = BiologicalTags.tagsForProtein(def);
        eq(expected, SampleTubeContent.proteinTags(protein), "protein tube inherits protein classification");
        check(SampleTubeContent.proteinTags(protein).contains(BiologicalTags.PROTEIN_INDUSTRIAL),
                "industrial tag present");
        check(SampleTubeContent.proteinTags(protein).contains(BiologicalTags.PROTEIN_ENZYME),
                "enzyme tag present");
        check(SampleTubeContent.proteinTags(ProteinData.of("unknown_protein", "x")).isEmpty(),
                "unknown protein has no tags");
        for (ProteinDefinition definition : ProteinRegistry.all()) {
            ProteinData d = ProteinData.of(definition.id(), "test");
            eq(BiologicalTags.tagsForProtein(definition), SampleTubeContent.proteinTags(d),
                    "all proteins map to registry tags " + definition.id());
        }
    }

    private static void queryChecks() {
        DnaData dna = DnaData.single("crystal", "x", "", "");
        check(SampleTubeContent.hasTag(SampleTubeKind.DNA, dna, null, null, DnaTags.CRYSTALLIZATION),
                "unified query DNA tag");
        check(!SampleTubeContent.hasTag(SampleTubeKind.DNA, dna, null, null, null), "null tag safe");
        check(!SampleTubeContent.hasTag(null, dna, null, null, DnaTags.CRYSTALLIZATION), "null kind safe");
        check(SampleTubeContent.hasRecognizedContent(SampleTubeKind.DNA, dna, null, null), "DNA content present");
        check(!SampleTubeContent.hasRecognizedContent(SampleTubeKind.DNA, null, null, null), "empty DNA tube");
        check(SampleTubeContent.tags(null, dna, null, null).isEmpty(), "tags null kind empty");
        Set<String> sorted = SampleTubeContent.ordered(Set.of("b", "a", "c"));
        eq(List.of("a", "b", "c"), List.copyOf(sorted), "ordered tags deterministic");
        check(SampleTubeContent.ordered(Set.of()).isEmpty(), "ordered empty safe");
    }

    private static void resourceChecks() {
        String[] names = {"dna_sample_tube", "rna_sample_tube", "protein_sample_tube"};
        boolean[][][] alphaMasks = new boolean[3][16][16];
        for (int i = 0; i < names.length; i++) {
            String name = names[i];
            Path png = RES.resolve("assets/genecore/textures/item/" + name + ".png");
            check(Files.isRegularFile(png), "fixed tube texture file exists " + name);
            BufferedImage img = readImage(png);
            check(img != null, "tube texture decodes " + name);
            eq(16, img.getWidth(), "texture width 16 (project item standard) " + name);
            eq(16, img.getHeight(), "texture height 16 (project item standard) " + name);
            check(img.getColorModel().hasAlpha(), "texture has alpha channel " + name);
            check((img.getRGB(0, 0) >>> 24) == 0, "transparent background corner " + name);
            check((img.getRGB(15, 15) >>> 24) == 0, "transparent background opposite corner " + name);
            int opaque = 0;
            int white = 0;
            Set<Integer> colors = new HashSet<>();
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    int argb = img.getRGB(x, y);
                    int a = argb >>> 24;
                    if (a == 0) {
                        continue;
                    }
                    alphaMasks[i][y][x] = true;
                    eq(255, a, "crisp opaque pixel alpha " + name);
                    opaque++;
                    colors.add(argb);
                    int r = (argb >>> 16) & 0xff;
                    int g = (argb >>> 8) & 0xff;
                    int b = argb & 0xff;
                    if (r >= 250 && g >= 250 && b >= 250) {
                        white++;
                    }
                }
            }
            check(opaque > 80 && opaque < 200, "tube silhouette occupies reasonable pixel count " + name + " " + opaque);
            check(white >= 3, "white biological motif present " + name);
            check(colors.size() >= 8, "enough palette shades for pixel art " + name);
            JsonObject model = readJson(RES.resolve("assets/genecore/models/item/" + name + ".json"));
            eq("minecraft:item/generated", model.get("parent").getAsString(), "fixed tube item model parent " + name);
            eq("genecore:item/" + name, model.getAsJsonObject("textures").get("layer0").getAsString(),
                    "fixed tube item model texture " + name);
        }
        for (int i = 1; i < 3; i++) {
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    if (alphaMasks[0][y][x] != alphaMasks[i][y][x]) {
                        throw new AssertionError("Stage 22 sample tube check failed: silhouette mask differs at "
                                + x + "," + y + " for " + names[i]);
                    }
                }
            }
        }
        checks++;
        BufferedImage dna = readImage(RES.resolve("assets/genecore/textures/item/dna_sample_tube.png"));
        BufferedImage rna = readImage(RES.resolve("assets/genecore/textures/item/rna_sample_tube.png"));
        BufferedImage protein = readImage(RES.resolve("assets/genecore/textures/item/protein_sample_tube.png"));
        check(!sameRgbAt(dna, rna, 5, 10) && !sameRgbAt(dna, protein, 5, 10)
                && !sameRgbAt(rna, protein, 5, 10), "three tube textures use different liquid palettes");

        // No generic combined sample_tube item/model/override remains.
        for (String removed : List.of("sample_tube.png", "dna.png", "rna.png", "protein.png", "cdna.png",
                "sequenced_dna.png", "gene_vector.png")) {
            check(!Files.exists(RES.resolve("assets/genecore/textures/item/" + removed)),
                    "legacy texture removed " + removed);
        }
        for (String removed : List.of("sample_tube.json", "sample_tube_dna.json", "sample_tube_rna.json",
                "sample_tube_protein.json", "dna.json", "rna.json", "protein.json", "cdna.json",
                "sequenced_dna.json", "gene_vector.json")) {
            check(!Files.exists(RES.resolve("assets/genecore/models/item/" + removed)),
                    "legacy model removed " + removed);
        }

        JsonObject allTubes = readJson(RES.resolve("data/genecore/tags/item/sample_tubes.json"));
        JsonArray allValues = allTubes.getAsJsonArray("values");
        eq(3, allValues.size(), "sample_tubes tag holds three fixed item ids");
        for (String name : names) {
            check(jsonArrayContains(allValues, "genecore:" + name), "sample_tubes tag contains " + name);
        }
        JsonObject pcrTemplates = readJson(RES.resolve("data/genecore/tags/item/pcr_templates.json"));
        JsonArray pcrValues = pcrTemplates.getAsJsonArray("values");
        eq(1, pcrValues.size(), "pcr_templates accepts only DNA sample tubes");
        check(!jsonArrayContains(pcrValues, "genecore:biological_extract"), "pcr_templates rejects biological_extract");
        check(jsonArrayContains(pcrValues, "genecore:dna_sample_tube"), "pcr_templates contains dna_sample_tube");
        for (String removed : List.of("dna_sample_tubes.json", "rna_sample_tubes.json", "protein_sample_tubes.json")) {
            check(!Files.exists(RES.resolve("data/genecore/tags/item/" + removed)),
                    "no redundant per-kind tube tag " + removed);
        }
        check(!Files.exists(RES.resolve("data/genecore/tags/item/crystal.json")),
                "no per-gene static item tags created");

        JsonObject en = readJson(RES.resolve("assets/genecore/lang/en_us.json"));
        JsonObject zh = readJson(RES.resolve("assets/genecore/lang/zh_cn.json"));
        eq(en.keySet(), zh.keySet(), "EN and ZH key sets match");
        eq(846, en.size(), "English key count after PCR / scanner / extract additions");
        eq(846, zh.size(), "Chinese key count after PCR / scanner / extract additions");
        eq("DNA Sample Tube", en.get("item.genecore.dna_sample_tube").getAsString(), "EN DNA tube name");
        eq("DNA 采样管", zh.get("item.genecore.dna_sample_tube").getAsString(), "ZH DNA tube name");
        eq("RNA Sample Tube", en.get("item.genecore.rna_sample_tube").getAsString(), "EN RNA tube name");
        eq("RNA 采样管", zh.get("item.genecore.rna_sample_tube").getAsString(), "ZH RNA tube name");
        eq("Protein Sample Tube", en.get("item.genecore.protein_sample_tube").getAsString(), "EN protein tube name");
        eq("蛋白质采样管", zh.get("item.genecore.protein_sample_tube").getAsString(), "ZH protein tube name");
        for (String removed : List.of("item.genecore.sample_tube", "item.genecore.sample_tube.dna",
                "item.genecore.sample_tube.rna", "item.genecore.sample_tube.protein",
                "item.genecore.dna", "item.genecore.dna.named", "item.genecore.rna", "item.genecore.rna.named",
                "item.genecore.cdna", "item.genecore.cdna.named", "item.genecore.sequenced_dna",
                "item.genecore.sequenced_dna.named", "item.genecore.gene_vector",
                "item.genecore.gene_vector.named", "item.genecore.protein", "item.genecore.protein.named",
                "item.genecore.dna_fragment", "item.genecore.dna_fragment.named")) {
            check(!en.has(removed) && !zh.has(removed), "removed legacy lang key absent " + removed);
        }
        for (String key : List.of("tooltip.genecore.sample_tube.empty_dna",
                "tooltip.genecore.sample_tube.empty_rna", "tooltip.genecore.sample_tube.empty_protein",
                "tooltip.genecore.sample_tube.transcription_info", "tooltip.genecore.sample_tube.target_protein",
                "tooltip.genecore.sample_tube.protein_info", "tooltip.genecore.sample_tube.function_role",
                "tooltip.genecore.dna.type_line", "tooltip.genecore.dna.contains", "tooltip.genecore.dna.gene_count")) {
            check(en.has(key) && zh.has(key), "tooltip lang key present " + key);
        }
        String itemSource = readSource("items/SampleTubeItem.java");
        check(itemSource.contains("gene.nameKey()"), "tooltip resolves gene names via registry/translation");
        check(!itemSource.contains("crystal") && !itemSource.contains("hyper_metabolism"),
                "SampleTubeItem has no hard-coded gene names");
        check(!itemSource.contains("register("), "SampleTubeItem does not register items");
    }

    private static void recipeComponentChecks() {
        Path dir = RES.resolve("data/genecore/recipe");
        int[] count = {0};
        try (var stream = Files.list(dir)) {
            stream.filter(p -> p.getFileName().toString().startsWith("gene_extraction_")
                    && p.getFileName().toString().endsWith(".json")).sorted().forEach(path -> {
                JsonObject recipe = readJson(path);
                JsonArray outputs = recipe.getAsJsonArray("outputs");
                check(outputs.size() >= 1, "extraction recipe keeps extract outputs " + path.getFileName());
                for (var element : outputs) {
                    JsonObject output = element.getAsJsonObject();
                    JsonObject stack = output.has("stack") ? output.getAsJsonObject("stack") : output;
                    String id = stack.get("id").getAsString();
                    eq("genecore:biological_extract", id,
                            "extractor outputs only biological_extract " + path.getFileName());
                    JsonObject components = stack.has("components") ? stack.getAsJsonObject("components") : new JsonObject();
                    check(components.has("genecore:extract_data"),
                            "extraction extract uses canonical extract_data " + path.getFileName());
                    check(!components.has("genecore:dna_data") && !components.has("genecore:rna_data")
                            && !components.has("genecore:protein_data"),
                            "extraction never emits finished sample tubes " + path.getFileName());
                    BiologicalExtractData data = BiologicalExtractData.CODEC
                            .parse(JsonOps.INSTANCE, components.get("genecore:extract_data"))
                            .result().orElseThrow();
                    check(!data.isEmpty() && GeneCatalog.exists(data.geneId()),
                            "extraction extract payload references a registered gene " + path.getFileName());
                    count[0]++;
                }
            });
        } catch (Exception e) {
            throw new AssertionError("Cannot scan extraction recipes", e);
        }
        check(count[0] >= 15, "all extraction outputs carry crude extract payloads");
    }

    private static void registrationChecks() {
        String items = readSource("registry/ModItems.java");
        check(items.contains("ITEMS.register(\"dna_sample_tube\""), "ModItems registers fixed dna_sample_tube");
        check(items.contains("ITEMS.register(\"rna_sample_tube\""), "ModItems registers fixed rna_sample_tube");
        check(items.contains("ITEMS.register(\"protein_sample_tube\""), "ModItems registers fixed protein_sample_tube");
        eq(3, countOccurrences(items, "new SampleTubeItem("), "three shared-class SampleTubeItem registrations");
        for (String removed : List.of("registerItem(\"dna\"", "registerItem(\"rna\"", "registerItem(\"cdna\"",
                "registerItem(\"sequenced_dna\"", "registerItem(\"gene_vector\"", "registerItem(\"protein\"",
                "ITEMS.register(\"sample_tube\"", "DNA_FRAGMENT", "\"dna_fragment\"")) {
            check(!items.contains(removed), "legacy carrier registration absent " + removed);
        }
        for (String alias : List.of("addAlias(GeneCore.rl(\"sample_tube\")", "addAlias(GeneCore.rl(\"dna\")",
                "addAlias(GeneCore.rl(\"cdna\")", "addAlias(GeneCore.rl(\"sequenced_dna\")",
                "addAlias(GeneCore.rl(\"gene_vector\")", "addAlias(GeneCore.rl(\"rna\")",
                "addAlias(GeneCore.rl(\"protein\")")) {
            check(items.contains(alias), "legacy save migration alias present " + alias);
        }
        check(!items.contains("gene_sample_tube"), "no per-gene sample tube item");
        String components = readSource("registry/ModDataComponents.java");
        check(components.contains("registerComponentType(\"dna_data\""), "reuses dna_data component");
        check(components.contains("registerComponentType(\"rna_data\""), "registers rna_data component");
        check(components.contains("registerComponentType(\"protein_data\""), "reuses protein_data component");
        check(components.contains("RnaData.CODEC"), "rna_data uses RnaData codec");
        String tags = readSource("registry/ModTags.java");
        check(tags.contains("\"sample_tubes\""), "ModTags.sample_tubes");
        for (String removed : List.of("\"dna_sample_tubes\"", "\"rna_sample_tubes\"", "\"protein_sample_tubes\"")) {
            check(!tags.contains(removed), "no per-kind static item tag " + removed);
        }
        String stacks = readSource("items/SampleTubeStacks.java");
        check(stacks.contains("isDnaTube") && stacks.contains("isRnaTube") && stacks.contains("isProteinTube"),
                "SampleTubeStacks kind queries");
        check(stacks.contains("dynamicTags") && stacks.contains("hasDynamicTag"),
                "SampleTubeStacks dynamic content query API");
        check(stacks.contains("ModDataComponents.DNA_DATA") && stacks.contains("ModDataComponents.RNA_DATA")
                && stacks.contains("ModDataComponents.PROTEIN_DATA"),
                "SampleTubeStacks reads all three payload components");
        check(stacks.contains("ModItems.DNA_SAMPLE_TUBE") && stacks.contains("ModItems.RNA_SAMPLE_TUBE")
                && stacks.contains("ModItems.PROTEIN_SAMPLE_TUBE"),
                "SampleTubeStacks uses three fixed sample-tube items");
        String dnaStacks = readSource("items/DnaStacks.java");
        check(dnaStacks.contains("ModItems.DNA_SAMPLE_TUBE"), "DnaStacks writes the unified DNA sample tube");
        check(dnaStacks.contains("stack.remove(ModDataComponents.GENE.get())"),
                "DnaStacks clears legacy gene component when writing canonical data");
        check(!dnaStacks.contains("ModItems.DNA.get()"), "DnaStacks no longer references removed DNA item");
        String client = readSource("client/ClientSetup.java");
        check(!client.contains("\"sample_kind\""), "client no longer needs component-driven item overrides");
        check(!Files.exists(JAVA.resolve("items/DnaItem.java"))
                && !Files.exists(JAVA.resolve("items/GeneItem.java"))
                && !Files.exists(JAVA.resolve("items/ProteinItem.java")),
                "obsolete carrier item classes removed");

        for (String resource : List.of("data/genecore/recipe/electrophoresis.json",
                "data/genecore/recipe/vector_assembly.json", "data/genecore/recipe/pcr.json")) {
            String text = readResource(resource);
            check(!text.matches("(?s).*\"genecore:(dna|rna|cdna|sequenced_dna|gene_vector|sample_tube|protein)\".*"),
                    "recipe has no removed legacy item id " + resource);
        }
        check(readResource("data/genecore/recipe/electrophoresis.json").contains("\"genecore:dna_sample_tube\""),
                "electrophoresis consumes unified DNA sample tube");
        check(readResource("data/genecore/recipe/vector_assembly.json").contains("\"genecore:dna_sample_tube\""),
                "vector assembly consumes unified DNA sample tube");
        check(readResource("data/genecore/recipe/reverse_transcription.json").contains("\"genecore:rna_sample_tube\""),
                "reverse transcription consumes fixed RNA sample tube");
        check(readResource("data/genecore/recipe/gene_extraction_feather.json").contains("\"genecore:extract_data\""),
                "extraction recipe writes canonical extract_data component");
        check(readResource("data/genecore/recipe/gene_extraction_feather.json").contains("\"genecore:biological_extract\""),
                "extraction recipe outputs only the crude biological extract item");
        check(!readResource("data/genecore/recipe/gene_extraction_feather.json").contains("\"genecore:dna_data\""),
                "extraction recipe no longer emits finished dna_data");
        check(!readResource("data/genecore/recipe/gene_extraction_feather.json").contains("\"genecore:protein_data\""),
                "extraction recipe no longer emits finished protein_data");
        check(!readResource("data/genecore/recipe/gene_extraction_feather.json").contains("\"genecore:rna_data\""),
                "extraction recipe no longer emits finished rna_data");
        check(!Files.exists(RES.resolve("assets/genecore/textures/item/dna_fragment.png")),
                "removed DNA fragment texture absent");
        check(!Files.exists(RES.resolve("assets/genecore/models/item/dna_fragment.json")),
                "removed DNA fragment model absent");
        String extractor = readSource("machine/GeneExtractorBlockEntity.java");
        check(extractor.contains("normalizeOutput") && extractor.contains("ExtractStacks.sanitizeOutput"),
                "gene extractor only emits biological extract payloads");
        check(extractor.contains("ExtractStacks.ofGene(geneId, animal.speciesId(), \"live_extraction\""),
                "live animal extraction writes a crude extract with provenance");
        String catalyst = readSource("items/MutationCatalystItem.java");
        check(!catalyst.contains("addCooldown") && !catalyst.contains("isOnCooldown"),
                "mutation catalyst item has no cooldown");
        String pcr = readSource("machine/PcrCyclerBlockEntity.java");
        check(pcr.contains("DnaStacks.isDna") && pcr.contains("pcr_amplification")
                && !pcr.contains("ExtractStacks.dataOf") && !pcr.contains("extract_purification"),
                "PCR cycler accepts only DNA templates and amplifies them");
        String scanner = readSource("machine/GeneScannerBlockEntity.java");
        check(scanner.contains("ExtractStacks.isExtract") && scanner.contains("extract_purification")
                && scanner.contains("DnaStacks.ofGene"),
                "Gene Scanner purifies crude extract into a DNA sample tube");
        check(!Files.exists(JAVA.resolve("items/ScanReportItem.java"))
                && !Files.exists(RES.resolve("assets/genecore/models/item/scan_report.json"))
                && !Files.exists(RES.resolve("assets/genecore/textures/item/scan_report.png")),
                "scan report item/model/texture removed");
        check(readSource("compat/emi/GeneCoreEmiPlugin.java").contains("@EmiEntrypoint"),
                "native EMI plugin entrypoint present");
        String entities = readSource("registry/ModEntities.java");
        check(entities.contains("FROSTHORN_RAM") && entities.contains("EMBERBACK_BOAR")
                && entities.contains("CRYSTALBACK_BORER") && entities.contains("LUMEN_WEAVER"),
                "four original species EntityTypes registered");
        check(readSource("entities/FrosthornRamEntity.java").contains("extends Sheep")
                && readSource("entities/EmberbackBoarEntity.java").contains("extends Pig")
                && readSource("entities/CrystalbackBorerEntity.java").contains("extends Armadillo")
                && readSource("entities/LumenWeaverEntity.java").contains("extends Spider"),
                "original species inherit vanilla AI from sheep/pig/armadillo/spider");
        check(!Files.exists(JAVA.resolve("entities/GeneCoreSpeciesEntity.java"))
                && readSource("client/ClientSetup.java").contains("FrosthornRamRenderer::new")
                && readSource("client/ClientSetup.java").contains("LumenWeaverRenderer::new"),
                "original species use dedicated models/renderers");
        for (String key : List.of("luminous_chicken_spawn_egg", "thorn_cow_spawn_egg", "frost_crystal_sheep_spawn_egg")) {
            check(readSource("registry/ModItems.java").contains(key.toUpperCase() + " ")
                    && readSource("registry/ModItems.java").contains("DeferredSpawnEggItem(() -> ModEntities." + key.replace("_spawn_egg", "").toUpperCase())
                    && readResource("assets/genecore/models/item/" + key + ".json").contains("minecraft:item/template_spawn_egg"),
                    "native mutant spawn egg uses vanilla template and dedicated entity: " + key);
        }
        String embryoScreen = readSource("machine/EmbryoEditorBlockEntity.java");
        check(embryoScreen.contains("DnaStacks.isDna(vector)"), "embryo editor accepts unified DNA sample tube");
    }

    private static String readResource(String relative) {
        try {
            return Files.readString(RES.resolve(relative), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new AssertionError("Cannot read resource " + relative, e);
        }
    }

    private static int countOccurrences(String text, String needle) {
        int count = 0;
        int idx = 0;
        while ((idx = text.indexOf(needle, idx)) >= 0) {
            count++;
            idx += needle.length();
        }
        return count;
    }

    private static boolean sameRgbAt(BufferedImage a, BufferedImage b, int x, int y) {
        return a.getRGB(x, y) == b.getRGB(x, y);
    }

    private static boolean jsonArrayContains(JsonArray array, String value) {
        for (int i = 0; i < array.size(); i++) {
            if (value.equals(array.get(i).getAsString())) {
                return true;
            }
        }
        return false;
    }

    private static BufferedImage readImage(Path path) {
        try (InputStream in = Files.newInputStream(path)) {
            return ImageIO.read(in);
        } catch (Exception e) {
            return null;
        }
    }

    private static JsonObject readJson(Path path) {
        try {
            return JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception e) {
            throw new AssertionError("Cannot read JSON " + path, e);
        }
    }

    private static String readSource(String relative) {
        try {
            return Files.readString(JAVA.resolve(relative), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new AssertionError("Cannot read source " + relative, e);
        }
    }
}


