import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** Generates all JSON resources of the GeneCore mod. Usage: java JsonGen.java <resourcesDir> */
public class JsonGen {
    static Path res;
    static final String[] MACHINES = {"gene_extractor", "pcr_cycler", "reverse_transcription_machine",
            "electrophoresis_unit", "vector_assembly_bench", "gene_scanner", "embryo_culture_chamber", "incubator", "bio_generator"};
    static final String[] ITEMS = {"sample_tube", "pcr_primer", "polymerase", "buffer", "reverse_transcriptase", "dna_ligase",
            "vector_backbone", "culture_medium", "protein", "dna", "cdna", "rna", "dna_fragment", "sequenced_dna", "gene_vector",
            "chicken_sample", "cow_sample", "sheep_sample", "horse_sample", "villager_sample",
            "chicken_embryo", "cow_embryo", "sheep_embryo", "horse_embryo", "villager_embryo",
            "cultured_embryo", "scan_report", "sampler", "portable_scanner", "gene_codex"};
    static final String[] GENE_ITEMS = {"dna", "cdna", "rna", "dna_fragment", "sequenced_dna", "gene_vector"};

    static void write(String rel, String content) throws IOException {
        Path p = res.resolve(rel);
        Files.createDirectories(p.getParent());
        Files.writeString(p, content);
    }

    static String item(String id) {
        return "{\"item\":\"" + id + "\"}";
    }

    static String tag(String id) {
        return "{\"tag\":\"" + id + "\"}";
    }

    static String stack(String item, int count) {
        return "{\"id\":\"" + item + "\",\"count\":" + count + "}";
    }

    static String geneStack(String item, String gene) {
        return "{\"id\":\"genecore:" + item + "\",\"count\":1,\"components\":{\"genecore:gene\":\"" + gene + "\"}}";
    }

    // ------------------------------------------------------------------ blockstates & models
    static void models() throws IOException {
        for (String m : MACHINES) {
            StringBuilder bs = new StringBuilder("{\n  \"variants\": {\n");
            String[] facing = {"north", "east", "south", "west"};
            int[] rot = {0, 90, 180, 270};
            for (int i = 0; i < 4; i++) {
                bs.append("    \"facing=").append(facing[i]).append("\": {\"model\": \"genecore:block/").append(m).append("\"");
                if (rot[i] != 0) {
                    bs.append(", \"y\": ").append(rot[i]);
                }
                bs.append("}").append(i < 3 ? "," : "").append("\n");
            }
            bs.append("  }\n}\n");
            write("assets/genecore/blockstates/" + m + ".json", bs.toString());
            String model = "{\n  \"parent\": \"minecraft:block/cube\",\n  \"textures\": {\n"
                    + "    \"north\": \"genecore:block/" + m + "_front\",\n"
                    + "    \"east\": \"genecore:block/" + m + "_side\",\n"
                    + "    \"south\": \"genecore:block/" + m + "_side\",\n"
                    + "    \"west\": \"genecore:block/" + m + "_side\",\n"
                    + "    \"up\": \"genecore:block/" + m + "_top\",\n"
                    + "    \"down\": \"genecore:block/" + m + "_side\",\n"
                    + "    \"particle\": \"genecore:block/" + m + "_side\"\n  }\n}\n";
            write("assets/genecore/models/block/" + m + ".json", model);
            write("assets/genecore/models/item/" + m + ".json", "{\n  \"parent\": \"genecore:block/" + m + "\"\n}\n");
        }
        for (String it : ITEMS) {
            write("assets/genecore/models/item/" + it + ".json", "{\n  \"parent\": \"minecraft:item/generated\",\n  \"textures\": {\n    \"layer0\": \"genecore:item/" + it + "\"\n  }\n}\n");
        }
    }

