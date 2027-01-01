package com.genecore;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.genecore.api.GeneSpec;
import com.genecore.compat.HybridInheritanceLogic;
import com.genecore.foundation.biology.ProteinAmount;
import com.genecore.foundation.biology.ProteinRegistry;
import com.genecore.foundation.biology.RnaTranscript;
import com.genecore.foundation.biology.RnaTransientPool;
import com.genecore.foundation.expression.ExpressionInput;
import com.genecore.foundation.expression.ExpressionResult;
import com.genecore.foundation.expression.ExpressionService;
import com.genecore.foundation.gene.GeneAllele;
import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.gene.Genome;
import com.genecore.genecore.ExpressionEngine;
import com.genecore.genecore.Gene;
import com.genecore.genecore.GeneCatalog;
import com.genecore.genecore.GeneInstance;
import com.genecore.genecore.GeneticProfile;
import com.genecore.genecore.MutationRiskEngine;
import com.google.gson.Gson;
import com.google.gson.JsonObject;

/**
 * Stage 30 pure-Java checks: dominance/recessive mechanism and nucleotide sequence removed,
 * stability/integrity residue cleaned, and dead leftovers from earlier deleted systems removed.
 * Also verifies deterministic expression, neutral Mendelian transmission and old addon/save data
 * that still carries removed fields remains decodable without errors.
 */
public final class GeneCoreStage30SimplificationLogicTest {
    private static int passed;

    private GeneCoreStage30SimplificationLogicTest() {
    }

    private static void check(boolean condition, String name) {
        if (!condition) {
            throw new AssertionError("Stage 30 check failed: " + name);
        }
        passed++;
    }

    private static void eq(Object expected, Object actual, String name) {
        check(expected == null ? actual == null : expected.equals(actual),
                name + " (expected " + expected + ", got " + actual + ")");
    }

    public static void main(String[] args) {
        GeneCatalog.all();
        removedTypes();
        recordShapes();
        reflectionNoLegacyNames();
        langChecks();
        deterministicExpression();
        neutralInheritance();
        rnaAndProteinWithoutIntegrity();
        legacyExtraFieldsDecode();
        System.out.println("Stage30SimplificationLogicTest passed: " + passed + " checks");
    }

    private static void removedTypes() {
        for (String name : List.of(
                "com.genecore.foundation.core.Dominance",
                "com.genecore.foundation.expression.ExpressionRolls",
                "com.genecore.foundation.analysis.AnalysisService",
                "com.genecore.foundation.analysis.AnalysisReport",
                "com.genecore.foundation.analysis.ScanDepth",
                "com.genecore.foundation.cell.CellCultureService",
                "com.genecore.foundation.cell.CellCultureState",
                "com.genecore.foundation.cell.CellStage",
                "com.genecore.foundation.cell.CultureMode")) {
            boolean missing = false;
            try {
                Class.forName(name);
            } catch (ClassNotFoundException expected) {
                missing = true;
            }
            check(missing, "removed type absent: " + name);
        }
    }

    private static RecordComponent[] components(Class<?> type) {
        RecordComponent[] components = type.getRecordComponents();
        check(components != null, type.getSimpleName() + " remains a record");
        return components;
    }

