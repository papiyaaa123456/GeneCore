package com.genecore;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.genecore.foundation.animal.AnimalData;
import com.genecore.foundation.animal.GrowthStageId;
import com.genecore.foundation.breeding.BreedingRules;
import com.genecore.foundation.breeding.BreedingStatus;
import com.genecore.foundation.breeding.MatingChamberLogic;
import com.genecore.foundation.breeding.MatingChamberState;
import com.genecore.foundation.core.ProductionCapability;
import com.genecore.foundation.expression.ExpressionResult;
import com.genecore.foundation.gene.GeneAllele;
import com.genecore.foundation.gene.Genome;
import com.genecore.foundation.mutation.MutationRandom;
import com.genecore.foundation.production.ProductionEnvironment;
import com.genecore.foundation.production.ProductionSettlement;

/**
 * Pure-Java checks for the two machine workflows requested in this iteration:
 * photosynthesis biomass production in the bio-production chamber, and same-species mating
 * in the automated mating chamber (~60 seconds, parents may carry different genes).
 */
public final class GeneCoreStage39BreedingProductionLogicTest {
    private static int checks = 0;
    private static final Path ROOT = locateRoot();

    public static void main(String[] args) {
        // Mirror mod startup: loading the catalog installs the 50 built-in definitions.
        com.genecore.genecore.GeneCatalog.all();
        photosynthesisProducesBiomass();
        matingChamberProducesOffspring();
        staticUiAndRecipeChecks();
        System.out.println("Stage 39 Breeding/Production Logic: " + checks + " checks passed");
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

    private static String read(String relative) {
        try {
            return Files.readString(ROOT.resolve(relative), StandardCharsets.UTF_8);
        } catch (Exception ex) {
            throw new AssertionError("Cannot read " + relative, ex);
        }
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Stage 39 check failed: " + message);
        }
    }