    // ------------------------------------------------------------------ tags
    static void tags() throws IOException {
        write("data/genecore/tags/item/pcr_templates.json", "{\n  \"replace\": false,\n  \"values\": [\"genecore:dna\", \"genecore:cdna\"]\n}\n");
        write("data/genecore/tags/item/base_embryos.json", "{\n  \"replace\": false,\n  \"values\": [\"genecore:chicken_embryo\", \"genecore:cow_embryo\", \"genecore:sheep_embryo\", \"genecore:horse_embryo\", \"genecore:villager_embryo\"]\n}\n");
        write("data/genecore/tags/item/bio_fuel.json", "{\n  \"replace\": false,\n  \"values\": []\n}\n");
        write("data/genecore/tags/item/scan_targets.json", "{\n  \"replace\": false,\n  \"values\": [\n"
                + "    \"genecore:chicken_sample\", \"genecore:cow_sample\", \"genecore:sheep_sample\", \"genecore:horse_sample\", \"genecore:villager_sample\",\n"
                + "    \"genecore:dna\", \"genecore:rna\", \"genecore:cdna\", \"genecore:dna_fragment\", \"genecore:sequenced_dna\", \"genecore:gene_vector\",\n"
                + "    \"genecore:cultured_embryo\", \"genecore:scan_report\"\n  ]\n}\n");
        StringBuilder pick = new StringBuilder("{\n  \"replace\": false,\n  \"values\": [\n");
        for (int i = 0; i < MACHINES.length; i++) {
            pick.append("    \"genecore:").append(MACHINES[i]).append("\"").append(i < MACHINES.length - 1 ? "," : "").append("\n");
        }
        pick.append("  ]\n}\n");
        write("data/minecraft/tags/block/mineable/pickaxe.json", pick.toString());
    }

    // ------------------------------------------------------------------ machine recipes
    /** outputs: "item|gene|chance" (gene may be empty, item may be full id containing ':') */
    static void extraction(String name, String inputJson, String... outputs) throws IOException {
        StringBuilder sb = new StringBuilder("{\n  \"type\": \"genecore:gene_extraction\",\n  \"input\": ").append(inputJson).append(",\n  \"outputs\": [\n");
        for (int i = 0; i < outputs.length; i++) {
            String[] parts = outputs[i].split("\\|", -1);
            String itemId = parts[0].contains(":") ? parts[0] : "genecore:" + parts[0];
            String stackJson = parts[1].isEmpty() ? stack(itemId, 1) : geneStack(itemId.replace("genecore:", ""), parts[1]);
            sb.append("    {\"stack\": ").append(stackJson).append(", \"chance\": ").append(parts[2]).append("}").append(i < outputs.length - 1 ? "," : "").append("\n");
        }
        sb.append("  ],\n  \"energy\": 12000,\n  \"time\": 200\n}\n");
        write("data/genecore/recipe/gene_extraction_" + name + ".json", sb.toString());
    }

