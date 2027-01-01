import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;

/** Static validation of all generated assets: references, sizes and language keys. */
public class AssetCheck {
    static final List<String> errors = new ArrayList<>();
    static int checks = 0;
    static final String[] MACHINES = {"gene_extractor", "pcr_cycler", "reverse_transcription_machine",
            "electrophoresis_unit", "vector_assembly_bench", "gene_scanner", "embryo_culture_chamber", "incubator", "bio_generator"};
    static final String[] ITEMS = {"sample_tube", "pcr_primer", "polymerase", "buffer", "reverse_transcriptase", "dna_ligase",
            "vector_backbone", "culture_medium", "protein", "dna", "cdna", "rna", "dna_fragment", "sequenced_dna", "gene_vector",
            "chicken_sample", "cow_sample", "sheep_sample", "horse_sample", "villager_sample",
            "chicken_embryo", "cow_embryo", "sheep_embryo", "horse_embryo", "villager_embryo",
            "cultured_embryo", "scan_report", "sampler", "portable_scanner", "gene_codex"};
    static final String[] GENES = {"chicken_feather", "chicken_lay_egg", "cow_milk", "cow_hide", "sheep_wool", "horse_speed",
            "horse_jump", "villager_trade", "bioluminescence", "hardy_constitution", "hyper_metabolism", "toxic_spines"};
    static final String[] SKINS = {"feathered_sheep", "swift_mane_sheep", "dairy_chicken", "prism_chicken", "plumed_cow", "mutant_sheep"};

    static void check(boolean ok, String message) {
        checks++;
        if (!ok) {
            errors.add(message);
        }
    }

    static String read(Path p) throws Exception {
        return Files.readString(p);
    }

    static boolean sizeIs(Path p, int w, int h) {
        try {
            BufferedImage img = ImageIO.read(p.toFile());
            return img != null && img.getWidth() == w && img.getHeight() == h;
        } catch (Exception e) {
            return false;
        }
    }

