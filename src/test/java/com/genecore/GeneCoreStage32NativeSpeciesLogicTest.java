package com.genecore;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import com.genecore.genecore.Gene;
import com.genecore.genecore.GeneCatalog;
import com.genecore.genecore.MutantVariant;
import com.genecore.genecore.MutantVariantEngine;
import com.genecore.genecore.SampleExtractionLogic;
import com.genecore.genecore.SampleGeneProfile;

/**
 * Stage 32 pure-Java checks: the three original natural mutant species (luminous chicken, thorn
 * cow, frost crystal sheep) are real native GeneCore entities with inherited vanilla AI, dedicated
 * samples/recipes/lang entries and vanilla-template spawn eggs, without regressing legacy vanilla
 * host classification.
 */
public final class GeneCoreStage32NativeSpeciesLogicTest {
    private static int checks = 0;
    private static final Path ROOT = locateRoot();

    public static void main(String[] args) {
        entityChecks();
        itemAndTabChecks();
        resourceChecks();
        genecoreDataChecks();
        classificationAndSamplingChecks();
        engineWiringChecks();
        System.out.println("Stage 32 Native Species Logic: " + checks + " checks passed");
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
            throw new AssertionError("Stage 32 check failed: " + message);
        }
    }

    private static void eq(Object expected, Object actual, String message) {
        checks++;
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError("Stage 32 check failed: " + message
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

    private static JsonObject json(String relative) {
        return JsonParser.parseString(read(relative)).getAsJsonObject();
    }

    private static void entityChecks() {
        String entities = read("src/main/java/com/genecore/registry/ModEntities.java");
        for (String id : List.of("LUMINOUS_CHICKEN", "THORN_COW", "FROST_CRYSTAL_SHEEP")) {
            check(entities.contains("EntityType<" + classOf(id) + ">> " + id), "dedicated EntityType registered: " + id);
        }
        check(entities.contains("register(\"luminous_chicken\", 0.4F, 0.7F")
                        && entities.contains("register(\"thorn_cow\", 0.9F, 1.4F")
                        && entities.contains("register(\"frost_crystal_sheep\", 0.9F, 1.3F"),
                "native species register with vanilla-like entity dimensions");
        check(entities.contains("Chicken.createAttributes()") && entities.contains("Cow.createAttributes()")
                        && entities.contains("Sheep.createAttributes()"),
                "all species inherit vanilla base attributes");
        check(entities.contains(".add(Attributes.MAX_HEALTH, 6.0)") && entities.contains(".add(Attributes.MAX_HEALTH, 16.0)")
                        && entities.contains(".add(Attributes.MAX_HEALTH, 12.0)"),
                "native species have distinct health stats");
        check(entities.contains("ThornCowEntity") && entities.contains(".add(Attributes.ARMOR, 4.0)")
                        && entities.contains("FrostCrystalSheepEntity") && entities.contains(".add(Attributes.ARMOR, 2.0)"),
                "thorn cow and frost crystal sheep keep their own armor traits");

        String chicken = read("src/main/java/com/genecore/entities/LuminousChickenEntity.java");
        String cow = read("src/main/java/com/genecore/entities/ThornCowEntity.java");
        String sheep = read("src/main/java/com/genecore/entities/FrostCrystalSheepEntity.java");
        check(chicken.contains("class LuminousChickenEntity extends Chicken"), "luminous chicken extends vanilla Chicken");
        check(cow.contains("class ThornCowEntity extends Cow"), "thorn cow extends vanilla Cow");
        check(sheep.contains("class FrostCrystalSheepEntity extends Sheep"), "frost crystal sheep extends vanilla Sheep");
        check(chicken.contains("ModEntities.LUMINOUS_CHICKEN.get().create(level)") && chicken.contains("baby.setBaby(true)"),
                "luminous chicken breeds its own species");
        check(cow.contains("ModEntities.THORN_COW.get().create(level)") && cow.contains("baby.setBaby(true)"),
                "thorn cow breeds its own species");
        check(sheep.contains("ModEntities.FROST_CRYSTAL_SHEEP.get().create(level)") && sheep.contains("baby.setBaby(true)"),
                "frost crystal sheep breeds its own species");
        check(!chicken.contains("registerGoals") && !cow.contains("registerGoals") && !sheep.contains("registerGoals"),
                "native species reuse inherited vanilla AI instead of hand-written goals");

        String original = read("src/main/java/com/genecore/entities/OriginalSpeciesData.java");
        check(original.contains("instanceof LuminousChickenEntity") && original.contains("SPECIES_LUMINOUS_CHICKEN")
                        && original.contains("instanceof ThornCowEntity") && original.contains("SPECIES_THORN_COW")
                        && original.contains("instanceof FrostCrystalSheepEntity") && original.contains("SPECIES_FROST_CRYSTAL_SHEEP"),
                "join/tick wiring seeds natural genes for the three native species");
    }

    private static void itemAndTabChecks() {
        String items = read("src/main/java/com/genecore/registry/ModItems.java");
        for (String id : List.of("LUMINOUS_CHICKEN", "THORN_COW", "FROST_CRYSTAL_SHEEP")) {
            check(items.contains("DeferredItem<DeferredSpawnEggItem> " + id + "_SPAWN_EGG")
                            && items.contains("new DeferredSpawnEggItem(() -> ModEntities." + id + ".get()"),
                    "spawn egg uses vanilla-template DeferredSpawnEggItem for " + id);
            check(items.contains(id + "_SAMPLE = ITEMS.register(\"" + id.toLowerCase() + "_sample\""),
                    "dedicated sample item registered for " + id);
            check(items.contains("case GeneCatalog.SPECIES_" + id + " -> " + id + "_SAMPLE.get();"),
                    "sample lookup handles " + id);
        }
        check(!items.contains("new MutantCreatureEggItem(\n                    new Item.Properties().stacksTo(16)"),
                "fixed spawn eggs no longer use the legacy custom mutant egg item");
        String tab = read("src/main/java/com/genecore/registry/ModCreativeTab.java");
        check(tab.contains("ModItems.LUMINOUS_CHICKEN_SAMPLE.get()") && tab.contains("ModItems.THORN_COW_SAMPLE.get()")
                        && tab.contains("ModItems.FROST_CRYSTAL_SHEEP_SAMPLE.get()"),
                "creative tab exposes the three dedicated samples");
        check(tab.contains("ModItems.LUMINOUS_CHICKEN_SPAWN_EGG.get()") && tab.contains("ModItems.THORN_COW_SPAWN_EGG.get()")
                        && tab.contains("ModItems.FROST_CRYSTAL_SHEEP_SPAWN_EGG.get()"),
                "creative tab keeps all three spawn eggs");
    }

    private static void resourceChecks() {
        for (String id : List.of("luminous_chicken", "thorn_cow", "frost_crystal_sheep")) {
            JsonObject eggModel = json("src/main/resources/assets/genecore/models/item/" + id + "_spawn_egg.json");
            eq("minecraft:item/template_spawn_egg", eggModel.get("parent").getAsString(),
                    id + " spawn egg uses vanilla template_spawn_egg model");
            check(!exists("src/main/resources/assets/genecore/textures/item/" + id + "_spawn_egg.png"),
                    "obsolete custom spawn egg texture removed: " + id);

            JsonObject sampleModel = json("src/main/resources/assets/genecore/models/item/" + id + "_sample.json");
            eq("minecraft:item/generated", sampleModel.get("parent").getAsString(), id + " sample uses generated item model");
            eq("genecore:item/" + id + "_sample",
                    sampleModel.getAsJsonObject("textures").get("layer0").getAsString(), id + " sample texture bound");
            check(isPng16(readBytes("src/main/resources/assets/genecore/textures/item/" + id + "_sample.png")),
                    id + " sample texture exists as 16x16 PNG");
        }

        for (String id : List.of("luminous_chicken", "thorn_cow", "frost_crystal_sheep")) {
            String recipeRel = "src/main/resources/data/genecore/recipe/gene_extraction_" + id + "_sample.json";
            JsonObject recipe = json(recipeRel);
            eq("genecore:gene_extraction", recipe.get("type").getAsString(), id + " extraction recipe type");
            eq("genecore:" + id + "_sample", recipe.getAsJsonObject("input").get("item").getAsString(),
                    id + " extraction uses dedicated sample input");
            JsonArray outputs = recipe.getAsJsonArray("outputs");
            eq(1, outputs.size(), id + " extraction has one guaranteed signature output");
            JsonObject extract = outputs.get(0).getAsJsonObject().getAsJsonObject("stack")
                    .getAsJsonObject("components").getAsJsonObject("genecore:extract_data");
            String expectedGene = id.equals("luminous_chicken") ? "luminous"
                    : id.equals("thorn_cow") ? "thorn_armor" : "frost_adaptation";
            eq(expectedGene, extract.get("gene").getAsString(), id + " extraction outputs natural signature gene");
            eq("genecore:" + id, extract.get("source_species").getAsString(), id + " extraction provenance is native species");
            eq(1.0, outputs.get(0).getAsJsonObject().get("chance").getAsDouble(), id + " extraction output guaranteed");
        }

        JsonObject zh = json("src/main/resources/assets/genecore/lang/zh_cn.json");
        JsonObject en = json("src/main/resources/assets/genecore/lang/en_us.json");
        for (String id : List.of("luminous_chicken", "thorn_cow", "frost_crystal_sheep")) {
            for (String prefix : List.of("entity.genecore.", "species.genecore.", "item.genecore.")) {
                String suffix = prefix.equals("item.genecore.") ? "_sample" : "";
                String key = prefix + id + suffix;
                check(zh.has(key) && en.has(key), "lang key present in both languages: " + key);
            }
        }
        check(!zh.has("tooltip.genecore.mutant_creature_egg.fixed")
                        && !en.has("tooltip.genecore.mutant_creature_egg.fixed"),
                "obsolete fixed mutant egg tooltip key removed");
        check(zh.has("species.genecore.luminous_chicken") && zh.has("species.genecore.thorn_cow")
                        && zh.has("species.genecore.frost_crystal_sheep"),
                "gene provenance keys resolve to native species names");
    }

    private static void genecoreDataChecks() {
        eq(GeneCatalog.SPECIES_LUMINOUS_CHICKEN, GeneCatalog.get(GeneCatalog.LUMINOUS).sourceSpecies(),
                "luminous is the natural signature gene of the luminous chicken species");
        eq(GeneCatalog.SPECIES_THORN_COW, GeneCatalog.get(GeneCatalog.THORN_ARMOR).sourceSpecies(),
                "thorn_armor is the natural signature gene of the thorn cow species");
        eq(GeneCatalog.SPECIES_FROST_CRYSTAL_SHEEP, GeneCatalog.get(GeneCatalog.FROST_ADAPTATION).sourceSpecies(),
                "frost_adaptation is the natural signature gene of the frost crystal sheep species");

        eq(List.of(GeneCatalog.LUMINOUS), naturalIds(GeneCatalog.SPECIES_LUMINOUS_CHICKEN),
                "luminous chicken natural genome is its signature gene");
        eq(List.of(GeneCatalog.THORN_ARMOR), naturalIds(GeneCatalog.SPECIES_THORN_COW),
                "thorn cow natural genome is its signature gene");
        eq(List.of(GeneCatalog.FROST_ADAPTATION), naturalIds(GeneCatalog.SPECIES_FROST_CRYSTAL_SHEEP),
                "frost crystal sheep natural genome is its signature gene");
        List<String> engineered = naturalIds(GeneCatalog.SPECIES_ENGINEERED);
        check(!engineered.contains(GeneCatalog.LUMINOUS) && !engineered.contains(GeneCatalog.THORN_ARMOR)
                        && !engineered.contains(GeneCatalog.FROST_ADAPTATION),
                "signature genes are no longer attributed to the generic engineered pseudo-species");
        check(engineered.containsAll(List.of(GeneCatalog.CRYSTAL, GeneCatalog.ARMOR, GeneCatalog.GIANT,
                        GeneCatalog.GLOW, GeneCatalog.SWIFT, GeneCatalog.SPIKE)),
                "core engineered genes remain under the engineered pseudo-species");

        check(GeneCatalog.ORIGINAL_SPECIES.containsAll(List.of(GeneCatalog.SPECIES_LUMINOUS_CHICKEN,
                        GeneCatalog.SPECIES_THORN_COW, GeneCatalog.SPECIES_FROST_CRYSTAL_SHEEP)),
                "original species list includes all three native mutant species");
        check(GeneCatalog.ALL_SPECIES.containsAll(GeneCatalog.ORIGINAL_SPECIES),
                "all-species list includes every native species");
        eq(12, GeneCatalog.ALL_SPECIES.size(), "all-species list holds five vanilla + seven native species");

        // Compatibility lists must admit the new native species where their vanilla counterparts are allowed.
        for (String geneId : List.of(GeneCatalog.CRYSTAL, GeneCatalog.ARMOR, GeneCatalog.GIANT,
                GeneCatalog.GLOW, GeneCatalog.SPIKE)) {
            Gene gene = GeneCatalog.get(geneId);
            for (String sp : List.of(GeneCatalog.SPECIES_LUMINOUS_CHICKEN, GeneCatalog.SPECIES_THORN_COW,
                    GeneCatalog.SPECIES_FROST_CRYSTAL_SHEEP)) {
                check(gene.isCompatibleWith(sp), geneId + " remains compatible with native species " + sp);
            }
        }
        Gene wool = GeneCatalog.get(GeneCatalog.SHEEP_WOOL);
        check(wool.isCompatibleWith(GeneCatalog.SPECIES_FROST_CRYSTAL_SHEEP) && wool.isCompatibleWith(GeneCatalog.SPECIES_THORN_COW),
                "ruminant native species accept sheep_wool");
        check(!wool.isCompatibleWith(GeneCatalog.SPECIES_LUMINOUS_CHICKEN),
                "luminous chicken stays incompatible with sheep_wool");
        check(GeneCatalog.get(GeneCatalog.RUMINANT_STOMACH).isCompatibleWith(GeneCatalog.SPECIES_THORN_COW)
                        && GeneCatalog.get(GeneCatalog.RUMINANT_STOMACH).isCompatibleWith(GeneCatalog.SPECIES_FROST_CRYSTAL_SHEEP),
                "ruminant stomach compatible with new bovine/ovine species");
    }

    private static void classificationAndSamplingChecks() {
        for (MutantVariant variant : MutantVariant.values()) {
            eq(variant, MutantVariantEngine.variantFor(variant.species(), List.of()),
                    "native entity species maps to its variant without requiring gene scans: " + variant.id());
            eq(variant, MutantVariantEngine.variantForGenotype(variant.species(), List.of()),
                    "genotype helper recognizes native species: " + variant.id());
            List<String> captured = SampleGeneProfile.capture(variant.species(), List.of());
            check(captured.contains(variant.primaryTriggerGene()),
                    "sampling native species captures its natural signature gene: " + variant.id());
        }
        for (MutantVariant variant : MutantVariant.values()) {
            List<String> base = List.of(variant.primaryTriggerGene());
            List<String> extra = new ArrayList<>(base);
            extra.add(GeneCatalog.GLOW);
            eq(List.of(GeneCatalog.GLOW),
                    SampleExtractionLogic.extraGeneIds(variant.species(), extra, base),
                    "native species sample keeps baseline signature and extracts acquired genes: " + variant.id());
            eq(List.of(),
                    SampleExtractionLogic.extraGeneIds(variant.species(), base, base),
                    "native species baseline sample has no duplicate extra output: " + variant.id());
        }

        // Legacy vanilla hosts with trigger genes still classify for existing saves.
        eq(MutantVariant.LUMINOUS_CHICKEN, MutantVariantEngine.variantFor(GeneCatalog.SPECIES_CHICKEN,
                List.of(GeneCatalog.LUMINOUS)), "legacy vanilla chicken classification preserved");
        eq(MutantVariant.THORN_COW, MutantVariantEngine.variantFor(GeneCatalog.SPECIES_COW,
                List.of(GeneCatalog.THORN_ARMOR)), "legacy vanilla cow classification preserved");
        eq(MutantVariant.FROST_CRYSTAL_SHEEP, MutantVariantEngine.variantFor(GeneCatalog.SPECIES_SHEEP,
                List.of(GeneCatalog.FROST_ADAPTATION)), "legacy vanilla sheep classification preserved");
        eq(null, MutantVariantEngine.variantFor(GeneCatalog.SPECIES_CHICKEN, List.of()),
                "unmodified vanilla chicken is not a variant");
    }

    private static void engineWiringChecks() {
        String mutantEgg = read("src/main/java/com/genecore/items/MutantCreatureEggItem.java");
        check(mutantEgg.contains("ModEntities.LUMINOUS_CHICKEN.get()") && mutantEgg.contains("ModEntities.THORN_COW.get()")
                        && mutantEgg.contains("ModEntities.FROST_CRYSTAL_SHEEP.get()"),
                "random mutant egg spawns dedicated native species entities");
        check(!mutantEgg.contains("EntityType.CHICKEN") && !mutantEgg.contains("EntityType.COW")
                        && !mutantEgg.contains("EntityType.SHEEP") && !mutantEgg.contains("fixedVariant"),
                "random mutant egg no longer spawns vanilla animals or keeps fixed-variant state");

        String engine = read("src/main/java/com/genecore/genecore/MutantVariantEngine.java");
        check(engine.contains("instanceof LuminousChickenEntity") && engine.contains("instanceof ThornCowEntity")
                        && engine.contains("instanceof FrostCrystalSheepEntity"),
                "variant classification recognizes native entity classes");
        String effects = read("src/main/java/com/genecore/genecore/MutantVariantEffects.java");
        check(effects.contains("AbilityExecutionSystem")
                        && !effects.contains("instanceof LuminousChickenEntity")
                        && !effects.contains("instanceof FrostCrystalSheepEntity")
                        && !effects.contains("instanceof ThornCowEntity"),
                "Stage 02 variant abilities are generic through AbilityExecutionSystem (no species hardcode)");
        String client = read("src/main/java/com/genecore/client/ClientSetup.java");
        check(client.contains("ModEntities.LUMINOUS_CHICKEN.get(), MutantChickenRenderer::new")
                        && client.contains("ModEntities.THORN_COW.get(), MutantCowRenderer::new")
                        && client.contains("ModEntities.FROST_CRYSTAL_SHEEP.get(), MutantSheepRenderer::new"),
                "native species register their dedicated species renderers");
        String appearance = read("src/main/java/com/genecore/genecore/MobAppearance.java");
        check(appearance.contains("PhenotypeRuntime.of(entity, profile)") && !appearance.contains("entity instanceof Cow")
                        && !appearance.contains("entity instanceof Sheep"),
                "MobAppearance consumes resolved phenotype instead of per-species branches");
        String adapters = read("src/main/java/com/genecore/foundation/phenotype/AppearanceAdapterRegistry.java");
        check(adapters.contains("new SpeciesAppearanceAdapterSpec(\"minecraft:cow\"")
                        && adapters.contains("new SpeciesAppearanceAdapterSpec(\"minecraft:sheep\"")
                        && adapters.contains("skin.plumed_cow") && adapters.contains("skin.feathered_sheep"),
                "cow/sheep aspect palettes and derived layers live in species appearance adapters");
        String genes = read("src/main/java/com/genecore/genecore/GeneCatalog.java");
        check(genes.contains("SPECIES_LUMINOUS_CHICKEN = \"genecore:luminous_chicken\"")
                        && genes.contains("SPECIES_THORN_COW = \"genecore:thorn_cow\"")
                        && genes.contains("SPECIES_FROST_CRYSTAL_SHEEP = \"genecore:frost_crystal_sheep\""),
                "species ids use the genecore namespace");
        String geneIds = read("src/main/java/com/genecore/foundation/gene/GeneIds.java");
        check(geneIds.contains("SPECIES_LUMINOUS_CHICKEN = \"genecore:luminous_chicken\"")
                        && geneIds.contains("SPECIES_THORN_COW = \"genecore:thorn_cow\"")
                        && geneIds.contains("SPECIES_FROST_CRYSTAL_SHEEP = \"genecore:frost_crystal_sheep\""),
                "foundation gene id mirror stays in sync");
    }

    private static String classOf(String id) {
        return switch (id) {
            case "LUMINOUS_CHICKEN" -> "LuminousChickenEntity";
            case "THORN_COW" -> "ThornCowEntity";
            case "FROST_CRYSTAL_SHEEP" -> "FrostCrystalSheepEntity";
            default -> throw new IllegalArgumentException(id);
        };
    }

    private static List<String> naturalIds(String species) {
        List<String> ids = new ArrayList<>();
        for (Gene gene : GeneCatalog.naturalGenesOf(species)) {
            ids.add(gene.id());
        }
        return ids;
    }

    private static byte[] readBytes(String relative) {
        try {
            return Files.readAllBytes(ROOT.resolve(relative));
        } catch (Exception e) {
            throw new AssertionError("Cannot read bytes of " + relative, e);
        }
    }

    private static boolean isPng16(byte[] data) {
        if (data.length < 24) {
            return false;
        }
        boolean sig = (data[0] & 0xFF) == 0x89 && data[1] == 'P' && data[2] == 'N' && data[3] == 'G';
        int width = ((data[16] & 0xFF) << 24) | ((data[17] & 0xFF) << 16) | ((data[18] & 0xFF) << 8) | (data[19] & 0xFF);
        int height = ((data[20] & 0xFF) << 24) | ((data[21] & 0xFF) << 16) | ((data[22] & 0xFF) << 8) | (data[23] & 0xFF);
        return sig && width == 16 && height == 16;
    }
}