    static void machineRecipes() throws IOException {
        extraction("chicken_sample", item("genecore:chicken_sample"),
                "dna|chicken_feather|1.0", "rna|chicken_feather|0.3", "rna|chicken_lay_egg|0.65", "protein||1.0");
        extraction("cow_sample", item("genecore:cow_sample"),
                "dna|cow_milk|1.0", "rna|cow_hide|0.6", "dna|cow_hide|0.35", "protein||1.0");
        extraction("sheep_sample", item("genecore:sheep_sample"),
                "dna|sheep_wool|1.0", "rna|sheep_wool|0.5", "protein||1.0");
        extraction("horse_sample", item("genecore:horse_sample"),
                "dna|horse_speed|1.0", "rna|horse_jump|0.65", "dna|horse_jump|0.3", "protein||1.0");
        extraction("villager_sample", item("genecore:villager_sample"),
                "dna|villager_trade|1.0", "rna|villager_trade|0.5", "protein||1.0");
        extraction("feather", item("minecraft:feather"),
                "dna|chicken_feather|0.8", "protein||0.5", "rna|chicken_lay_egg|0.2");
        extraction("white_wool", item("minecraft:white_wool"),
                "dna|sheep_wool|0.8", "protein||0.4");
        extraction("leather", item("minecraft:leather"),
                "dna|cow_hide|0.8", "protein||0.5");
        extraction("egg", item("minecraft:egg"),
                "protein||1.0", "dna|chicken_lay_egg|0.3");

        write("data/genecore/recipe/pcr.json", "{\n  \"type\": \"genecore:pcr\",\n  \"template\": " + tag("genecore:pcr_templates")
                + ",\n  \"primer\": " + item("genecore:pcr_primer") + ",\n  \"polymerase\": " + item("genecore:polymerase")
                + ",\n  \"buffer\": " + item("genecore:buffer") + ",\n  \"energy\": 14400,\n  \"time\": 240\n}\n");
        write("data/genecore/recipe/reverse_transcription.json", "{\n  \"type\": \"genecore:reverse_transcription\",\n  \"rna\": " + item("genecore:rna")
                + ",\n  \"enzyme\": " + item("genecore:reverse_transcriptase") + ",\n  \"buffer\": " + item("genecore:buffer")
                + ",\n  \"energy\": 8000,\n  \"time\": 160\n}\n");
        write("data/genecore/recipe/electrophoresis.json", "{\n  \"type\": \"genecore:electrophoresis\",\n  \"fragment\": " + item("genecore:dna_fragment")
                + ",\n  \"buffer\": " + item("genecore:buffer") + ",\n  \"energy\": 8000,\n  \"time\": 200\n}\n");
        write("data/genecore/recipe/vector_assembly.json", "{\n  \"type\": \"genecore:vector_assembly\",\n  \"fragment\": " + item("genecore:sequenced_dna")
                + ",\n  \"backbone\": " + item("genecore:vector_backbone") + ",\n  \"ligase\": " + item("genecore:dna_ligase")
                + ",\n  \"energy\": 12000,\n  \"time\": 200\n}\n");
        write("data/genecore/recipe/embryo_culture.json", "{\n  \"type\": \"genecore:embryo_culture\",\n  \"embryo\": " + tag("genecore:base_embryos")
                + ",\n  \"medium\": 1,\n  \"energy\": 24000,\n  \"time\": 300\n}\n");
        write("data/genecore/recipe/incubation.json", "{\n  \"type\": \"genecore:incubation\",\n  \"embryo\": " + item("genecore:cultured_embryo")
                + ",\n  \"energy\": 30000,\n  \"time\": 500\n}\n");
        write("data/genecore/recipe/gene_scan.json", "{\n  \"type\": \"genecore:gene_scan\",\n  \"input\": " + tag("genecore:scan_targets")
                + ",\n  \"energy\": 6000,\n  \"time\": 120\n}\n");
    }

    // ------------------------------------------------------------------ crafting recipes
    static void shaped(String name, String[] pattern, String[][] keys, String resultId, int count) throws IOException {
        StringBuilder sb = new StringBuilder("{\n  \"type\": \"minecraft:crafting_shaped\",\n  \"pattern\": [");
        for (int i = 0; i < pattern.length; i++) {
            sb.append(i > 0 ? ", " : "").append("\"").append(pattern[i]).append("\"");
        }
        sb.append("],\n  \"key\": {\n");
        for (int i = 0; i < keys.length; i++) {
            sb.append("    \"").append(keys[i][0]).append("\": ").append(keys[i][1]).append(i < keys.length - 1 ? "," : "").append("\n");
        }
        sb.append("  },\n  \"result\": {\"id\": \"").append(resultId).append("\", \"count\": ").append(count).append("}\n}\n");
        write("data/genecore/recipe/" + name + ".json", sb.toString());
    }

    static void shapeless(String name, String[] ingredients, String resultId, int count) throws IOException {
        StringBuilder sb = new StringBuilder("{\n  \"type\": \"minecraft:crafting_shapeless\",\n  \"ingredients\": [\n");
        for (int i = 0; i < ingredients.length; i++) {
            sb.append("    ").append(ingredients[i]).append(i < ingredients.length - 1 ? "," : "").append("\n");
        }
        sb.append("  ],\n  \"result\": {\"id\": \"").append(resultId).append("\", \"count\": ").append(count).append("}\n}\n");
        write("data/genecore/recipe/" + name + ".json", sb.toString());
    }