    private static void recordShapes() {
        eq(List.of("id", "sourceSpecies", "type", "compatibleSpecies", "conflicts", "bandSize", "bandColor",
                        "mutation", "metadata"),
                Arrays.stream(components(Gene.class)).map(RecordComponent::getName).collect(Collectors.toList()),
                "Gene has no dominance/expression chance/sequence components");
        eq(List.of("id", "sourceSpecies", "category", "compatibleSpecies", "conflicts", "bandSize", "bandColor",
                        "mutationOnly", "metadata"),
                Arrays.stream(components(GeneDefinition.class)).map(RecordComponent::getName).collect(Collectors.toList()),
                "GeneDefinition has no dominance/expression chance/sequence components");
        eq(List.of("geneId", "active"),
                Arrays.stream(components(GeneAllele.class)).map(RecordComponent::getName).collect(Collectors.toList()),
                "GeneAllele has no integrity component");
        eq(List.of("geneId", "active"),
                Arrays.stream(components(GeneInstance.class)).map(RecordComponent::getName).collect(Collectors.toList()),
                "GeneInstance has no integrity component");
        eq(List.of("transcriptId", "geneId", "createdAtTick", "ttlTicks"),
                Arrays.stream(components(RnaTranscript.class)).map(RecordComponent::getName).collect(Collectors.toList()),
                "RnaTranscript has no integrity component");
        eq(List.of("geneId"),
                Arrays.stream(components(HybridInheritanceLogic.ParentGene.class))
                        .map(RecordComponent::getName).collect(Collectors.toList()),
                "ParentGene carries no dominance/integrity weighting data");
        check(Arrays.stream(components(GeneSpec.class)).map(RecordComponent::getName)
                        .noneMatch(n -> n.equals("dominant") || n.equals("expressionChance") || n.equals("sequence")),
                "GeneSpec public record no longer exposes legacy fields");
    }

    private static boolean forbidden(String lowerName) {
        return lowerName.contains("dominant") || lowerName.contains("recessive")
                || lowerName.contains("expressionchance") || lowerName.contains("sequence")
                || lowerName.contains("integrity") || lowerName.contains("degraded")
                || lowerName.contains("stability");
    }

    private static void reflectionNoLegacyNames() {
        for (Class<?> type : List.of(Gene.class, GeneDefinition.class, GeneAllele.class, GeneInstance.class,
                RnaTranscript.class, GeneSpec.class, GeneSpec.Builder.class, GeneticProfile.class,
                ExpressionEngine.class, HybridInheritanceLogic.class, HybridInheritanceLogic.ParentGene.class)) {
            for (Method method : type.getDeclaredMethods()) {
                check(!forbidden(method.getName().toLowerCase()),
                        "no legacy method " + type.getSimpleName() + "." + method.getName());
            }
            for (Field field : type.getDeclaredFields()) {
                check(!forbidden(field.getName().toLowerCase()),
                        "no legacy field " + type.getSimpleName() + "." + field.getName());
            }
        }
        for (Method method : ExpressionService.class.getDeclaredMethods()) {
            if (method.getName().equals("evaluate") || method.getName().equals("evaluateCached")) {
                for (Class<?> param : method.getParameterTypes()) {
                    check(!param.getSimpleName().contains("Rolls"),
                            "ExpressionService evaluation no longer accepts random rolls: " + method);
                }
            }
        }
        long evaluateMethods = Arrays.stream(ExpressionService.class.getDeclaredMethods())
                .filter(m -> m.getName().equals("evaluate")).count();
        eq(1L, evaluateMethods, "single deterministic evaluate(input) entry point");
    }

    private static JsonObject loadLang(String path) {
        InputStream stream = GeneCoreStage30SimplificationLogicTest.class.getClassLoader().getResourceAsStream(path);
        check(stream != null, "language resource present: " + path);
        try (InputStream in = stream; InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return new Gson().fromJson(reader, JsonObject.class);
        } catch (Exception e) {
            throw new AssertionError("Failed to read " + path, e);
        }
    }

    private static Set<String> keySet(JsonObject object) {
        Set<String> keys = new LinkedHashSet<>();
        object.keySet().forEach(keys::add);
        return keys;
    }

