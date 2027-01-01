package com.genecore;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.genecore.genecore.EmbryoIncubationLogic;
import com.genecore.genecore.EmbryoIncubationLogic.Outcome;
import com.genecore.genecore.EmbryoIncubationLogic.Result;
import com.genecore.genecore.GeneCatalog;

/** Pure-Java checks for Stage 5 incubation validation and spawn-offset rules (no Minecraft launch). */
public final class GeneCoreStage5LogicTest {
    private static int checks;

    private static void check(boolean ok, String label) {
        checks++;
        if (!ok) {
            throw new AssertionError("FAILED: " + label);
        }
    }

    public static void main(String[] args) {
        List<String> crystalGlow = new ArrayList<>(List.of("crystal", "glow"));
        Outcome okChicken = EmbryoIncubationLogic.validate(GeneCatalog.SPECIES_CHICKEN, true, crystalGlow);
        check(okChicken.ok(), "edited chicken with crystal+glow accepted");
        check(okChicken.species().equals(GeneCatalog.SPECIES_CHICKEN), "chicken species preserved");
        check(okChicken.genes().equals(List.of("crystal", "glow")), "genes preserved in order");
        check(EmbryoIncubationLogic.isSupportedSpecies(GeneCatalog.SPECIES_COW), "cow supported");
        check(EmbryoIncubationLogic.isSupportedSpecies(GeneCatalog.SPECIES_SHEEP), "sheep supported");
        check(EmbryoIncubationLogic.validate(GeneCatalog.SPECIES_COW, true, List.of("armor")).ok(), "cow accepted");
        check(EmbryoIncubationLogic.validate(GeneCatalog.SPECIES_SHEEP, true, List.of("swift")).ok(), "sheep accepted");
        check(EmbryoIncubationLogic.validate("genecore:crystal", true, List.of("crystal")).result() == Result.UNSUPPORTED_SPECIES,
                "invalid species string rejected");
        check(EmbryoIncubationLogic.validate(GeneCatalog.SPECIES_HORSE, true, List.of("horse_speed")).ok(),
                "horse edited sample accepted");
        check(EmbryoIncubationLogic.validate(GeneCatalog.SPECIES_VILLAGER, true, List.of("villager_trade")).ok(),
                "villager edited sample accepted");
        check(EmbryoIncubationLogic.validate(null, true, List.of("crystal")).result() == Result.UNSUPPORTED_SPECIES,
                "null species rejected");
        // Finished cultured embryos use the unified five-species hatching gate.
        for (String hatchable : List.of(GeneCatalog.SPECIES_CHICKEN, GeneCatalog.SPECIES_COW,
                GeneCatalog.SPECIES_SHEEP, GeneCatalog.SPECIES_HORSE, GeneCatalog.SPECIES_VILLAGER)) {
            check(EmbryoIncubationLogic.isHatchableSpecies(hatchable), "hatchable species: " + hatchable);
        }
        check(!EmbryoIncubationLogic.isHatchableSpecies("genecore:crystal"), "invalid hatch species rejected");
        check(!EmbryoIncubationLogic.isHatchableSpecies(null), "null hatch species rejected");
        check(EmbryoIncubationLogic.validateEmbryo(GeneCatalog.SPECIES_HORSE, List.of("horse_speed", "sheep_wool")).ok(),
                "finished horse embryo accepted by hatch gate");
        check(EmbryoIncubationLogic.validateEmbryo(GeneCatalog.SPECIES_VILLAGER, List.of("villager_trade")).ok(),
                "finished villager embryo accepted by hatch gate");
        check(EmbryoIncubationLogic.validateEmbryo(GeneCatalog.SPECIES_CHICKEN, List.of("crystal")).ok(),
                "finished chicken embryo accepted by hatch gate");
        check(EmbryoIncubationLogic.validateEmbryo(GeneCatalog.SPECIES_HORSE, List.of()).result() == Result.EMPTY_GENES,
                "horse embryo without genes rejected");
        check(EmbryoIncubationLogic.validateEmbryo("genecore:crystal", List.of("crystal")).result() == Result.UNSUPPORTED_SPECIES,
                "unknown species rejected by hatch gate");
        check(EmbryoIncubationLogic.validate(GeneCatalog.SPECIES_SHEEP, false, List.of("sheep_wool")).result() == Result.SAMPLE_NOT_EDITED,
                "natural sheep sample rejected");
        check(EmbryoIncubationLogic.validate(GeneCatalog.SPECIES_CHICKEN, false, null).result() == Result.SAMPLE_NOT_EDITED,
                "natural chicken sample rejected before genes");
        check(EmbryoIncubationLogic.validate(GeneCatalog.SPECIES_COW, true, List.of()).result() == Result.EMPTY_GENES,
                "empty gene list rejected");
        check(EmbryoIncubationLogic.validate(GeneCatalog.SPECIES_COW, true, null).result() == Result.EMPTY_GENES,
                "null gene list rejected");
        check(EmbryoIncubationLogic.validate(GeneCatalog.SPECIES_CHICKEN, true, List.of("crystal", "not_a_gene")).result() == Result.UNKNOWN_GENE,
                "unknown gene rejected");
        check(EmbryoIncubationLogic.validate(GeneCatalog.SPECIES_CHICKEN, true, List.of("crystal", " ")).result() == Result.UNKNOWN_GENE,
                "blank gene rejected");
        check(EmbryoIncubationLogic.validate(GeneCatalog.SPECIES_CHICKEN, true, java.util.Arrays.asList("crystal", null)).result() == Result.UNKNOWN_GENE,
                "null gene rejected");
        Outcome normalized = EmbryoIncubationLogic.validate(GeneCatalog.SPECIES_SHEEP, true,
                List.of("genecore:crystal", "spike"));
        check(normalized.ok(), "prefixed gene ids accepted");
        check(normalized.genes().equals(List.of("crystal", "spike")), "gene ids normalized");
        check(!okChicken.genes().contains("giant"), "unrelated gene not added");
        check(EmbryoIncubationLogic.OPTIONAL_MATERIAL_IDS.contains("genecore:embryo_capsule"), "embryo capsule accepted");
        check(EmbryoIncubationLogic.isOptionalMaterialId("genecore:culture_medium"), "culture medium accepted");
        check(!EmbryoIncubationLogic.isOptionalMaterialId("genecore:protein"), "other material rejected");
        check(!EmbryoIncubationLogic.isOptionalMaterialId(null), "null material rejected");
        check(EmbryoIncubationLogic.INCUBATION_TIME == 200, "incubation time 200 ticks");

        List<int[]> offsets = EmbryoIncubationLogic.spawnOffsets();
        check(offsets.size() == 49, "7x7 spawn offsets");
        check(offsets.get(0)[0] == 0 && offsets.get(0)[1] == 0, "center offset first");
        Set<String> seen = new HashSet<>();
        int previousDist = -1;
        boolean sorted = true;
        boolean inRange = true;
        for (int[] o : offsets) {
            seen.add(o[0] + "," + o[1]);
            int d = o[0] * o[0] + o[1] * o[1];
            if (d < previousDist) {
                sorted = false;
            }
            previousDist = d;
            if (Math.abs(o[0]) > 3 || Math.abs(o[1]) > 3) {
                inRange = false;
            }
        }
        check(seen.size() == 49, "spawn offsets unique");
        check(sorted, "spawn offsets nearest-first");
        check(inRange, "spawn offsets within radius 3");
        check(seen.contains("-1,0") && seen.contains("1,0") && seen.contains("0,-1") && seen.contains("0,1"),
                "adjacent four offsets present");
        System.out.println("STAGE5_LOGIC_TESTS PASSED: " + checks + " checks");
    }
}