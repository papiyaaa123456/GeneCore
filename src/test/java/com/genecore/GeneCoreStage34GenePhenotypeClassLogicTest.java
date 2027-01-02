package com.genecore;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;

import com.genecore.foundation.core.GeneCategory;
import com.genecore.foundation.expression.ExpressionInput;
import com.genecore.foundation.expression.ExpressionResult;
import com.genecore.foundation.expression.ExpressionService;
import com.genecore.foundation.gene.GeneAllele;
import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.gene.GeneMetadata;
import com.genecore.foundation.gene.GenePhenotypeClass;
import com.genecore.foundation.gene.GeneRegistry;
import com.genecore.foundation.gene.Genome;
import com.genecore.genecore.Gene;
import com.genecore.genecore.GeneCatalog;

/**
 * Stage 34 pure-Java checks: three-way gene phenotype classification (appearance only / function
 * only / both), first-line tooltip labeling, and independent gating of appearance/model preview
 * versus functional expression.
 */
public final class GeneCoreStage34GenePhenotypeClassLogicTest {
    private static int checks = 0;
    private static final Path ROOT = locateRoot();

    public static void main(String[] args) {
        classificationChecks();
        syntheticPipelineChecks();
        tooltipChecks();
        appearanceGateChecks();
        functionGateChecks();
        languageChecks();
        System.out.println("Stage 34 Gene Phenotype Class Logic: " + checks + " checks passed");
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
            throw new AssertionError("Stage 34 check failed: " + message);
        }
    }

    private static void eq(Object expected, Object actual, String message) {
        checks++;
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError("Stage 34 check failed: " + message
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

    private static void classificationChecks() {
        Collection<Gene> all = GeneCatalog.all();
        int appearanceOnly = 0;
        int functionOnly = 0;
        int both = 0;
        for (Gene gene : all) {
            GenePhenotypeClass expected = GenePhenotypeClass.of(gene.metadata());
            eq(expected, gene.phenotypeClass(), "classification must derive from metadata: " + gene.id());
            check(gene.changesAppearance() == expected.changesAppearance(),
                    "changesAppearance must match class: " + gene.id());
            check(gene.changesFunction() == expected.changesFunction(),
                    "changesFunction must match class: " + gene.id());
            switch (expected) {
                case APPEARANCE_ONLY -> appearanceOnly++;
                case FUNCTION_ONLY -> functionOnly++;
                case BOTH -> both++;
            }
        }
        check(appearanceOnly + functionOnly + both == all.size(), "all genes classified");
        check(functionOnly > 0 && both > 0, "existing library contains function-only and both genes");
        check(GenePhenotypeClass.of(GeneMetadata.DEFAULT.appearance("halo")) == GenePhenotypeClass.APPEARANCE_ONLY,
                "appearance-only metadata classifies as APPEARANCE_ONLY");
        check(GenePhenotypeClass.of(GeneMetadata.DEFAULT.ability("aura")) == GenePhenotypeClass.FUNCTION_ONLY,
                "ability-only metadata classifies as FUNCTION_ONLY");
        check(GenePhenotypeClass.of(GeneMetadata.DEFAULT.appearance("halo").ability("aura")) == GenePhenotypeClass.BOTH,
                "appearance + ability metadata classifies as BOTH");
        check(GenePhenotypeClass.of(GeneMetadata.DEFAULT) == GenePhenotypeClass.FUNCTION_ONLY,
                "neutral metadata falls back to FUNCTION_ONLY without visual traits");

        for (String id : List.of(GeneCatalog.HORSE_SPEED, GeneCatalog.HORSE_JUMP, GeneCatalog.COW_MILK,
                GeneCatalog.HARDY_CONSTITUTION, GeneCatalog.HYPER_METABOLISM, GeneCatalog.CHICKEN_LAY_EGG,
                GeneCatalog.SWIFT, GeneCatalog.SHEEP_WOOL, GeneCatalog.VILLAGER_TRADE)) {
            Gene gene = GeneCatalog.get(id);
            check(gene != null && gene.phenotypeClass() == GenePhenotypeClass.FUNCTION_ONLY,
                    "known function-only gene: " + id);
            check(!gene.changesAppearance() && gene.changesFunction(), "function-only scope flags: " + id);
        }
        for (String id : List.of(GeneCatalog.CHICKEN_FEATHER, GeneCatalog.COW_HIDE, GeneCatalog.CRYSTAL,
                GeneCatalog.ARMOR, GeneCatalog.GIANT, GeneCatalog.GLOW, GeneCatalog.SPIKE,
                GeneCatalog.BIOLUMINESCENCE, GeneCatalog.TOXIC_SPINES, GeneCatalog.THORN_ARMOR,
                GeneCatalog.FROST_ADAPTATION, GeneCatalog.LUMINOUS)) {
            Gene gene = GeneCatalog.get(id);
            check(gene != null && gene.phenotypeClass() == GenePhenotypeClass.BOTH,
                    "known appearance+function gene: " + id);
            check(gene.changesAppearance() && gene.changesFunction(), "both scope flags: " + id);
        }
    }

    private static void syntheticPipelineChecks() {
        GeneDefinition halo = GeneDefinition.of("genecore_test:halo", "", GeneCategory.PHYSICAL,
                Set.of(), Set.of(), 120, 0, false, GeneMetadata.of().appearance("halo"));
        GeneDefinition aura = GeneDefinition.of("genecore_test:aura", "", GeneCategory.PHYSICAL,
                Set.of(), Set.of(), 121, 0, false, GeneMetadata.of().ability("test_aura"));
        check(halo.phenotypeClass() == GenePhenotypeClass.APPEARANCE_ONLY
                        && halo.changesAppearance() && !halo.changesFunction(),
                "synthetic appearance-only definition flags");
        check(aura.phenotypeClass() == GenePhenotypeClass.FUNCTION_ONLY
                        && !aura.changesAppearance() && aura.changesFunction(),
                "synthetic function-only definition flags");
        check(GeneRegistry.registerExternal(halo) && GeneRegistry.registerExternal(aura),
                "synthetic test genes register as external");
        try {
            Genome genome = new Genome(List.of(new GeneAllele(halo.id(), false), new GeneAllele(aura.id(), false)));
            ExpressionResult result = ExpressionService.evaluate(
                    ExpressionInput.of("minecraft:chicken", genome, "ADULT", 1.0f, "", 1));
            check(result.activeGenes().contains(halo.id()) && result.activeGenes().contains(aura.id()),
                    "both synthetic genes are active in the unified expression result");
            check(result.appearance().has("halo"), "appearance-only gene contributes its appearance trait");
            check(result.abilities().contains("test_aura"), "function-only gene contributes its ability");
            check(result.proteins().isEmpty(),
                    "appearance-only gene is skipped by the functional in-vivo translation pipeline");
            check(result.productionCapabilities().isEmpty() && result.environmentNeeds().isEmpty(),
                    "appearance-only gene contributes no functional production/environment payload");
        } finally {
            GeneRegistry.resetExtensions();
        }
        check(GeneRegistry.get("genecore_test:halo") == null && GeneRegistry.get("genecore_test:aura") == null,
                "external test genes are cleaned up");
    }

    private static void tooltipChecks() {
        String tube = read("src/main/java/com/genecore/items/SampleTubeItem.java");
        check(tube.contains("tooltip.genecore.dna.type_with_class")
                        && tube.contains("tooltip.genecore.gene.class.mixed")
                        && tube.contains("phenotypeClass()")
                        && tube.contains("scopeLabel(data)"),
                "DNA tooltip must suffix the first type line with the phenotype class");
        check(tube.indexOf("type_line") < tube.indexOf("dna.source_species"),
                "phenotype classification must appear on the first DNA tooltip line");
        String extract = read("src/main/java/com/genecore/items/BiologicalExtractItem.java");
        check(extract.contains("tooltip.genecore.extract.gene_with_class")
                        && extract.contains("phenotypeClass().labelKey()"),
                "extract tooltip must label its single candidate gene class");
    }

    private static void appearanceGateChecks() {
        String appearance = read("src/main/java/com/genecore/genecore/MobAppearance.java");
        check(appearance.contains("PhenotypeRuntime.of(entity, profile)")
                        && appearance.contains("ResolvedAppearance a = phenotype.appearance()")
                        && !appearance.contains("isAppearanceActive(GeneCatalog.")
                        && !appearance.contains("GeneCatalog."),
                "MobAppearance must consume resolved appearance instead of per-gene checks");
        for (String forbidden : List.of("HORSE_SPEED", "HORSE_JUMP", "COW_MILK",
                "HARDY_CONSTITUTION", "HYPER_METABOLISM")) {
            check(!appearance.contains(forbidden),
                    "function-only gene must not affect MobAppearance/model preview: " + forbidden);
        }
        String textures = read("src/main/java/com/genecore/client/CreatureTextures.java");
        check(textures.contains("ResolvedAppearance appearance = PhenotypeRuntime.of(entity, profile).appearance()")
                        && textures.contains("appearance.skinTexture()"),
                "creature skin selection must consume resolved appearance");
        for (String forbidden : List.of("HORSE_SPEED", "COW_MILK", "SWIFT_MANE_SHEEP", "DAIRY_CHICKEN")) {
            check(!textures.contains(forbidden),
                    "function-only gene skin override must be removed: " + forbidden);
        }
        String overlay = read("src/main/java/com/genecore/client/GeneOverlayLayer.java");
        check(overlay.contains("for (ResolvedAppearanceLayer layer : appearance.layers())")
                        && !overlay.contains("isAppearanceActive("),
                "render overlay must consume resolved appearance layers");
        check(!overlay.contains("profile.isActive("), "render overlay must not bypass classification");
        String profile = read("src/main/java/com/genecore/genecore/GeneticProfile.java");
        check(profile.contains("isAppearanceActive(String geneId)") && profile.contains("definition.changesAppearance()")
                        && profile.contains("isFunctionActive(String geneId)"),
                "profile must expose appearance/function active helpers for legacy callers");
        String preview = read("src/main/java/com/genecore/genecore/EmbryoEditorPreview.java");
        check(preview.contains("profile.updateActiveStates(evaluated.activeGenes())")
                        && preview.contains("PhenotypeResolver.resolve(input, evaluated)"),
                "embryo preview keeps expression actives and resolves the unified phenotype");
    }

    private static void functionGateChecks() {
        String service = read("src/main/java/com/genecore/foundation/expression/ExpressionService.java");
        check(service.contains("definition.changesAppearance()") && service.contains("if (!definition.changesFunction())")
                        && service.contains("functionalGeneIds"),
                "ExpressionService must split appearance traits and functional pipeline");
        check(!service.contains("transcribeGenes(activeGeneIds"),
                "in-vivo translation must use functional genes only");
        String profile = read("src/main/java/com/genecore/genecore/GeneticProfile.java");
        check(profile.contains("isFunctionActive(String geneId)") && profile.contains("definition.changesFunction()"),
                "profile must expose function-scope active helper");
        String engine = read("src/main/java/com/genecore/genecore/ExpressionEngine.java");
        check(engine.contains("PhenotypeResolver.resolve(input, result)")
                        && engine.contains("profile.setResolvedPhenotype(phenotype)")
                        && engine.contains("AttributeEffectExecutor.apply(entity, phenotype, previous)"),
                "ExpressionEngine must resolve and execute the unified phenotype");
        check(!engine.contains("profile.isActive(GeneCatalog.") && !engine.contains("profile.isFunctionActive(GeneCatalog."),
                "ExpressionEngine must not bypass the resolved phenotype with per-gene checks");
        String events = read("src/main/java/com/genecore/genecore/GeneCoreEvents.java");
        check(!events.contains("profile.isActive(") && events.contains("PhenotypeRuntime.canExecute("),
                "interaction abilities/production must use resolved phenotype abilities");
        String variants = read("src/main/java/com/genecore/genecore/MutantVariantEffects.java");
        check(!variants.contains("profile.isActive(") && variants.contains("PhenotypeRuntime.canExecute("),
                "mutant functional effects must use resolved phenotype abilities");
    }

    private static void languageChecks() {
        String zhText = read("src/main/resources/assets/genecore/lang/zh_cn.json");
        String enText = read("src/main/resources/assets/genecore/lang/en_us.json");
        for (String key : List.of("tooltip.genecore.gene.class.appearance_only",
                "tooltip.genecore.gene.class.function_only", "tooltip.genecore.gene.class.both",
                "tooltip.genecore.gene.class.mixed", "tooltip.genecore.dna.type_with_class",
                "tooltip.genecore.extract.gene_with_class")) {
            check(zhText.contains("\"" + key + "\"") && enText.contains("\"" + key + "\""),
                    "classification language key in both files: " + key);
        }
        check(zhText.contains("\"只改变外貌\"") && zhText.contains("\"只改变功能\"")
                        && zhText.contains("\"改变外观与功能\""),
                "Chinese tooltip labels match the three phenotype classes");
        check(enText.contains("Appearance only") && enText.contains("Function only")
                        && enText.contains("Appearance and function"),
                "English tooltip labels match the three phenotype classes");
    }
}