    private static void langChecks() {
        JsonObject zh = loadLang("assets/genecore/lang/zh_cn.json");
        JsonObject en = loadLang("assets/genecore/lang/en_us.json");
        eq(846, zh.size(), "zh language key count after Stage 30 cleanup");
        eq(846, en.size(), "en language key count after Stage 30 cleanup");
        eq(keySet(zh), keySet(en), "zh/en language keys stay in parity");
        for (String key : List.of("gene.genecore.format.dominant", "gene.genecore.format.recessive",
                "growth.genecore.gui.dominant", "growth.genecore.gui.recessive",
                "tooltip.genecore.gene.dominant", "tooltip.genecore.gene.recessive",
                "tooltip.genecore.gene.sequence", "tooltip.genecore.gene.expression",
                "gui.genecore.embryo_editor.recessive", "gui.genecore.growth.mutation_source.research_note")) {
            check(!zh.has(key) && !en.has(key), "removed language key absent: " + key);
        }
        check(zh.has("gui.genecore.embryo_editor.suppressed") && en.has("gui.genecore.embryo_editor.suppressed"),
                "conflict-suppressed tag replaces recessive tag");
        for (String key : zh.keySet()) {
            String z = zh.get(key).getAsString();
            String e = en.get(key).getAsString();
            check(!z.contains("显性") && !z.contains("隐性") && !z.contains("表达概率"),
                    "Chinese text free of dominance/chance wording: " + key);
            check(!z.contains("序列：") && !z.contains("碱基序列"),
                    "Chinese text free of nucleotide sequence wording: " + key);
            check(!e.contains("Dominant:") && !e.contains("Recessive:") && !e.contains("Expression %")
                    && !e.contains("Sequence:") && !e.contains("(recessive)"),
                    "English text free of dominance/chance/sequence wording: " + key);
        }
        check(!zh.get("growth.genecore.gui.gene_inactive").getAsString().contains("隐性"),
                "inactive expression hint explains conflict suppression only");
        check(zh.get("gene.genecore.swift.desc").getAsString().contains("与装甲冲突"),
                "Swift description keeps conflict rule without dominance wording");
    }

    private static ExpressionResult evaluate(String... genes) {
        Genome genome = new Genome(Arrays.stream(genes).map(id -> new GeneAllele(id, false)).toList());
        return ExpressionService.evaluate(ExpressionInput.of("minecraft:cow", genome, "ADULT", 1.0f, "", 1));
    }

    private static void deterministicExpression() {
        ExpressionResult armorFirst = evaluate("armor", "swift");
        check(armorFirst.hasGene("armor") && !armorFirst.hasGene("swift"),
                "armor first deterministically suppresses swift");
        check(armorFirst.suppressedGenes().contains("swift"), "suppressed swift recorded");
        ExpressionResult swiftFirst = evaluate("swift", "armor");
        check(swiftFirst.hasGene("swift") && !swiftFirst.hasGene("armor"),
                "genome order alone decides conflict winner");
        check(swiftFirst.suppressedGenes().contains("armor"), "suppressed armor recorded");
        ExpressionResult repeat = evaluate("armor", "swift");
        eq(armorFirst.activeGenes(), repeat.activeGenes(), "repeated evaluation identical");
        eq(armorFirst.suppressedGenes(), repeat.suppressedGenes(), "repeated suppression identical");

        ExpressionResult nonConflicting = evaluate("crystal", "glow", "giant", "swift");
        check(nonConflicting.activeGenes().containsAll(Set.of("crystal", "glow", "giant", "swift")),
                "all non-conflicting genes express without probability rolls");
        eq(0, nonConflicting.suppressedGenes().size(), "non-conflicting genome suppresses nothing");

        for (Gene gene : GeneCatalog.all()) {
            check(gene.definition() != null, "gene still mirrors into unified registry: " + gene.id());
            check(gene.definition().id().equals(gene.id()), "definition id parity: " + gene.id());
        }
        eq(48, GeneCatalog.all().size(), "all 48 genes remain usable after cleanup");
    }

    private static HybridInheritanceLogic.Rolls fixedRolls(double transmissionRoll, double mutationRoll) {
        return new HybridInheritanceLogic.Rolls() {
            private int doubles;
            private int ints;

            @Override
            public double nextDouble() {
                return this.doubles++ < 2 ? transmissionRoll : mutationRoll;
            }

            @Override
            public int nextInt(int bound) {
                this.ints++;
                return 0;
            }
        };
    }