    public static void main(String[] args) throws Exception {
        Path res = Path.of(args[0]);
        Set<String> knownIds = new HashSet<>(List.of(ITEMS));
        knownIds.addAll(List.of(MACHINES));
        Set<String> extraIds = Set.of("gene", "genes", "species", "pcr_templates", "base_embryos", "scan_targets", "bio_fuel",
                "gene_extraction", "pcr", "reverse_transcription", "electrophoresis", "vector_assembly", "embryo_culture",
                "incubation", "gene_scan", "gencode".substring(0, 0));

        for (String m : MACHINES) {
            Path bs = res.resolve("assets/genecore/blockstates/" + m + ".json");
            check(Files.exists(bs), "missing blockstate " + m);
            if (Files.exists(bs)) {
                String raw = read(bs);
                Matcher mt = Pattern.compile("\"model\": \"genecore:block/([a-z0-9_]+)\"").matcher(raw);
                int n = 0;
                while (mt.find()) {
                    n++;
                    check(Files.exists(res.resolve("assets/genecore/models/block/" + mt.group(1) + ".json")),
                            "blockstate " + m + " references missing model " + mt.group(1));
                }
                check(n == 8, "blockstate " + m + " should have 8 facing/active variants, got " + n);
            }
            Path activeModel = res.resolve("assets/genecore/models/block/" + m + "_active.json");
            check(Files.exists(activeModel), "missing active block model " + m);
            if (Files.exists(activeModel)) {
                String raw = read(activeModel);
                check(raw.contains("\"parent\": \"minecraft:block/cube\""), "active block model " + m + " parent should be minecraft:block/cube");
                check(raw.contains("\"genecore:block/" + m + "_front_active\""), "active block model " + m + " should reference " + m + "_front_active");
            }
            Path model = res.resolve("assets/genecore/models/block/" + m + ".json");
            check(Files.exists(model), "missing block model " + m);
            if (Files.exists(model)) {
                String raw = read(model);
                check(raw.contains("\"parent\": \"minecraft:block/cube\""), "block model " + m + " parent should be minecraft:block/cube");
                Matcher mt = Pattern.compile("\"genecore:block/([a-z0-9_]+)\"").matcher(raw);
                int n = 0;
                while (mt.find()) {
                    n++;
                    check(Files.exists(res.resolve("assets/genecore/textures/block/" + mt.group(1) + ".png")),
                            "model " + m + " references missing texture " + mt.group(1));
                }
                check(n >= 4, "block model " + m + " should reference at least 4 textures, got " + n);
            }
            for (String suffix : new String[]{"_top", "_side", "_front", "_front_active"}) {
                check(sizeIs(res.resolve("assets/genecore/textures/block/" + m + suffix + ".png"), 16, 16),
                        "block texture " + m + suffix + " missing or not 16x16");
            }
            check(sizeIs(res.resolve("assets/genecore/textures/gui/" + m + ".png"), 176, 166), "gui texture " + m + " missing or not 176x166");
            check(Files.exists(res.resolve("assets/genecore/models/item/" + m + ".json")), "missing machine item model " + m);
        }
        for (String id : ITEMS) {
            check(Files.exists(res.resolve("assets/genecore/models/item/" + id + ".json")), "missing item model " + id);
            check(sizeIs(res.resolve("assets/genecore/textures/item/" + id + ".png"), 16, 16), "item texture " + id + " missing or not 16x16");
        }
        check(sizeIs(res.resolve("assets/genecore/textures/gui/codex.png"), 256, 220), "codex gui missing or not 256x220");
        for (String s : SKINS) {
            check(sizeIs(res.resolve("assets/genecore/textures/entity/" + s + ".png"), 64, 32), "entity texture " + s + " missing or not 64x32");
        }
        check(sizeIs(res.resolve("assets/genecore/textures/entity/feather_overlay.png"), 64, 64), "feather_overlay missing or not 64x64");
        check(sizeIs(res.resolve("assets/genecore/textures/entity/glow_overlay.png"), 64, 64), "glow_overlay missing or not 64x64");
        check(sizeIs(res.resolve("logo.png"), 128, 128), "logo missing or not 128x128");

        for (String lang : new String[]{"en_us", "zh_cn"}) {
            String raw = read(res.resolve("assets/genecore/lang/" + lang + ".json"));
            for (String m : MACHINES) {
                check(raw.contains("\"block.genecore." + m + "\""), lang + " missing block.genecore." + m);
                check(raw.contains("\"container.genecore." + m + "\""), lang + " missing container.genecore." + m);
            }
            for (String id : ITEMS) {
                check(raw.contains("\"item.genecore." + id + "\""), lang + " missing item.genecore." + id);
            }
            for (String g : GENES) {
                check(raw.contains("\"gene.genecore." + g + "\""), lang + " missing gene name " + g);
                check(raw.contains("\"gene.genecore." + g + ".desc\""), lang + " missing gene desc " + g);
            }
        }

        // recipes & tags: referenced genecore ids must exist
        Path recipeDir = res.resolve("data/genecore/recipe");
        int recipeCount = 0;
        try (var stream = Files.list(recipeDir)) {
            for (Path recipe : stream.filter(p -> p.toString().endsWith(".json")).toList()) {
                recipeCount++;
                String raw = read(recipe);
                Matcher mt = Pattern.compile("\"genecore:([a-z0-9_]+)\"").matcher(raw);
                while (mt.find()) {
                    String id = mt.group(1);
                    check(knownIds.contains(id) || extraIds.contains(id), "recipe " + recipe.getFileName() + " references unknown id genecore:" + id);
                }
                Matcher im = Pattern.compile("\"item\": \"([a-z0-9_:]+)\"").matcher(raw);
                while (im.find()) {
                    String item = im.group(1);
                    if (item.startsWith("genecore:")) {
                        check(knownIds.contains(item.substring(9)), "recipe " + recipe.getFileName() + " references unknown item " + item);
                    }
                }
            }
        }
        check(recipeCount == 32, "expected 32 recipe files, got " + recipeCount);

        Path tagDir = res.resolve("data/genecore/tags/item");
        try (var stream = Files.list(tagDir)) {
            for (Path tagFile : stream.filter(p -> p.toString().endsWith(".json")).toList()) {
                String raw = read(tagFile);
                Matcher mt = Pattern.compile("\"genecore:([a-z0-9_]+)\"").matcher(raw);
                while (mt.find()) {
                    check(knownIds.contains(mt.group(1)), "tag " + tagFile.getFileName() + " references unknown item genecore:" + mt.group(1));
                }
            }
        }

        check(Files.exists(res.resolve("pack.mcmeta")), "missing pack.mcmeta");
        check(Files.exists(res.resolve("data/genecore/structure/genecore_platform.nbt")), "missing gametest structure");
        check(Files.exists(res.resolve("data/minecraft/tags/block/mineable/pickaxe.json")), "missing pickaxe tag");

        System.out.println("AssetCheck: checks=" + checks + " errors=" + errors.size() + " recipes=" + recipeCount);
        errors.stream().limit(40).forEach(e -> System.out.println("  ERROR: " + e));
        if (!errors.isEmpty()) {
            System.exit(1);
        }
    }
}
