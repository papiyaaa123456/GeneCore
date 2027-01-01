package com.genecore.tutorial;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.genecore.api.GuideChapterSpec;
import com.genecore.api.GuidePageSpec;
import com.genecore.extension.ExtensionPlatform;
import com.genecore.extension.ExtensionRegistries;
import com.genecore.extension.Sourced;

/**
 * Shared tutorial-book catalog. Core chapters are defined here; addon chapters registered through
 * {@code AddonContext.registerGuideChapter} are merged in by order and id. The catalog is pure
 * Java data so it can be unit tested without launching Minecraft.
 */
public final class TutorialCatalog {
    private static final List<GuideChapterSpec> CORE = buildCore();

    private TutorialCatalog() {
    }

    private static List<GuideChapterSpec> buildCore() {
        List<GuideChapterSpec> list = new ArrayList<>();
        list.add(chapter("basics", "genecore:dna_sample_tube", 10, List.of(
                page("basics_1", "genecore:portable_scanner", "genecore:cell_culture_chamber"),
                page("basics_2", "genecore:tutorial_book", "genecore:dna_sample_tube"))));
        list.add(chapter("sampling", "genecore:sampler", 20, List.of(
                page("sampling_1", "genecore:sampler", "genecore:luminous_chicken_sample", "genecore:dna_sample_tube"),
                page("sampling_2", "genecore:dna_sample_tube", "genecore:rna_sample_tube", "genecore:protein_sample_tube"))));
        list.add(chapter("detection", "genecore:gene_scanner", 30, List.of(
                page("detection_1", "genecore:portable_scanner", "genecore:gene_scanner", "genecore:dna_sample_tube"),
                page("detection_2", "genecore:electrophoresis_unit", "genecore:dna_sample_tube"))));
        list.add(chapter("editing", "genecore:pcr_cycler", 40, List.of(
                page("editing_1", "genecore:pcr_cycler", "genecore:dna_sample_tube"),
                page("editing_2", "genecore:pcr_cycler", "genecore:dna_sample_tube"))));
        list.add(chapter("central_dogma", "genecore:dna_transcriber", 50, List.of(
                page("central_dogma_1", "genecore:dna_transcriber", "genecore:rna_sample_tube"),
                page("central_dogma_2", "genecore:protein_synthesizer", "genecore:protein_sample_tube"))));
        list.add(chapter("embryos", "genecore:cell_culture_chamber", 60, List.of(
                page("embryos_1", "genecore:cell_culture_chamber", "genecore:frost_crystal_sheep_sample", "genecore:embryo"),
                page("embryos_2", "genecore:embryo_culture_chamber", "genecore:cultured_embryo"))));
        list.add(chapter("mutation_breeding", "genecore:mutation_catalyst", 70, List.of(
                page("mutation_breeding_1", "genecore:mutagen_chamber", "genecore:mutation_sample", "genecore:mutation_catalyst"),
                page("mutation_breeding_2", "genecore:mating_chamber", "genecore:embryo_capsule"))));
        list.add(chapter("bioindustry", "genecore:bio_production_chamber", 80, List.of(
                page("bioindustry_1", "genecore:bio_production_chamber", "genecore:bio_generator", "genecore:automation_controller"),
                page("bioindustry_2", "genecore:automation_controller", "genecore:routing_chip", "genecore:bio_container", "genecore:totipotent_cell"))));
        list.add(chapter("addons", "genecore:tutorial_book", 90, List.of(
                page("addons_1", "genecore:tutorial_book"),
                page("addons_2", "genecore:tutorial_book"))));
        return List.copyOf(list);
    }

    private static GuideChapterSpec chapter(String id, String icon, int order, List<GuidePageSpec> pages) {
        return new GuideChapterSpec("genecore:" + id, "guide.genecore.chapter." + id + ".title", icon, order,
                List.of(), pages);
    }

    private static GuidePageSpec page(String id, String... icons) {
        return new GuidePageSpec("genecore:" + id, "guide.genecore.page." + id + ".title",
                "guide.genecore.page." + id + ".body", List.of(icons));
    }

    /** Core chapters plus registered addon chapters, de-duplicated by id, sorted by order then id. */
    public static List<GuideChapterSpec> chapters() {
        LinkedHashMap<String, GuideChapterSpec> merged = new LinkedHashMap<>();
        for (GuideChapterSpec chapter : CORE) {
            merged.put(chapter.id(), chapter);
        }
        try {
            ExtensionRegistries registries = ExtensionPlatform.getInstance().registries();
            for (Map.Entry<String, Sourced<GuideChapterSpec>> entry : registries.guideChapters().entrySet()) {
                merged.putIfAbsent(entry.getKey(), entry.getValue().value());
            }
        } catch (RuntimeException | LinkageError ignored) {
            // Unit tests and very early client calls may run before the extension platform is ready.
        }
        ArrayList<GuideChapterSpec> result = new ArrayList<>(merged.values());
        result.sort(Comparator.comparingInt(GuideChapterSpec::order).thenComparing(GuideChapterSpec::id));
        return List.copyOf(result);
    }

    public static List<GuideChapterSpec> coreChapters() {
        return CORE;
    }

    public static GuideChapterSpec chapter(String id) {
        for (GuideChapterSpec chapter : chapters()) {
            if (chapter.id().equals(id)) {
                return chapter;
            }
        }
        return null;
    }
}