    private static void neutralInheritance() {
        HybridInheritanceLogic.Parent crystalParent =
                HybridInheritanceLogic.Parent.ofGenes(List.of(GeneCatalog.CRYSTAL));
        HybridInheritanceLogic.Parent glowParent =
                HybridInheritanceLogic.Parent.ofGenes(List.of(GeneCatalog.GLOW));

        HybridInheritanceLogic.Outcome passed = HybridInheritanceLogic.inherit("minecraft:cow",
                crystalParent, glowParent, MutationRiskEngine.SOURCE_BREEDING, fixedRolls(0.0D, 0.99D));
        eq(Set.of(GeneCatalog.CRYSTAL, GeneCatalog.GLOW), Set.copyOf(passed.genes()),
                "50% transmission accepts rolls below the midpoint");
        check(!passed.hasMutation(), "high mutation roll does not mutate");

        HybridInheritanceLogic.Outcome exactlyMidpoint = HybridInheritanceLogic.inherit("minecraft:cow",
                crystalParent, glowParent, MutationRiskEngine.SOURCE_BREEDING, fixedRolls(0.5D, 0.99D));
        check(exactlyMidpoint.genes().isEmpty(), "roll at 0.5 rejects transmission (neutral 50% threshold)");

        HybridInheritanceLogic.Outcome rejected = HybridInheritanceLogic.inherit("minecraft:cow",
                crystalParent, glowParent, MutationRiskEngine.SOURCE_BREEDING, fixedRolls(0.75D, 0.99D));
        check(rejected.genes().isEmpty(), "rolls above the midpoint reject transmission for every gene");

        // Conflict pairs remain capped and deterministic; expression still expresses only the first.
        HybridInheritanceLogic.Outcome conflict = HybridInheritanceLogic.inherit("minecraft:cow",
                HybridInheritanceLogic.Parent.ofGenes(List.of(GeneCatalog.ARMOR)),
                HybridInheritanceLogic.Parent.ofGenes(List.of(GeneCatalog.SWIFT)),
                MutationRiskEngine.SOURCE_BREEDING, fixedRolls(0.0D, 0.99D));
        check(conflict.conflictPairs() <= HybridInheritanceLogic.MAX_CONFLICT_PAIRS,
                "inheritance caps unresolved conflict pairs");
        check(conflict.genes().contains(GeneCatalog.ARMOR), "armor inherited neutrally");
        ExpressionResult conflictExpr = evaluate(conflict.genes().toArray(String[]::new));
        check(!(conflictExpr.hasGene(GeneCatalog.ARMOR) && conflictExpr.hasGene(GeneCatalog.SWIFT)),
                "inherited conflict never expresses both genes");
    }

    private static void rnaAndProteinWithoutIntegrity() {
        RnaTransientPool pool = new RnaTransientPool();
        List<RnaTranscript> transcripts = pool.transcribeGenome(
                List.of(new GeneAllele("crystal", true), new GeneAllele("crystal", true)), 0L);
        eq(2, transcripts.size(), "two active alleles transcribe two transcripts");
        List<ProteinAmount> proteins = ProteinRegistry.translate(transcripts);
        eq(1, proteins.size(), "same-gene transcripts group into one protein amount");
        eq(2.0f, proteins.get(0).amount(), "each transcript contributes exactly one unit without integrity scaling");
        pool.releaseAll();
    }

    private static void legacyExtraFieldsDecode() {
        // Old save JSON carrying removed fields must still decode safely (unknown fields ignored).
        String legacyProfile = "{\"genes\":[{\"gene\":\"crystal\",\"integrity\":0.4,\"active\":true,"
                + "\"dominance\":\"DOMINANT\",\"expression_chance\":0.9,\"sequence\":\"ATCGATCG\"}],"
                + "\"mutations\":1,\"stability\":25}";
        GeneticProfile parsed = GeneticProfile.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,
                com.google.gson.JsonParser.parseString(legacyProfile)).getOrThrow();
        eq(1, parsed.size(), "old profile with removed fields decodes");
        check(parsed.hasGene("crystal") && parsed.isActive("crystal"), "old profile genes/active preserved");
        eq(1, parsed.mutationCount(), "old profile mutation count preserved");
    }
}
