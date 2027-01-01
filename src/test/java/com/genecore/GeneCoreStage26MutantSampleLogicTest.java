package com.genecore;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.genecore.genecore.Gene;
import com.genecore.genecore.GeneCatalog;
import com.genecore.genecore.MutantVariant;
import com.genecore.genecore.SampleExtractionLogic;
import com.genecore.genecore.SampleGeneProfile;

/**
 * Stage 26 pure-Java checks: sampled tissues capture both the species' natural genes and all
 * extra profile genes (mutations / edits / inherited foreign genes), and the gene extractor turns
 * acquired non-natural genes into guaranteed crude extracts without altering baseline natural
 * sample behavior. No Minecraft classes are loaded.
 */
public final class GeneCoreStage26MutantSampleLogicTest {
    private static int checks = 0;
    private static final Path ROOT = locateRoot();

    public static void main(String[] args) {
        GeneCatalog.all();
        sampleCaptureChecks();
        extractionLogicChecks();
        wiringChecks();
        System.out.println("Stage 26 Mutant Sample Logic: " + checks + " checks passed");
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
            throw new AssertionError("Stage 26 check failed: " + message);
        }
    }

    private static void eq(Object expected, Object actual, String message) {
        checks++;
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError("Stage 26 check failed: " + message
                    + " (expected " + expected + ", got " + actual + ")");
        }
    }

    private static List<String> naturalIds(String species) {
        List<String> ids = new ArrayList<>();
        for (Gene gene : GeneCatalog.naturalGenesOf(species)) {
            ids.add(gene.id());
        }
        return ids;
    }

    private static void sampleCaptureChecks() {
        List<String> chickenNatural = naturalIds(GeneCatalog.SPECIES_CHICKEN);
        check(chickenNatural.contains(GeneCatalog.CHICKEN_FEATHER), "chicken natural catalog has feather");
        check(chickenNatural.contains(GeneCatalog.CHICKEN_LAY_EGG), "chicken natural catalog has lay egg");

        // A normal wild animal keeps exactly the natural fallback list.
        eq(List.copyOf(chickenNatural), SampleGeneProfile.capture(GeneCatalog.SPECIES_CHICKEN, List.of()),
                "sample with empty profile stores species natural genes");
        eq(List.copyOf(chickenNatural), SampleGeneProfile.capture(GeneCatalog.SPECIES_CHICKEN, null),
                "sample with null profile stores species natural genes");

        // A mutant animal keeps natural genes plus the newly acquired mutation gene.
        List<String> luminous = SampleGeneProfile.capture(GeneCatalog.SPECIES_CHICKEN,
                List.of(GeneCatalog.LUMINOUS));
        eq(chickenNatural.size() + 1, luminous.size(), "luminous chicken sample gains one extra gene");
        check(luminous.containsAll(chickenNatural), "luminous chicken sample still keeps natural genes");
        check(luminous.contains(GeneCatalog.LUMINOUS), "luminous chicken sample includes luminous");
        eq(GeneCatalog.LUMINOUS, luminous.get(luminous.size() - 1), "extra profile genes append after natural genes");

        // Every natural mutant variant's trigger genes are captured alongside its host's natural genes.
        for (MutantVariant variant : MutantVariant.values()) {
            List<String> captured = SampleGeneProfile.capture(variant.species(), variant.triggerGenes());
            for (String natural : naturalIds(variant.species())) {
                check(captured.contains(natural), variant.id() + " sample keeps natural gene " + natural);
            }
            for (String trigger : variant.triggerGenes()) {
                check(captured.contains(trigger), variant.id() + " sample includes trigger gene " + trigger);
            }
        }

        List<String> thornCow = SampleGeneProfile.capture(GeneCatalog.SPECIES_COW,
                List.of(GeneCatalog.THORN_ARMOR));
        check(thornCow.contains(GeneCatalog.THORN_ARMOR), "thorn cow sample includes thorn_armor");
        check(thornCow.contains(GeneCatalog.COW_MILK) && thornCow.contains(GeneCatalog.COW_HIDE)
                && thornCow.contains(GeneCatalog.RUMINANT_STOMACH),
                "thorn cow sample keeps all natural cow genes");

        List<String> frostSheep = SampleGeneProfile.capture(GeneCatalog.SPECIES_SHEEP,
                List.of(GeneCatalog.FROST_ADAPTATION));
        check(frostSheep.contains(GeneCatalog.FROST_ADAPTATION), "frost sheep sample includes frost_adaptation");
        check(frostSheep.containsAll(naturalIds(GeneCatalog.SPECIES_SHEEP)),
                "frost sheep sample keeps natural sheep genes");

        // Deduplication, normalization and unknown-id rejection.
        List<String> dedup = SampleGeneProfile.capture(GeneCatalog.SPECIES_CHICKEN,
                List.of(GeneCatalog.LUMINOUS, GeneCatalog.LUMINOUS, "unknown:gene", ""));
        eq(chickenNatural.size() + 1, dedup.size(), "capture deduplicates profile genes and drops unknown ids");

        // Original-species samples also capture their natural genes plus an added mutation gene.
        List<String> ramNatural = naturalIds(GeneCatalog.SPECIES_FROSTHORN_RAM);
        check(!ramNatural.isEmpty(), "frosthorn ram has natural genes");
        List<String> mutatedRam = SampleGeneProfile.capture(GeneCatalog.SPECIES_FROSTHORN_RAM,
                List.of(GeneCatalog.GIANT));
        check(mutatedRam.containsAll(ramNatural) && mutatedRam.contains(GeneCatalog.GIANT),
                "original species sample merges natural and extra genes");
    }

    private static void extractionLogicChecks() {
        List<String> chickenNatural = naturalIds(GeneCatalog.SPECIES_CHICKEN);
        List<String> chickenBase = List.of(GeneCatalog.CHICKEN_FEATHER, GeneCatalog.GLOW);

        eq(List.of(GeneCatalog.LUMINOUS), SampleExtractionLogic.extraGeneIds(
                        GeneCatalog.SPECIES_CHICKEN,
                        append(chickenNatural, GeneCatalog.LUMINOUS), chickenBase),
                "luminous chicken sample adds luminous extract beyond baseline recipe");
        eq(Set.of(GeneCatalog.LUMINOUS), SampleExtractionLogic.guaranteedGeneIds(
                        GeneCatalog.SPECIES_CHICKEN,
                        append(chickenNatural, GeneCatalog.LUMINOUS)),
                "luminous is an acquired guaranteed gene");

        eq(List.of(), SampleExtractionLogic.extraGeneIds(
                        GeneCatalog.SPECIES_CHICKEN, chickenNatural, chickenBase),
                "normal chicken sample keeps baseline recipe outputs unchanged");
        eq(Set.of(), SampleExtractionLogic.guaranteedGeneIds(
                        GeneCatalog.SPECIES_CHICKEN, chickenNatural),
                "normal chicken sample has no guaranteed bonus genes");

        // If the creature actually carries a baseline bonus gene, it is guaranteed and not duplicated.
        List<String> glowChicken = append(append(chickenNatural, GeneCatalog.GLOW), GeneCatalog.LUMINOUS);
        eq(List.of(GeneCatalog.LUMINOUS), SampleExtractionLogic.extraGeneIds(
                        GeneCatalog.SPECIES_CHICKEN, glowChicken, chickenBase),
                "baseline gene carried by the sample is not emitted twice");
        check(SampleExtractionLogic.guaranteedGeneIds(GeneCatalog.SPECIES_CHICKEN, glowChicken)
                        .containsAll(Set.of(GeneCatalog.GLOW, GeneCatalog.LUMINOUS)),
                "carried baseline bonus gene and new mutation are guaranteed");

        List<String> cowNatural = naturalIds(GeneCatalog.SPECIES_COW);
        List<String> cowBase = List.of(GeneCatalog.COW_MILK, GeneCatalog.COW_HIDE, GeneCatalog.ARMOR);
        List<String> thornCow = append(cowNatural, GeneCatalog.THORN_ARMOR);
        eq(List.of(GeneCatalog.THORN_ARMOR), SampleExtractionLogic.extraGeneIds(
                        GeneCatalog.SPECIES_COW, thornCow, cowBase),
                "thorn cow sample adds thorn_armor extract");
        eq(List.of(), SampleExtractionLogic.extraGeneIds(
                        GeneCatalog.SPECIES_COW, cowNatural, cowBase),
                "normal cow sample adds no extra extract");

        // A carried baseline cow bonus (armor) becomes guaranteed too.
        List<String> armorCow = append(cowNatural, GeneCatalog.ARMOR);
        eq(List.of(), SampleExtractionLogic.extraGeneIds(GeneCatalog.SPECIES_COW, armorCow, cowBase),
                "carried armor is not duplicated when baseline lists it");
        check(SampleExtractionLogic.guaranteedGeneIds(GeneCatalog.SPECIES_COW, armorCow)
                        .contains(GeneCatalog.ARMOR),
                "carried armor is guaranteed");

        // Inherited foreign/edited genes on a bovine also become extractable.
        List<String> giantCow = append(cowNatural, GeneCatalog.GIANT);
        eq(List.of(GeneCatalog.GIANT), SampleExtractionLogic.extraGeneIds(
                        GeneCatalog.SPECIES_COW, giantCow, cowBase),
                "inherited giant gene is extracted from a cow sample");

        // Unknown ids never create outputs.
        eq(List.of(), SampleExtractionLogic.extraGeneIds(GeneCatalog.SPECIES_CHICKEN,
                        List.of("not_a_gene", "genecore:nope"), chickenBase),
                "unknown stored genes are ignored by extraction");
        check(SampleExtractionLogic.guaranteedGeneIds(GeneCatalog.SPECIES_CHICKEN,
                        List.of("not_a_gene")).isEmpty(),
                "unknown stored genes are ignored by guarantee rules");
    }

    private static void wiringChecks() {
        String sampler = read("src/main/java/com/genecore/items/SamplerItem.java");
        check(sampler.contains("SampleGeneProfile.capture(species"), "sampler uses SampleGeneProfile.capture");
        check(sampler.contains("profile.allGeneIds()"), "sampler reads every gene carried by the target profile");
        check(sampler.contains("GeneCoreStacks.sampleOf(species, capturedGenes)"),
                "sampler writes captured genes into the sample stack");
        check(sampler.contains("public static final float SAMPLING_DAMAGE = 2.0F"),
                "sampler declares 2 damage (one heart) for tissue collection");
        check(sampler.contains("target.hurt(target.damageSources().generic(), SAMPLING_DAMAGE)"),
                "successful sampling deals 2 damage to the sampled creature");
        check(sampler.indexOf("target.hurt(") > sampler.indexOf("if (result.isEmpty())")
                        && sampler.indexOf("target.hurt(") > sampler.indexOf("player.getInventory().add(result)"),
                "sampling damage is applied only after a supported creature yields a sample");

        String stacks = read("src/main/java/com/genecore/items/GeneCoreStacks.java");
        check(stacks.contains("sampleOf(String species, List<String> capturedGenes)"),
                "GeneCoreStacks exposes captured-gene sample factory");
        check(stacks.contains("ModDataComponents.GENES.get(), List.copyOf(capturedGenes)"),
                "sample factory stores genecore:genes component");

        String sampleItem = read("src/main/java/com/genecore/items/SampleItem.java");
        check(sampleItem.contains("MUTATION_SOURCE.get()) != null")
                && sampleItem.contains("MUTATION_GENE.get()) != null"),
                "edited-sample label only shows for real mutation metadata, not ordinary captured genes");
        check(!sampleItem.contains("if (stack.get(com.genecore.registry.ModDataComponents.GENES.get()) != null)"),
                "captured genes alone no longer mark a sample as edited");

        String extractor = read("src/main/java/com/genecore/machine/GeneExtractorBlockEntity.java");
        check(extractor.contains("effectiveOutputs(ItemStack input, GeneExtractionRecipe base)"),
                "extractor computes effective outputs per input stack");
        check(extractor.contains("SampleExtractionLogic.extraGeneIds(species, storedGenes, baseGenes)"),
                "extractor adds acquired sample genes as outputs");
        check(extractor.contains("SampleExtractionLogic.guaranteedGeneIds(species, storedGenes)"),
                "extractor guarantees carried acquired genes");
        check(extractor.contains("ItemStack inputSnapshot = this.inventory.getStackInSlot(0).copy()"),
                "extractor snapshots sample genes before consuming the input");
        check(extractor.contains("new GeneExtractionRecipe.Output(stack, 1.0F)"),
                "newly added mutation extract is emitted with 100% chance");
        check(extractor.indexOf("for (String geneId : extraGenes)") < extractor.indexOf("for (GeneExtractionRecipe.Output output : normalizedBase)"),
                "extra acquired-gene outputs are placed before baseline outputs");
    }

    private static List<String> append(List<String> values, String extra) {
        List<String> out = new ArrayList<>(values);
        out.add(extra);
        return out;
    }

    private static String read(String relative) {
        try {
            return Files.readString(ROOT.resolve(relative), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new AssertionError("Cannot read " + relative, e);
        }
    }
}
