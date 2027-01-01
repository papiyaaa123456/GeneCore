package com.genecore;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.genecore.api.GeneCoreApi;
import com.genecore.api.GuideChapterSpec;
import com.genecore.api.GuidePageSpec;
import com.genecore.genecore.EmbryoIncubationLogic;
import com.genecore.genecore.GeneCatalog;
import com.genecore.tutorial.TutorialCatalog;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * P2 consolidation pure-Java checks: no research/quest/codex/calibrator/organ-runtime leftovers,
 * a single tutorial-book catalog and API, unified DNA sample tube, and a single five-species
 * embryo gate. No Minecraft classes are loaded.
 */
public final class GeneCoreStage22P2ConsolidationLogicTest {
    private static int checks = 0;
    private static final Path ROOT = locateRoot();
    private static final Path RES = ROOT.resolve("src/main/resources");
    private static final Path JAVA = ROOT.resolve("src/main/java/com/genecore");

    public static void main(String[] args) {
        GeneCatalog.all();
        tutorialChecks();
        removedRuntimeChecks();
        removedResourceChecks();
        unifiedDnaChecks();
        embryoChecks();
        System.out.println("Stage 22 P2 Consolidation Logic: " + checks + " checks passed");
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
            throw new AssertionError("Stage 22 P2 check failed: " + message);
        }
    }

    private static void eq(Object expected, Object actual, String message) {
        checks++;
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError("Stage 22 P2 check failed: " + message + " (expected " + expected + ", got " + actual + ")");
        }
    }

    private static String read(Path path) {
        try {
            return Files.readString(path, StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new AssertionError("cannot read " + path, e);
        }
    }

    private static JsonObject json(Path path) {
        return JsonParser.parseString(read(path)).getAsJsonObject();
    }

    private static void tutorialChecks() {
        List<GuideChapterSpec> chapters = TutorialCatalog.chapters();
        eq(9, chapters.size(), "nine built-in tutorial chapters");
        eq(chapters.size(), GeneCoreApi.guideChapters().size(), "GeneCoreApi exposes the same chapter list");
        check(GeneCoreApi.guideChapter("genecore:basics") != null, "GeneCoreApi.chapter lookup works");
        Set<String> chapterIds = new LinkedHashSet<>();
        Set<String> pageIds = new LinkedHashSet<>();
        int previousOrder = Integer.MIN_VALUE;
        int pageCount = 0;
        JsonObject en = json(RES.resolve("assets/genecore/lang/en_us.json"));
        JsonObject zh = json(RES.resolve("assets/genecore/lang/zh_cn.json"));
        Set<String> itemIds = registeredItemIds();
        for (GuideChapterSpec chapter : chapters) {
            check(chapterIds.add(chapter.id()), "chapter id unique: " + chapter.id());
            check(chapter.order() >= previousOrder, "chapters sorted by order: " + chapter.id());
            previousOrder = chapter.order();
            check(en.has(chapter.titleKey()) && zh.has(chapter.titleKey()), "chapter title bilingual: " + chapter.titleKey());
            check(!en.get(chapter.titleKey()).getAsString().isBlank() && !zh.get(chapter.titleKey()).getAsString().isBlank(),
                    "chapter title non-empty: " + chapter.titleKey());
            check(itemIds.contains(chapter.iconItemId()), "chapter icon registered: " + chapter.iconItemId());
            check(chapter.pages().size() >= 2, "chapter has at least two pages: " + chapter.id());
            for (GuidePageSpec page : chapter.pages()) {
                pageCount++;
                check(pageIds.add(page.id()), "page id unique: " + page.id());
                check(en.has(page.titleKey()) && zh.has(page.titleKey()), "page title bilingual: " + page.titleKey());
                check(en.has(page.bodyKey()) && zh.has(page.bodyKey()), "page body bilingual: " + page.bodyKey());
                check(!en.get(page.bodyKey()).getAsString().isBlank() && !zh.get(page.bodyKey()).getAsString().isBlank(),
                        "page body non-empty: " + page.bodyKey());
                for (String icon : page.iconItemIds()) {
                    check(itemIds.contains(icon), "page icon registered: " + icon);
                }
            }
        }
        eq(18, pageCount, "built-in tutorial page count");
        GuideChapterSpec empty = new GuideChapterSpec("addon:empty", "", "", 5, null, null);
        check(empty.titleKey().equals("guide.chapter.addon.empty.title"), "default chapter title key");
        GuidePageSpec page = GuidePageSpec.of("addon:p1", "addon:p1.title", "addon:p1.body", "genecore:dna_sample_tube");
        eq(List.of("genecore:dna_sample_tube"), page.iconItemIds(), "GuidePageSpec.of keeps icons");
        for (Object key : en.keySet()) {
            check(!String.valueOf(key).startsWith("gui.genecore.codex."), "no legacy codex UI key: " + key);
            check(!String.valueOf(key).startsWith("quest.") && !String.valueOf(key).startsWith("tech."),
                    "no research/quest language key: " + key);
        }
        check(Files.exists(RES.resolve("assets/genecore/textures/gui/tutorial_book.png")), "tutorial book background texture present");
        check(Files.exists(RES.resolve("assets/genecore/textures/item/tutorial_book.png")), "tutorial book item texture present");
        check(Files.exists(RES.resolve("assets/genecore/models/item/tutorial_book.json")), "tutorial book item model present");
        check(Files.exists(RES.resolve("data/genecore/recipe/tutorial_book.json")), "tutorial book recipe present");
    }

    private static Set<String> registeredItemIds() {
        String source = read(JAVA.resolve("registry/ModItems.java"));
        Matcher matcher = Pattern.compile("ITEMS\\.register\\w*\\(\\s*\"([a-z0-9_]+)\"").matcher(source);
        Set<String> ids = new LinkedHashSet<>();
        while (matcher.find()) {
            ids.add("genecore:" + matcher.group(1));
        }
        // Machine block items are declared in ModBlocks (helper("id")) and registered as block items.
        String blocks = read(JAVA.resolve("registry/ModBlocks.java"));
        Matcher blockMatcher = Pattern.compile("=\\s*\\w+\\(\"([a-z0-9_]+)\"\\)").matcher(blocks);
        while (blockMatcher.find()) {
            ids.add("genecore:" + blockMatcher.group(1));
        }
        return ids;
    }

    private static void removedRuntimeChecks() {
        List<String> removedClasses = List.of(
                "genecore/ResearchService.java", "genecore/ResearchCatalog.java", "genecore/CodexData.java",
                "genecore/ResearchConfig.java", "client/CodexScreen.java", "client/QuestJournalScreen.java",
                "client/ClientCodexData.java", "client/ClientQuestData.java",
                "items/GeneCodexItem.java", "items/QuestJournalItem.java", "items/GeneDataItem.java",
                "items/OrganSampleItem.java", "items/EnergyMeterItem.java", "items/EfficiencyModuleItem.java",
                "items/GeneArchiveCrateItem.java", "items/SpecimenLabelItem.java", "items/ArchiveCarrierItem.java",
                "machine/GeneAnalyzerBlockEntity.java", "machine/GeneEditorBlockEntity.java",
                "machine/GeneBankBlockEntity.java", "machine/EnergyCalibratorBlockEntity.java",
                "genecore/GeneAnalyzerLogic.java", "genecore/GeneEditingLogic.java",
                "genecore/NaturalMutationEngine.java", "genecore/NaturalMutationService.java",
                "energy/CalibratableMachine.java", "energy/EnergyCalibratorLogic.java",
                "recipe/HybridEmbryoRecipe.java", "api/ResearchTreeSpec.java", "extension/ResearchResolver.java");
        for (String relative : removedClasses) {
            check(!Files.exists(JAVA.resolve(relative)), "removed runtime class absent: " + relative);
        }
        check(!Files.exists(JAVA.resolve("quest")), "quest package removed");
        check(!Files.exists(JAVA.resolve("bank")), "gene bank package removed");
        check(!Files.exists(JAVA.resolve("foundation/organ")), "organ runtime package removed");
        // Organ extension API stays available.
        check(Files.exists(ROOT.resolve("src/main/java/com/genecore/api/OrganSpec.java")), "organ API spec retained");
        check(Files.exists(ROOT.resolve("src/main/java/com/genecore/api/GuideChapterSpec.java")), "guide chapter API added");
        check(Files.exists(ROOT.resolve("src/main/java/com/genecore/api/GuidePageSpec.java")), "guide page API added");
        String context = read(ROOT.resolve("src/main/java/com/genecore/api/AddonContext.java"));
        check(context.contains("registerGuideChapter"), "AddonContext exposes registerGuideChapter");
        check(context.contains("registerOrgan"), "AddonContext still exposes registerOrgan");
        check(!context.contains("registerResearchTree"), "AddonContext no longer exposes registerResearchTree");
        String itemSrc = read(JAVA.resolve("registry/ModItems.java"));
        check(!itemSrc.contains("GeneCodexItem") && !itemSrc.contains("QuestJournalItem"),
                "no legacy codex/quest item registrations");
    }

    private static void removedResourceChecks() {
        check(!Files.exists(RES.resolve("data/genecore/quest")), "quest data directory removed");
        List<String> removedRecipes = List.of(
                "calibration_catalyst", "efficiency_module", "energy_calibrator", "energy_meter",
                "gene_analyzer", "gene_bank", "gene_codex", "gene_editor", "hybrid_embryo_crafting",
                "mutation_record", "mutation_research_note", "organ_sample", "quest_journal",
                "research_codex", "specimen_label");
        for (String recipe : removedRecipes) {
            check(!Files.exists(RES.resolve("data/genecore/recipe/" + recipe + ".json")),
                    "removed recipe absent: " + recipe);
        }
        List<String> removedIds = List.of(
                "calibration_catalyst", "efficiency_module", "energy_calibrator", "energy_meter",
                "gene_analyzer", "gene_bank", "gene_codex", "gene_editor", "organ_sample",
                "quest_journal", "research_codex", "specimen_label", "gene_archive_crate",
                "archive_card", "gene_data");
        List<Path> scanned = new ArrayList<>();
        collect(RES.resolve("data"), scanned);
        collect(RES.resolve("assets/genecore/models"), scanned);
        collect(RES.resolve("assets/genecore/blockstates"), scanned);
        for (Path file : scanned) {
            if (!file.toString().endsWith(".json")) {
                continue;
            }
            String content = read(file);
            for (String id : removedIds) {
                check(!content.contains("genecore:" + id), "no removed id " + id + " in " + ROOT.relativize(file));
            }
        }
        String en = read(RES.resolve("assets/genecore/lang/en_us.json"));
        for (String removed : List.of("gui.genecore.codex.", "quest.", "tech.", "organ.")) {
            check(!en.contains("\"" + removed), "no removed language prefix " + removed);
        }
    }

    private static void collect(Path dir, List<Path> out) {
        if (!Files.exists(dir)) {
            return;
        }
        try (var stream = Files.walk(dir)) {
            stream.filter(Files::isRegularFile).forEach(out::add);
        } catch (Exception e) {
            throw new AssertionError("cannot walk " + dir, e);
        }
    }

    private static void unifiedDnaChecks() {
        String itemSrc = read(JAVA.resolve("registry/ModItems.java"));
        Matcher matcher = Pattern.compile("ITEMS\\.register\\w*\\(\\s*\"(dna_sample_tube|sample_tube|dna|cdna|sequenced_dna|gene_vector)\"").matcher(itemSrc);
        Set<String> registered = new HashSet<>();
        while (matcher.find()) {
            registered.add(matcher.group(1));
        }
        eq(Set.of("dna_sample_tube"), registered, "only one DNA carrier item is registered");
        for (String alias : List.of("sample_tube", "dna", "cdna", "sequenced_dna", "gene_vector")) {
            check(itemSrc.contains("ITEMS.addAlias(GeneCore.rl(\"" + alias + "\"), GeneCore.rl(\"dna_sample_tube\"))"),
                    "legacy carrier id aliased to dna_sample_tube: " + alias);
        }
        for (String alias : List.of("rna_sample_tube", "protein_sample_tube")) {
            check(Pattern.compile("ITEMS\\.register\\w*\\(\\s*\"" + alias + "\"").matcher(itemSrc).find(),
                    "independent tube item exists: " + alias);
        }
        check(itemSrc.contains("ITEMS.addAlias(GeneCore.rl(\"gene_codex\"), GeneCore.rl(\"tutorial_book\"))"),
                "gene_codex legacy item aliased to tutorial_book");
        check(itemSrc.contains("ITEMS.addAlias(GeneCore.rl(\"quest_journal\"), GeneCore.rl(\"tutorial_book\"))"),
                "quest_journal legacy item aliased to tutorial_book");
    }

    private static void embryoChecks() {
        Set<String> supported = EmbryoIncubationLogic.SUPPORTED_SPECIES;
        check(supported.contains(GeneCatalog.SPECIES_CHICKEN), "chicken embryo supported");
        check(supported.contains(GeneCatalog.SPECIES_COW), "cow embryo supported");
        check(supported.contains(GeneCatalog.SPECIES_SHEEP), "sheep embryo supported");
        check(supported.contains(GeneCatalog.SPECIES_HORSE), "horse embryo supported");
        check(supported.contains(GeneCatalog.SPECIES_VILLAGER), "villager embryo supported");
        eq(12, supported.size(), "one twelve-species embryo gate including native mutant species");
        for (String species : List.of(GeneCatalog.SPECIES_LUMINOUS_CHICKEN, GeneCatalog.SPECIES_THORN_COW,
                GeneCatalog.SPECIES_FROST_CRYSTAL_SHEEP, GeneCatalog.SPECIES_FROSTHORN_RAM,
                GeneCatalog.SPECIES_EMBERBACK_BOAR, GeneCatalog.SPECIES_CRYSTALBACK_BORER,
                GeneCatalog.SPECIES_LUMEN_WEAVER)) {
            check(supported.contains(species), "native mutant species embryo supported: " + species);
            check(EmbryoIncubationLogic.validateEmbryo(species, List.of("luminous")).ok(),
                    "native mutant embryo validates for " + species);
        }
        for (String species : List.of(GeneCatalog.SPECIES_HORSE, GeneCatalog.SPECIES_VILLAGER)) {
            check(EmbryoIncubationLogic.isSupportedSpecies(species), "supported species check: " + species);
            check(EmbryoIncubationLogic.isHatchableSpecies(species), "hatchable species check: " + species);
            check(EmbryoIncubationLogic.validate(species, true, List.of(GeneCatalog.CHICKEN_FEATHER)).ok(),
                    "edited embryo validates for " + species);
            check(EmbryoIncubationLogic.validateEmbryo(species, List.of(GeneCatalog.CHICKEN_FEATHER)).ok(),
                    "cultured embryo validates for " + species);
        }
        check(!EmbryoIncubationLogic.isSupportedSpecies("minecraft:pig"), "unsupported species remains rejected");
    }
}