    static void craftingRecipes() throws IOException {
        shaped("sample_tube", new String[]{"G", "N"}, new String[][]{{"G", item("minecraft:glass")}, {"N", item("minecraft:iron_nugget")}}, "genecore:sample_tube", 2);
        shapeless("pcr_primer", new String[]{item("minecraft:paper"), item("minecraft:sugar")}, "genecore:pcr_primer", 2);
        shapeless("polymerase", new String[]{item("genecore:protein"), item("minecraft:glowstone_dust"), item("minecraft:glass_bottle")}, "genecore:polymerase", 1);
        shapeless("buffer", new String[]{item("minecraft:glass_bottle"), item("minecraft:sugar"), item("minecraft:blue_dye")}, "genecore:buffer", 1);
        shapeless("reverse_transcriptase", new String[]{item("genecore:protein"), item("minecraft:amethyst_shard"), item("minecraft:glass_bottle")}, "genecore:reverse_transcriptase", 1);
        shapeless("dna_ligase", new String[]{item("genecore:protein"), item("minecraft:slime_ball")}, "genecore:dna_ligase", 2);
        shapeless("vector_backbone", new String[]{item("minecraft:iron_nugget"), item("minecraft:iron_nugget"), item("minecraft:iron_nugget"), item("minecraft:iron_nugget"),
                item("minecraft:glass"), item("minecraft:glass"), item("minecraft:gold_nugget")}, "genecore:vector_backbone", 2);
        shapeless("culture_medium", new String[]{item("minecraft:glass_bottle"), item("minecraft:sugar"), item("genecore:protein")}, "genecore:culture_medium", 2);
        String[] species = {"chicken", "cow", "sheep", "horse", "villager"};
        for (String s : species) {
            shapeless(s + "_embryo", new String[]{item("genecore:" + s + "_sample"), item("genecore:culture_medium"), item("minecraft:egg")}, "genecore:" + s + "_embryo", 1);
        }
        shapeless("sampler", new String[]{item("minecraft:iron_ingot"), item("minecraft:glass"), item("genecore:sample_tube")}, "genecore:sampler", 1);
        shapeless("portable_scanner", new String[]{item("minecraft:iron_ingot"), item("minecraft:iron_ingot"), item("minecraft:glass"),
                item("minecraft:redstone"), item("minecraft:amethyst_shard")}, "genecore:portable_scanner", 1);
        shapeless("gene_codex", new String[]{item("minecraft:book"), item("minecraft:leather"), item("minecraft:green_dye")}, "genecore:gene_codex", 1);
    }