    private static void eq(Object expected, Object actual, String message) {
        checks++;
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError("Stage 39 check failed: " + message
                    + " (expected " + expected + ", got " + actual + ")");
        }
    }

    private static Genome genome(String... ids) {
        List<GeneAllele> alleles = new ArrayList<>();
        for (String id : ids) {
            alleles.add(new GeneAllele(id, true));
        }
        return new Genome(alleles);
    }

    private static void photosynthesisProducesBiomass() {
        AnimalData animal = AnimalData.of("photosynthesis_cow", "minecraft:cow",
                genome("photosynthesis"));
        ExpressionResult expression = AnimalData.deriveExpression(animal.speciesId(), animal.genome(),
                animal.growthStage(), animal.growthFactor(), animal.combinationId(), animal.expressionVersion());
        check(ProductionSettlement.isPhotosynthetic(expression), "photosynthesis gene is detected as photosynthetic");
        ProductionCapability capability = ProductionSettlement.productionCapability(expression);
        check(capability != null && "genecore:bio_mass".equals(capability.outputItemId()),
                "photosynthetic creature selects the bio mass production line");

        ProductionEnvironment waterOnly = new ProductionEnvironment(true, 0, 15.0f, 0.8f, false, 8);
        ProductionSettlement.Result anchored = ProductionSettlement.settle(animal, expression, waterOnly, 1000L);
        eq(ProductionSettlement.Status.CLOCK_ANCHORED, anchored.status(), "first settlement anchors the clock");
        AnimalData anchoredAnimal = animal.withProductionState(anchored.newState());

        ProductionSettlement.Result oneCycle = ProductionSettlement.settle(anchoredAnimal, expression, waterOnly, 1400L);
        eq(ProductionSettlement.Status.SETTLED, oneCycle.status(), "photosynthesis settles one cycle after elapsed time");
        eq(1, oneCycle.cycles(), "one production cycle completed");
        eq(0, oneCycle.nutrientsConsumed(), "photosynthesis consumes no food");
        eq(1, oneCycle.waterConsumed(), "photosynthesis consumes one water unit per cycle");
        check(oneCycle.produced().size() == 1
                        && "genecore:bio_mass".equals(oneCycle.produced().get(0).itemId())
                        && oneCycle.produced().get(0).count() == 2,
                "photosynthesis produces 2 bio mass per cycle");

        ProductionEnvironment noWater = new ProductionEnvironment(true, 0, 15.0f, 0.8f, false, 0);
        eq(ProductionSettlement.Status.BLOCKED_NO_WATER,
                ProductionSettlement.settle(anchoredAnimal, expression, noWater, 1800L).status(),
                "photosynthesis still needs water");
        check(BreedingRules.CHAMBER_CYCLE_TICKS == 1200, "mating chamber cycle is about one minute");
    }

    private static void matingChamberProducesOffspring() {
        AnimalData cowA = AnimalData.of("mating_cow_a", "minecraft:cow", genome("cow_hide", "cow_milk"));
        AnimalData cowB = AnimalData.of("mating_cow_b", "minecraft:cow", genome("cow_hide", "hyper_metabolism"));
        AnimalData sheep = AnimalData.of("mating_sheep", "minecraft:sheep", genome("sheep_wool"));
        check(BreedingRules.canBreed(cowA, cowB) == BreedingStatus.READY,
                "two adults of the same species can breed even with different genes");
        check(BreedingRules.canBreed(cowA, sheep) == BreedingStatus.INCOMPATIBLE_SPECIES,
                "different species cannot breed in the mating chamber");
        check(BreedingRules.isAdult(cowA) && BreedingRules.isAdult(cowB), "test parents are adults");

        MatingChamberState wrongSpecies = MatingChamberState.EMPTY.withParents(cowA, sheep).withFood(4);
        eq(BreedingStatus.INCOMPATIBLE_SPECIES, MatingChamberLogic.evaluate(wrongSpecies),
                "cross-species pair is rejected by the chamber");
        MatingChamberLogic.TickResult wrongTick = MatingChamberLogic.tick(wrongSpecies,
                MutationRandom.ALWAYS_FAIL, () -> "never");
        check(!wrongTick.produced(), "cross-species pair never produces offspring");

        MatingChamberState noFood = MatingChamberState.EMPTY.withParents(cowA, cowB);
        eq(BreedingStatus.NO_FOOD, MatingChamberLogic.evaluate(noFood), "mating chamber requires food");
        MatingChamberLogic.TickResult noFoodTick = MatingChamberLogic.tick(noFood,
                MutationRandom.ALWAYS_FAIL, () -> "never");
        check(!noFoodTick.produced(), "no offspring without food");

        MatingChamberState state = MatingChamberState.EMPTY.withParents(cowA, cowB).withFood(4);
        eq(BreedingStatus.READY, MatingChamberLogic.evaluate(state), "same-species parents with food are ready");
        MutationRandom deterministic = new SequenceRandom(0.2D, 0.2D, 0.2D, 0.99D);
        boolean produced = false;
        MatingChamberLogic.TickResult producedResult = null;
        for (int tick = 1; tick <= BreedingRules.CHAMBER_CYCLE_TICKS; tick++) {
            MatingChamberLogic.TickResult result = MatingChamberLogic.tick(state, deterministic, () -> "offspring_1");
            state = result.state();
            if (result.produced()) {
                produced = true;
                producedResult = result;
                eq(tick, BreedingRules.CHAMBER_CYCLE_TICKS, "offspring is produced on the final cycle tick");
                break;
            }
        }
        check(produced && producedResult != null && producedResult.offspring() != null,
                "mating chamber produces offspring after about one minute");
        AnimalData child = producedResult.offspring();
        eq("minecraft:cow", child.speciesId(), "offspring keeps the same species as both parents");
        eq(GrowthStageId.JUVENILE, child.growthStage(), "offspring starts as juvenile");
        check(child.genome().hasGene("cow_hide") && child.genome().hasGene("cow_milk")
                        && child.genome().hasGene("hyper_metabolism"),
                "offspring inherits genes from both parents with different gene sets");
        eq(1, state.offspring().size(), "offspring queued for output");
        eq(1, state.cyclesCompleted(), "completed cycle counted");
        eq(3, state.foodUnits(), "one food unit consumed per cycle");
        eq(BreedingRules.COOLDOWN_TICKS > 0, true, "parents enter cooldown after breeding");
        MatingChamberLogic.OffspringTake take = MatingChamberLogic.takeOffspring(state);
        check(take != null && take.offspring().individualId().equals("offspring_1"),
                "offspring can be taken from the queue");
        check(take.state().offspring().isEmpty(), "taken offspring leaves the queue");
    }

    private static void staticUiAndRecipeChecks() {
        String bioContainer = read("src/main/java/com/genecore/items/BioContainerItem.java");
        check(!bioContainer.contains("bio_container.genes") && !bioContainer.contains("genome().size()"),
                "bio container tooltip no longer displays a gene count");
        for (String screen : List.of("BioProductionChamberScreen.java", "MatingChamberScreen.java",
                "MutagenChamberScreen.java")) {
            String source = read("src/main/java/com/genecore/client/" + screen);
            check(!source.contains("genesLine") && !source.contains("summary_genes")
                            && !source.contains("getParentAGenes") && !source.contains("getLiveGenes"),
                    screen + " does not display a gene count");
        }
        String animalSummaries = read("src/main/java/com/genecore/machine/AnimalSummaries.java");
        check(!animalSummaries.contains("genesLine") && !animalSummaries.contains("summary_genes"),
                "shared animal summary helper has no gene-count line");
        String events = read("src/main/java/com/genecore/genecore/GeneCoreEvents.java");
        check(!events.contains("breeding.inherited") && !events.contains("GeneCoreStacks.geneList"),
                "natural breeding no longer announces offspring genes in chat");
        String jei = read("src/main/java/com/genecore/compat/jei/GeneCoreJeiPlugin.java");
        String emi = read("src/main/java/com/genecore/compat/emi/GeneCoreEmiPlugin.java");
        String spectrum = read("src/main/java/com/genecore/compat/RecipeSpectrum.java");
        check(jei.contains("BIO_PRODUCTION") && jei.contains("MATING_CHAMBER")
                        && jei.contains("RecipeSpectrum.bioProduction()") && jei.contains("RecipeSpectrum.mating()"),
                "JEI registers bio-production and mating chamber recipes");
        check(jei.contains("ModBlocks.BIO_PRODUCTION_CHAMBER.get()") && jei.contains("ModBlocks.MATING_CHAMBER.get()"),
                "JEI registers both machine catalysts");
        check(jei.contains("gui.genecore.jei.photosynthesis.rule") && jei.contains("gui.genecore.jei.mating.rule"),
                "JEI renders photosynthesis and mating rule descriptions");
        check(emi.contains("BIO_PRODUCTION") && emi.contains("MATING_CHAMBER")
                        && emi.contains("RecipeSpectrum.bioProduction()") && emi.contains("RecipeSpectrum.mating()"),
                "EMI also exposes the new bio-production and mating recipes");
        check(spectrum.contains("bioProduction()") && spectrum.contains("mating()")
                        && spectrum.contains("BreedingRules.CHAMBER_CYCLE_TICKS")
                        && spectrum.contains("AnimalFeeds.foodsFor(species)"),
                "recipe spectrum builds photosynthesis and same-species mating entries");
        for (String lang : List.of("zh_cn.json", "en_us.json")) {
            String json = read("src/main/resources/assets/genecore/lang/" + lang);
            check(json.contains("gui.genecore.jei.mating.rule")
                            && json.contains("gui.genecore.jei.photosynthesis.rule"),
                    lang + " contains the new JEI rule keys");
            check(!json.contains("tooltip.genecore.bio_container.genes")
                            && !json.contains("message.genecore.breeding.inherited"),
                    lang + " removes the gene-count and breeding-gene chat keys");
        }
    }

    private static final class SequenceRandom implements MutationRandom {
        private final double[] values;
        private int index;

        private SequenceRandom(double... values) {
            this.values = values;
        }

        @Override
        public double nextDouble() {
            if (this.values.length == 0) {
                return 0.99D;
            }
            double value = this.values[Math.min(this.index, this.values.length - 1)];
            this.index++;
            return value;
        }
    }
}
