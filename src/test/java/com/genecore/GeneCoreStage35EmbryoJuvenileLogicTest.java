package com.genecore;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Stage 35 pure-Java checks: edited embryos cannot hatch directly from the hotbar and must be
 * grown in the Embryo Growth Chamber; creatures hatched from the chamber and transgenic creature
 * eggs spawn as juveniles.
 */
public final class GeneCoreStage35EmbryoJuvenileLogicTest {
    private static int checks = 0;
    private static final Path ROOT = locateRoot();

    public static void main(String[] args) {
        noDirectHatchChecks();
        growthChamberJuvenileChecks();
        mutantEggJuvenileChecks();
        languageChecks();
        System.out.println("Stage 35 Embryo Juvenile Logic: " + checks + " checks passed");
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
        } catch (Exception e) {
            throw new AssertionError("Cannot read " + relative, e);
        }
    }

    private static JsonObject lang(String file) {
        return JsonParser.parseString(read("src/main/resources/assets/genecore/lang/" + file)).getAsJsonObject();
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Stage 35 check failed: " + message);
        }
    }

    private static void eq(Object expected, Object actual, String message) {
        checks++;
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError("Stage 35 check failed: " + message
                    + " (expected " + expected + ", got " + actual + ")");
        }
    }

    private static void noDirectHatchChecks() {
        String item = read("src/main/java/com/genecore/items/CulturedEmbryoItem.java");
        check(item.contains("public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand)"),
                "cultured embryo overrides use() to reject direct hotbar hatching");
        check(item.contains("public InteractionResult useOn(UseOnContext context)"),
                "cultured embryo overrides useOn() so right-clicking a block also cannot bypass the chamber");
        check(item.contains("message.genecore.embryo.use_chamber"),
                "direct use reports that the embryo must go into the Embryo Growth Chamber");
        check(item.contains("InteractionResultHolder.fail") && item.contains("InteractionResult.FAIL"),
                "both direct-use entry points fail instead of hatching");
        check(!item.contains("BuiltInRegistries.ENTITY_TYPE") && !item.contains("type.create(")
                        && !item.contains("addFreshEntity") && !item.contains("spawnOffsets()")
                        && !item.contains("serverLevel"),
                "cultured embryo no longer contains any direct entity spawn/hatch implementation");
        check(item.contains("public static EmbryoProfileData applyEmbryoProfile("),
                "shared profile application remains available for the Embryo Growth Chamber");
        String hybrid = read("src/main/java/com/genecore/items/HybridEmbryoItem.java");
        check(!hybrid.contains("use(Level") && !hybrid.contains("useOn(") && hybrid.contains("Embryo Growth Chamber"),
                "legacy hybrid embryo inherits the blocked direct-use path and documents chamber-only growth");
    }

    private static void growthChamberJuvenileChecks() {
        String chamber = read("src/main/java/com/genecore/machine/EmbryoCultureBlockEntity.java");
        check(chamber.contains("ageable.setBaby(true)"),
                "Embryo Growth Chamber marks hatched AgeableMob entities as babies");
        check(!chamber.contains("ageable.setAge(0)") && !chamber.contains(".setAge(0)"),
                "Embryo Growth Chamber no longer spawns adults via setAge(0)");
        check(chamber.contains("CulturedEmbryoItem.applyEmbryoProfile("),
                "Embryo Growth Chamber still applies the embryo's genes and mutation trace");
        check(chamber.contains("ModItems.CULTURED_EMBRYO") && chamber.contains("ModItems.CULTURE_MEDIUM"),
                "Embryo Growth Chamber requires an edited embryo and culture medium");
        String logic = read("src/main/java/com/genecore/genecore/EmbryoIncubationLogic.java");
        check(logic.contains("direct hotbar use is rejected"),
                "embryo incubation logic documents chamber-only hatching");
    }

    private static void mutantEggJuvenileChecks() {
        String egg = read("src/main/java/com/genecore/items/MutantCreatureEggItem.java");
        check(egg.contains("ageable.setBaby(true)"),
                "transgenic creature egg hatches juvenile creatures via setBaby(true)");
        check(!egg.contains("ageable.setAge(0)") && !egg.contains(".setAge(0)"),
                "transgenic creature egg no longer spawns adults via setAge(0)");
        check(!egg.contains("spawns one adult member") && egg.contains("hatches one juvenile member"),
                "transgenic creature egg documentation reflects juvenile hatching");
        check(egg.contains("ModEntities.LUMINOUS_CHICKEN.get()") && egg.contains("ModEntities.THORN_COW.get()")
                        && egg.contains("ModEntities.FROST_CRYSTAL_SHEEP.get()"),
                "transgenic creature egg still selects the three native mutant species");
        check(egg.contains("setBaby(true)") && egg.indexOf("setBaby(true)") < egg.indexOf("serverLevel.addFreshEntity(living)"),
                "baby flag is applied before the hatched entity is added to the world");
    }

    private static void languageChecks() {
        JsonObject zh = lang("zh_cn.json");
        JsonObject en = lang("en_us.json");
        eq(863, zh.size(), "zh language key count after chamber-only embryo hatching");
        eq(863, en.size(), "en language key count after chamber-only embryo hatching");
        check(zh.has("message.genecore.embryo.use_chamber") && en.has("message.genecore.embryo.use_chamber"),
                "chamber-only embryo message exists in both languages");
        check(zh.get("tooltip.genecore.embryo.hatch").getAsString().contains("胚胎培养仓")
                        && !zh.get("tooltip.genecore.embryo.hatch").getAsString().contains("也可右键孵化"),
                "Chinese embryo tooltip only mentions hatching in the growth chamber");
        check(en.get("tooltip.genecore.embryo.hatch").getAsString().contains("Embryo Growth Chamber")
                        && !en.get("tooltip.genecore.embryo.hatch").getAsString().contains("or use to hatch"),
                "English embryo tooltip only mentions hatching in the growth chamber");
        check(zh.get("tooltip.genecore.mutant_creature_egg").getAsString().contains("幼体")
                        && en.get("tooltip.genecore.mutant_creature_egg").getAsString().toLowerCase().contains("juvenile"),
                "transgenic creature egg tooltip states that it hatches a juvenile");
        check(zh.get("message.genecore.mutant_egg.spawned").getAsString().contains("幼体")
                        && en.get("message.genecore.mutant_egg.spawned").getAsString().toLowerCase().contains("juvenile"),
                "transgenic creature egg hatch message reports a juvenile");
    }
}