    // ------------------------------------------------------------------ language files
    static void lang() throws IOException {
        Map<String, String> en = new LinkedHashMap<>();
        Map<String, String> zh = new LinkedHashMap<>();
        // items
        put(en, zh, "item.genecore.sample_tube", "Sample Tube", "采样管");
        put(en, zh, "item.genecore.pcr_primer", "PCR Primer", "PCR 引物");
        put(en, zh, "item.genecore.polymerase", "Taq Polymerase", "聚合酶");
        put(en, zh, "item.genecore.buffer", "Reaction Buffer", "缓冲液");
        put(en, zh, "item.genecore.reverse_transcriptase", "Reverse Transcriptase", "逆转录酶");
        put(en, zh, "item.genecore.dna_ligase", "DNA Ligase", "DNA 连接酶");
        put(en, zh, "item.genecore.vector_backbone", "Vector Backbone", "载体骨架");
        put(en, zh, "item.genecore.culture_medium", "Culture Medium", "培养液");
        put(en, zh, "item.genecore.protein", "Protein Extract", "蛋白质提取物");
        put(en, zh, "item.genecore.dna", "DNA", "DNA");
        put(en, zh, "item.genecore.dna.named", "DNA · %s", "DNA · %s");
        put(en, zh, "item.genecore.cdna", "cDNA", "cDNA");
        put(en, zh, "item.genecore.cdna.named", "cDNA · %s", "cDNA · %s");
        put(en, zh, "item.genecore.rna", "RNA", "RNA");
        put(en, zh, "item.genecore.rna.named", "RNA · %s", "RNA · %s");
        put(en, zh, "item.genecore.dna_fragment", "DNA Fragment", "DNA 片段");
        put(en, zh, "item.genecore.dna_fragment.named", "DNA Fragment · %s", "DNA 片段 · %s");
        put(en, zh, "item.genecore.sequenced_dna", "Sequenced DNA", "测序 DNA 片段");
        put(en, zh, "item.genecore.sequenced_dna.named", "Sequenced DNA · %s", "测序 DNA 片段 · %s");
        put(en, zh, "item.genecore.gene_vector", "Gene Vector", "基因载体");
        put(en, zh, "item.genecore.gene_vector.named", "Gene Vector · %s", "基因载体 · %s");
        put(en, zh, "item.genecore.chicken_sample", "Chicken Sample", "鸡的生物样本");
        put(en, zh, "item.genecore.cow_sample", "Cow Sample", "牛的生物样本");
        put(en, zh, "item.genecore.sheep_sample", "Sheep Sample", "羊的生物样本");
        put(en, zh, "item.genecore.horse_sample", "Horse Sample", "马的生物样本");
        put(en, zh, "item.genecore.villager_sample", "Villager Sample", "村民的生物样本");
        put(en, zh, "item.genecore.chicken_embryo", "Chicken Embryo", "鸡胚胎");
        put(en, zh, "item.genecore.cow_embryo", "Cow Embryo", "牛胚胎");
        put(en, zh, "item.genecore.sheep_embryo", "Sheep Embryo", "羊胚胎");
        put(en, zh, "item.genecore.horse_embryo", "Horse Embryo", "马胚胎");
        put(en, zh, "item.genecore.villager_embryo", "Villager Embryo", "村民胚胎");
        put(en, zh, "item.genecore.cultured_embryo", "Cultured Embryo", "培养完成的胚胎");
        put(en, zh, "item.genecore.cultured_embryo.named", "%s Cultured Embryo", "培养完成的%s胚胎");
        put(en, zh, "item.genecore.scan_report", "Scan Report", "基因检测报告");
        put(en, zh, "item.genecore.sampler", "Tissue Sampler", "组织采样器");
        put(en, zh, "item.genecore.portable_scanner", "Portable Gene Scanner", "便携基因扫描仪");
        put(en, zh, "item.genecore.gene_codex", "Gene Codex", "基因图鉴");
        put(en, zh, "itemGroup.genecore", "GeneCore", "遗传学");
        // blocks / containers
        String[][] machines = {
                {"gene_extractor", "Gene Extractor", "基因提取器", "Gene Extractor"},
                {"pcr_cycler", "PCR Cycler", "PCR 扩增仪", "PCR Cycler"},
                {"reverse_transcription_machine", "Reverse Transcription Machine", "逆转录仪", "RT Machine"},
                {"electrophoresis_unit", "Gel Electrophoresis Analyzer", "电泳检测仪", "Gel Analyzer"},
                {"vector_assembly_bench", "Gene Vector Assembly Station", "载体构建台", "Vector Bench"},
                {"gene_scanner", "Gene Scanner", "基因扫描仪", "Gene Scanner"},
                {"embryo_culture_chamber", "Embryo Culture Chamber", "胚胎培养舱", "Embryo Chamber"},
                {"incubator", "Egg Hatching Chamber", "孵化器", "Incubator"},
                {"bio_generator", "Bio Generator", "生物质发电机", "Bio Generator"}};
        for (String[] m : machines) {
            put(en, zh, "block.genecore." + m[0], m[1], m[2]);
            put(en, zh, "container.genecore." + m[0], m[3], m[2]);
        }
        put(en, zh, "container.genecore.trade", "%s's Trades", "%s 的交易");
        // species & types
        put(en, zh, "species.minecraft.chicken", "Chicken", "鸡");
        put(en, zh, "species.minecraft.cow", "Cow", "牛");
        put(en, zh, "species.minecraft.sheep", "Sheep", "羊");
        put(en, zh, "species.minecraft.horse", "Horse", "马");
        put(en, zh, "species.minecraft.villager", "Villager", "村民");
        put(en, zh, "species.genecore.mutation", "Mutation", "基因突变");
        put(en, zh, "species.genecore.unknown", "Unknown", "未知");
        put(en, zh, "gene_type.genecore.physical", "Physical", "体质");
        put(en, zh, "gene_type.genecore.production", "Production", "生产");
        put(en, zh, "gene_type.genecore.behavior", "Behavior", "行为");
        put(en, zh, "gene_type.genecore.metabolic", "Metabolic", "代谢");
        put(en, zh, "gene_type.genecore.mutation", "Mutation", "突变");
        // genes
        gene(en, zh, "chicken_feather", "Feather Coat", "绒羽", "Grows a real feather coat that slows falling.", "体表长出真实羽毛，并赋予缓降能力。");
        gene(en, zh, "chicken_lay_egg", "Oviposition", "产蛋", "Periodically lays eggs.", "会周期性地产下鸡蛋。");
        gene(en, zh, "cow_milk", "Lactation", "泌乳", "Can be milked with an empty bucket.", "可用空桶挤奶。");
        gene(en, zh, "cow_hide", "Thick Hide", "韧皮", "Recessive: tougher skin, extra health and knockback resistance. Conflicts with Feather Coat.", "隐性：皮肤更坚韧，增加生命值与击退抗性，与绒羽冲突。");
        gene(en, zh, "sheep_wool", "Wool Growth", "产毛", "Can be sheared for wool. Cannot be hosted by chickens.", "可用剪刀剪取羊毛，鸡无法承载该基因。");
        gene(en, zh, "horse_speed", "Swift Stride", "疾走", "Increases movement speed by 35%.", "移动速度提高 35%。");
        gene(en, zh, "horse_jump", "Spring Legs", "弹跳", "Increases jump strength.", "提高跳跃能力。");
        gene(en, zh, "villager_trade", "Trader Instinct", "交易本能", "Recessive: right-click with an empty hand to open a trade menu.", "隐性：空手右键可打开交易界面。");
        gene(en, zh, "bioluminescence", "Bioluminescence", "荧光", "Mutation: the body glows faintly.", "突变：身体发出荧光。");
        gene(en, zh, "hardy_constitution", "Hardy Constitution", "强健体魄", "Mutation: more health and knockback resistance.", "突变：提高生命值与击退抗性。");
        gene(en, zh, "hyper_metabolism", "Hyper Metabolism", "超代谢", "Mutation: faster movement and slow regeneration.", "突变：提高移动速度并缓慢恢复生命。");
        gene(en, zh, "toxic_spines", "Toxic Spines", "毒刺", "Mutation: attackers are poisoned. Conflicts with Feather Coat.", "突变：攻击者会中毒，与绒羽冲突。");
        put(en, zh, "gene.genecore.format.dominant", "%s (D)", "%s（显性）");
        put(en, zh, "gene.genecore.format.recessive", "%s (R)", "%s（隐性）");
        // tooltips
        put(en, zh, "tooltip.genecore.no_gene", "No gene loaded", "未装载基因");
        put(en, zh, "tooltip.genecore.none", "None", "无");
        put(en, zh, "tooltip.genecore.gene.source", "Source: %s", "来源：%s");
        put(en, zh, "tooltip.genecore.gene.type", "Type: %s", "类型：%s");
        put(en, zh, "tooltip.genecore.gene.dominant", "Dominant gene", "显性基因");
        put(en, zh, "tooltip.genecore.gene.recessive", "Recessive gene", "隐性基因");
        put(en, zh, "tooltip.genecore.gene.expression", "Expression %s%% · Stability %s%%", "表达概率 %s%% · 稳定性 %s%%");
        put(en, zh, "tooltip.genecore.gene.sequence", "Sequence: %s", "序列：%s");
        put(en, zh, "tooltip.genecore.sample.species", "Species: %s", "物种：%s");
        put(en, zh, "tooltip.genecore.sample.hint", "Use in the Gene Extractor", "放入基因提取器使用");
        put(en, zh, "tooltip.genecore.embryo.species", "Species: %s", "物种：%s");
        put(en, zh, "tooltip.genecore.embryo.hint", "Culture with gene vectors in the Embryo Culture Chamber", "在胚胎培养舱中与基因载体一起培养");
        put(en, zh, "tooltip.genecore.embryo.genes", "Genes: %s", "基因：%s");
        put(en, zh, "tooltip.genecore.embryo.hatch", "Hatch in the Egg Hatching Chamber", "放入孵化器孵化");
        put(en, zh, "tooltip.genecore.scan_report.species", "Species: %s", "物种：%s");
        put(en, zh, "tooltip.genecore.scan_report.genes", "Detected genes: %s", "检测到的基因：%s");
        // messages
        put(en, zh, "message.genecore.sampler.unsupported", "No sample kit exists for this species", "该物种没有可用的采样方案");
        put(en, zh, "message.genecore.sampler.no_tube", "You need a Sample Tube", "需要一支采样管");
        put(en, zh, "message.genecore.sampler.success", "Collected sample: %s", "已采集样本：%s");
        put(en, zh, "message.genecore.scanner.result", "Scanned %s (%s)", "已扫描 %s（%s）");
        put(en, zh, "message.genecore.scanner.genes", "Genes: %s", "基因：%s");
        put(en, zh, "message.genecore.scanner.stability", "Genome stability: %s%%", "基因稳定性：%s%%");
        put(en, zh, "message.genecore.scanner.recorded", "Codex updated", "图鉴已更新");
        put(en, zh, "message.genecore.codex.updated", "Gene Codex updated", "基因图鉴已更新");
        put(en, zh, "message.genecore.breeding.inherited", "Offspring %s inherited: %s", "后代 %s 继承了：%s");
        put(en, zh, "message.genecore.incubator.hatched", "%s hatched!", "%s 已孵化！");
        // GUI status & hints
        String[][] status = {{"idle", "Idle", "待机"}, {"working", "Running", "运行中"}, {"no_energy", "No energy", "能量不足"},
                {"no_recipe", "No valid recipe", "配方无效"}, {"output_blocked", "Output full", "输出已满"},
                {"invalid_input", "Invalid input", "输入无效"}, {"conflict", "Gene conflict", "基因冲突"},
                {"incompatible", "Incompatible species", "物种不兼容"}, {"no_space", "No space above", "上方空间不足"},
                {"complete", "Complete", "已完成"}, {"no_vector", "Insert gene vector", "请放入基因载体"}};
        for (String[] s : status) {
            put(en, zh, "gui.genecore.status." + s[0], s[1], s[2]);
        }
        put(en, zh, "gui.genecore.energy.tooltip", "Energy: %s / %s FE", "能量：%s / %s FE");
        put(en, zh, "gui.genecore.progress.tooltip", "Progress: %s%%", "进度：%s%%");
        put(en, zh, "gui.genecore.hint.pcr", "Thermal cycling: 95°C → 55°C → 72°C", "热循环：95°C → 55°C → 72°C");
        put(en, zh, "gui.genecore.hint.rt", "RNA is transcribed into cDNA", "RNA 逆转录为 cDNA");
        put(en, zh, "gui.genecore.hint.gel", "%s · %s bp", "%s · %s bp");
        put(en, zh, "gui.genecore.hint.gel_empty", "Insert a DNA fragment", "请放入 DNA 片段");
        put(en, zh, "gui.genecore.hint.vector", "Ligating the gene into the vector", "正在将基因片段连接到载体");
        put(en, zh, "gui.genecore.hint.scanner", "Scanning the sample", "正在扫描样本");
        put(en, zh, "gui.genecore.hint.embryo", "Embryo growth: 4 stages", "胚胎生长：4 个阶段");
        put(en, zh, "gui.genecore.hint.incubator", "Hatching: keep 2 free blocks above", "孵化中：上方需留 2 格空间");
        put(en, zh, "gui.genecore.hint.generator", "Burns biological matter for FE", "燃烧生物质产生 FE");
        // codex
        put(en, zh, "gui.genecore.codex.title", "Gene Codex", "基因图鉴");
        put(en, zh, "gui.genecore.codex.search", "Search", "搜索");
        put(en, zh, "gui.genecore.codex.search.hint", "Search...", "搜索…");
        put(en, zh, "gui.genecore.codex.empty", "Nothing discovered yet", "尚未发现任何条目");
        put(en, zh, "gui.genecore.codex.select", "Select an entry", "请选择左侧条目");
        put(en, zh, "gui.genecore.codex.tab.species", "Species", "物种");
        put(en, zh, "gui.genecore.codex.tab.genes", "Genes", "基因");
        put(en, zh, "gui.genecore.codex.tab.mutations", "Mutations", "突变");
        put(en, zh, "gui.genecore.codex.tab.bred", "Bred", "培育");
        put(en, zh, "gui.genecore.codex.category.species", "Species", "物种");
        put(en, zh, "gui.genecore.codex.species.source", "Species: %s", "物种：%s");
        put(en, zh, "gui.genecore.codex.species.native", "Native genes:", "天然基因：");
        put(en, zh, "gui.genecore.codex.species.hint", "Scan wild creatures with the Portable Gene Scanner.", "用便携基因扫描仪扫描野生生物以记录。");
        put(en, zh, "gui.genecore.codex.gene.source", "Source species: %s", "来源物种：%s");
        put(en, zh, "gui.genecore.codex.gene.type", "Type: %s", "类型：%s");
        put(en, zh, "gui.genecore.codex.gene.expression", "Expression %s%% · Stability %s%%", "表达概率 %s%% · 稳定性 %s%%");
        put(en, zh, "gui.genecore.codex.gene.band", "Electrophoresis band: %s bp", "电泳条带：%s bp");
        put(en, zh, "gui.genecore.codex.gene.sequence", "Sequence: %s", "序列：%s");
        put(en, zh, "gui.genecore.codex.gene.compatible", "Compatible: %s", "可兼容生物：%s");
        put(en, zh, "gui.genecore.codex.gene.compatible.all", "Compatible: all species", "可兼容生物：全部物种");
        put(en, zh, "gui.genecore.codex.gene.conflicts", "Conflicts: %s", "冲突基因：%s");
        put(en, zh, "gui.genecore.codex.gene.conflicts.none", "Conflicts: none", "冲突基因：无");
        put(en, zh, "gui.genecore.codex.bred.title", "%s · %s", "%s · %s");
        put(en, zh, "gui.genecore.codex.bred.species", "Species: %s", "物种：%s");
        put(en, zh, "gui.genecore.codex.bred.genes", "Genes: %s", "基因：%s");
        put(en, zh, "gui.genecore.codex.bred.time", "Bred at game time %s", "培育时间（游戏刻）：%s");

        write("assets/genecore/lang/en_us.json", toJson(en));
        write("assets/genecore/lang/zh_cn.json", toJson(zh));
    }

    static void put(Map<String, String> en, Map<String, String> zh, String key, String enText, String zhText) {
        en.put(key, enText);
        zh.put(key, zhText);
    }

    static void gene(Map<String, String> en, Map<String, String> zh, String id, String enName, String zhName, String enDesc, String zhDesc) {
        put(en, zh, "gene.genecore." + id, enName, zhName);
        put(en, zh, "gene.genecore." + id + ".desc", enDesc, zhDesc);
    }

    static String esc(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    static String toJson(Map<String, String> map) {
        StringBuilder sb = new StringBuilder("{\n");
        int i = 0;
        for (Map.Entry<String, String> e : map.entrySet()) {
            sb.append("  \"").append(esc(e.getKey())).append("\": \"").append(esc(e.getValue())).append("\"").append(++i < map.size() ? "," : "").append("\n");
        }
        sb.append("}\n");
        return sb.toString();
    }

    public static void main(String[] args) throws Exception {
        res = Path.of(args[0]);
        write("pack.mcmeta", "{\n  \"pack\": {\n    \"pack_format\": 34,\n    \"description\": \"GeneCore mod resources\"\n  }\n}\n");
        models();
        tags();
        machineRecipes();
        craftingRecipes();
        lang();
        System.out.println("JsonGen done");
    }
}
