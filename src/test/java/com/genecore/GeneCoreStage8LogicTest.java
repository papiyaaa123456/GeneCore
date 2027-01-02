package com.genecore;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.genecore.genecore.GeneCatalog;
import com.genecore.genecore.GeneInstance;
import com.genecore.genecore.GeneticProfile;
import com.genecore.genecore.GrowthOrigin;
import com.genecore.genecore.GrowthSnapshot;
import com.genecore.genecore.GrowthStage;
import com.genecore.genecore.GrowthSystem;
import com.genecore.genecore.MobAppearance;
import com.genecore.genecore.PhenotypeTrait;
import com.genecore.items.MaturationVialItem;
import com.mojang.serialization.JsonOps;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Pure-Java Stage 8 checks for growth stages, stage-scaled trait potency, phenotype trait
 * mapping, snapshot persistence/network round-trips and maturation constants. Does not launch
 * Minecraft and does not use any client, level or entity instance.
 */
public final class GeneCoreStage8LogicTest {
    private static int passed;

    private GeneCoreStage8LogicTest() {
    }

    private static void check(boolean condition, String name) {
        if (!condition) {
            throw new AssertionError("Stage 8 check failed: " + name);
        }
        passed++;
    }

    private static void eq(Object expected, Object actual, String name) {
        check(expected == null ? actual == null : expected.equals(actual),
                name + " (expected " + expected + ", got " + actual + ")");
    }

    private static boolean near(double a, double b) {
        return Math.abs(a - b) < 1.0e-5D;
    }

    public static void main(String[] args) {
        stageAgeBoundaryChecks();
        stagePotencyChecks();
        stageCodecChecks();
        growthPercentChecks();
        phenotypeTraitChecks();
        growthOriginChecks();
        snapshotChecks();
        bodyScaleAndItemChecks();
        System.out.println("Stage8LogicTest passed: " + passed + " checks");
    }

    private static void stageAgeBoundaryChecks() {
        eq(-24000, GrowthStage.BABY_START_AGE, "baby start age mirrors vanilla");
        eq(-8000, GrowthStage.ADOLESCENT_START_AGE, "adolescent threshold constant");
        eq(GrowthStage.JUVENILE, GrowthStage.fromAge(-24000), "exact baby start is juvenile");
        eq(GrowthStage.JUVENILE, GrowthStage.fromAge(-24001), "below baby start clamps to juvenile");
        eq(GrowthStage.JUVENILE, GrowthStage.fromAge(-8001), "one before adolescent threshold is juvenile");
        eq(GrowthStage.ADOLESCENT, GrowthStage.fromAge(-8000), "exact adolescent threshold is adolescent");
        eq(GrowthStage.ADOLESCENT, GrowthStage.fromAge(-7999), "just above threshold is adolescent");
        eq(GrowthStage.ADOLESCENT, GrowthStage.fromAge(-1), "last growing tick is adolescent");
        eq(GrowthStage.ADULT, GrowthStage.fromAge(0), "age zero is adult");
        eq(GrowthStage.ADULT, GrowthStage.fromAge(1), "positive age is adult");
        eq(GrowthStage.ADULT, GrowthStage.fromAge(6000), "breeding cooldown stays adult");

        // Stable / monotonic transitions as vanilla age climbs from -24000 to 0.
        GrowthStage previous = GrowthStage.fromAge(-24000);
        for (int age = -24000; age <= 1; age += 137) {
            GrowthStage next = GrowthStage.fromAge(age);
            check(next.ordinal() >= previous.ordinal(), "stage never regresses with increasing age at " + age);
            eq(next, GrowthStage.fromAge(age), "stage derivation is stable at " + age);
            previous = next;
        }
        check(GrowthStage.JUVENILE.ordinal() < GrowthStage.ADOLESCENT.ordinal()
                && GrowthStage.ADOLESCENT.ordinal() < GrowthStage.ADULT.ordinal(), "stage order juvenile < adolescent < adult");

        eq(GrowthStage.JUVENILE, GrowthStage.byName("juvenile"), "byName case-insensitive juvenile");
        eq(GrowthStage.ADOLESCENT, GrowthStage.byName("ADOLESCENT"), "byName adolescent");
        eq(GrowthStage.ADULT, GrowthStage.byName("adult"), "byName adult");
        check(GrowthStage.byName("unsupported") == null, "byName returns null for unsupported");
        check(GrowthStage.byName(null) == null, "byName returns null for null");
    }

    private static void stagePotencyChecks() {
        check(near(0.30D, GrowthStage.JUVENILE.expressionFactor()), "juvenile 30%");
        check(near(0.65D, GrowthStage.ADOLESCENT.expressionFactor()), "adolescent 65%");
        check(near(1.00D, GrowthStage.ADULT.expressionFactor()), "adult 100%");
        check(near(0.60D, GrowthStage.JUVENILE.visualAlpha()), "juvenile alpha 0.60");
        check(near(0.82D, GrowthStage.ADOLESCENT.visualAlpha()), "adolescent alpha 0.82");
        check(near(1.00D, GrowthStage.ADULT.visualAlpha()), "adult alpha 1.00");
        eq(153, GrowthStage.JUVENILE.alphaByte(), "juvenile alpha byte");
        eq(209, GrowthStage.ADOLESCENT.alphaByte(), "adolescent alpha byte");
        eq(255, GrowthStage.ADULT.alphaByte(), "adult alpha byte");

        check(near(0.09D, GrowthStage.JUVENILE.scaleCoreBonus(0.30D)), "juvenile scaled swift bonus");
        check(near(0.195D, GrowthStage.ADOLESCENT.scaleCoreBonus(0.30D)), "adolescent scaled swift bonus");
        check(near(0.30D, GrowthStage.ADULT.scaleCoreBonus(0.30D)), "adult swift bonus unchanged");
        check(near(0.15D, GrowthStage.JUVENILE.scaleCoreBonus(0.50D)), "juvenile giant health bonus");
        check(near(0.325D, GrowthStage.ADOLESCENT.scaleCoreBonus(0.50D)), "adolescent giant health bonus");
        check(near(0.50D, GrowthStage.ADULT.scaleCoreBonus(0.50D)), "adult giant health bonus unchanged");
        check(near(1.80D, GrowthStage.JUVENILE.scaleCoreBonus(6.0D)), "juvenile armor defense");
        check(near(3.90D, GrowthStage.ADOLESCENT.scaleCoreBonus(6.0D)), "adolescent armor defense");
        check(near(6.00D, GrowthStage.ADULT.scaleCoreBonus(6.0D)), "adult armor defense unchanged");
        check(near(0.075D, GrowthStage.JUVENILE.scaleCoreBonus(0.25D)), "juvenile knockback resistance");
        check(near(1.20D, GrowthStage.JUVENILE.scaleCoreBonus(4.0D)), "juvenile spike defense");
        check(near(2.60D, GrowthStage.ADOLESCENT.scaleCoreBonus(4.0D)), "adolescent spike defense");

        // Bounds: never exceeds adult value, non-positive adult values are returned unchanged.
        double[] adults = {0.25D, 0.30D, 0.50D, 4.0D, 6.0D};
        for (GrowthStage stage : GrowthStage.values()) {
            for (double adult : adults) {
                double scaled = stage.scaleCoreBonus(adult);
                check(scaled >= 0.0D && scaled <= adult, "scaled bonus within [0, adult] for " + stage + " / " + adult);
            }
            check(near(-1.0D, stage.scaleCoreBonus(-1.0D)), "negative bonus preserved " + stage);
            check(near(0.0D, stage.scaleCoreBonus(0.0D)), "zero bonus preserved " + stage);
        }
        check(GrowthStage.JUVENILE.scaleCoreBonus(0.50D) < GrowthStage.ADOLESCENT.scaleCoreBonus(0.50D)
                && GrowthStage.ADOLESCENT.scaleCoreBonus(0.50D) < GrowthStage.ADULT.scaleCoreBonus(0.50D),
                "potency strictly grows per stage");
        eq("growth.genecore.stage.juvenile", GrowthStage.JUVENILE.translationKey(), "juvenile lang key");
        eq("growth.genecore.stage.adolescent", GrowthStage.ADOLESCENT.translationKey(), "adolescent lang key");
        eq("growth.genecore.stage.adult", GrowthStage.ADULT.translationKey(), "adult lang key");
        eq("growth_juvenile", GrowthStage.JUVENILE.iconName(), "juvenile icon");
        eq("growth_adolescent", GrowthStage.ADOLESCENT.iconName(), "adolescent icon");
        eq("growth_adult", GrowthStage.ADULT.iconName(), "adult icon");
    }

    private static void stageCodecChecks() {
        for (GrowthStage stage : GrowthStage.values()) {
            var json = GrowthStage.CODEC.encodeStart(JsonOps.INSTANCE, stage).result().orElseThrow();
            eq(stage, GrowthStage.CODEC.parse(JsonOps.INSTANCE, json).result().orElseThrow(),
                    "stage json codec roundtrip " + stage);
        }
        eq(GrowthStage.ADULT, GrowthStage.CODEC.parse(JsonOps.INSTANCE,
                com.google.gson.JsonParser.parseString("\"unsupported\"")).result().orElseThrow(),
                "unknown stage name parses to fallback adult");

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        for (GrowthStage stage : GrowthStage.values()) {
            GrowthStage.STREAM_CODEC.encode(buf, stage);
            eq(stage, GrowthStage.STREAM_CODEC.decode(buf), "stage stream roundtrip " + stage);
        }
        buf.writeVarInt(99);
        eq(GrowthStage.ADULT, GrowthStage.STREAM_CODEC.decode(buf), "out-of-range ordinal clamps to adult");
        buf.release();
    }

    private static void growthPercentChecks() {
        eq(0, GrowthSystem.growthPercent(-24000), "newborn progress 0%");
        eq(50, GrowthSystem.growthPercent(-12000), "halfway progress 50%");
        eq(67, GrowthSystem.growthPercent(-8000), "adolescent boundary ~67%");
        eq(33, GrowthSystem.growthPercent(-16000), "one third progress ~33%");
        eq(99, GrowthSystem.growthPercent(-1), "still-growing tick capped at 99%");
        eq(100, GrowthSystem.growthPercent(0), "age 0 is 100%");
        eq(100, GrowthSystem.growthPercent(6000), "adult cooldown is 100%");
        eq(0, GrowthSystem.growthPercent(-999999), "very old negative age clamps to 0%");
        int previous = -1;
        for (int age = -24000; age <= 0; age += 500) {
            int p = GrowthSystem.growthPercent(age);
            check(p >= 0 && p <= 100 && p >= previous, "growth percent monotonic at " + age);
            previous = p;
        }
    }

    private static GeneticProfile activeProfile(String... genes) {
        List<GeneInstance> list = new ArrayList<>();
        for (String gene : genes) {
            list.add(new GeneInstance(GeneCatalog.normalize(gene), true));
        }
        return new GeneticProfile(list, 0);
    }

    private static void phenotypeTraitChecks() {
        eq(6, PhenotypeTrait.values().length, "six core phenotype traits");
        eq(PhenotypeTrait.CRYSTAL, PhenotypeTrait.values()[0], "trait order crystal");
        eq(PhenotypeTrait.ARMOR, PhenotypeTrait.values()[1], "trait order armor");
        eq(PhenotypeTrait.GLOW, PhenotypeTrait.values()[2], "trait order glow");
        eq(PhenotypeTrait.SWIFT, PhenotypeTrait.values()[3], "trait order swift");
        eq(PhenotypeTrait.SPIKE, PhenotypeTrait.values()[4], "trait order spike");
        eq(PhenotypeTrait.GIANT, PhenotypeTrait.values()[5], "trait order giant");
        eq(GeneCatalog.CRYSTAL, PhenotypeTrait.CRYSTAL.primaryGene(), "crystal primary gene");
        eq(GeneCatalog.ARMOR, PhenotypeTrait.ARMOR.primaryGene(), "armor primary gene");
        eq(GeneCatalog.GLOW, PhenotypeTrait.GLOW.primaryGene(), "glow primary gene");
        eq(GeneCatalog.SWIFT, PhenotypeTrait.SWIFT.primaryGene(), "swift primary gene");
        eq(GeneCatalog.SPIKE, PhenotypeTrait.SPIKE.primaryGene(), "spike primary gene");
        eq(GeneCatalog.GIANT, PhenotypeTrait.GIANT.primaryGene(), "giant primary gene");

        GeneticProfile all = activeProfile(GeneCatalog.CRYSTAL, GeneCatalog.ARMOR, GeneCatalog.GLOW,
                GeneCatalog.SWIFT, GeneCatalog.SPIKE, GeneCatalog.GIANT);
        eq(List.of(PhenotypeTrait.CRYSTAL, PhenotypeTrait.ARMOR, PhenotypeTrait.GLOW,
                PhenotypeTrait.SWIFT, PhenotypeTrait.SPIKE, PhenotypeTrait.GIANT),
                PhenotypeTrait.activeTraits(all), "all six core genes map to traits");
        eq(List.of("CRYSTAL", "ARMOR", "GLOW", "SWIFT", "SPIKE", "GIANT"),
                PhenotypeTrait.activeTraitNames(all), "trait names stable");

        GeneticProfile crystalGlow = activeProfile(GeneCatalog.CRYSTAL, GeneCatalog.GLOW);
        check(PhenotypeTrait.CRYSTAL.isExpressed(crystalGlow) && PhenotypeTrait.GLOW.isExpressed(crystalGlow),
                "crystal and glow coexist");
        eq(List.of(PhenotypeTrait.CRYSTAL, PhenotypeTrait.GLOW), PhenotypeTrait.activeTraits(crystalGlow),
                "crystal + glow traits");

        // Legacy Stage 1/2 aliases still report real expressed features.
        GeneticProfile legacy = activeProfile(GeneCatalog.BIOLUMINESCENCE, GeneCatalog.COW_HIDE,
                GeneCatalog.TOXIC_SPINES, GeneCatalog.HARDY_CONSTITUTION);
        check(PhenotypeTrait.CRYSTAL.isExpressed(legacy), "bioluminescence expresses crystal appearance");
        check(PhenotypeTrait.GLOW.isExpressed(legacy), "bioluminescence expresses glow appearance");
        check(PhenotypeTrait.ARMOR.isExpressed(legacy), "cow_hide expresses armor appearance");
        check(PhenotypeTrait.SPIKE.isExpressed(legacy), "toxic_spines expresses spike appearance");
        check(PhenotypeTrait.GIANT.isExpressed(legacy), "hardy_constitution expresses giant appearance");
        check(!PhenotypeTrait.SWIFT.isExpressed(legacy), "legacy set has no swift");
        eq(List.of(PhenotypeTrait.CRYSTAL, PhenotypeTrait.ARMOR, PhenotypeTrait.GLOW,
                PhenotypeTrait.SPIKE, PhenotypeTrait.GIANT), PhenotypeTrait.activeTraits(legacy),
                "legacy aliases active traits");

        // Inactive (suppressed or stored-inactive) genes do not count as traits.
        GeneticProfile inactive = new GeneticProfile(List.of(
                new GeneInstance(GeneCatalog.CRYSTAL, false),
                new GeneInstance(GeneCatalog.GLOW, false)), 0);
        check(!PhenotypeTrait.CRYSTAL.isExpressed(inactive), "inactive crystal not expressed");
        check(!PhenotypeTrait.GLOW.isExpressed(inactive), "inactive glow not expressed");
        check(PhenotypeTrait.activeTraits(inactive).isEmpty(), "inactive profile has no traits");
        check(PhenotypeTrait.activeTraits(null).isEmpty(), "null profile has no traits");
        check(PhenotypeTrait.activeTraits(new GeneticProfile()).isEmpty(), "empty profile has no traits");

        // Compatibility rules still live in GeneticProfile/GeneCatalog (armor conflicts with swift).
        check(GeneticProfile.conflicts(GeneCatalog.ARMOR, GeneCatalog.SWIFT), "armor/swift conflict preserved");
        GeneticProfile compat = new GeneticProfile();
        check(compat.addGene(GeneCatalog.CRYSTAL, GeneCatalog.SPECIES_CHICKEN), "crystal added");
        check(compat.addGene(GeneCatalog.GLOW, GeneCatalog.SPECIES_CHICKEN), "crystal/glow coexist");
        check(compat.addGene(GeneCatalog.ARMOR, GeneCatalog.SPECIES_COW), "armor added");
        check(compat.addGene(GeneCatalog.SPIKE, GeneCatalog.SPECIES_COW), "armor/spike coexist");
        check(!compat.addGene(GeneCatalog.SWIFT, GeneCatalog.SPECIES_CHICKEN), "swift rejected while armor present");

        for (PhenotypeTrait trait : PhenotypeTrait.values()) {
            eq("growth.genecore.phenotype." + trait.key(), trait.nameKey(), "trait name key " + trait);
            eq("growth.genecore.phenotype." + trait.key() + ".desc", trait.descriptionKey(), "trait desc key " + trait);
            check(trait.iconTexture().getPath().startsWith("textures/item/")
                    && trait.iconTexture().getPath().endsWith(".png"), "trait icon path " + trait);
        }
        eq("phenotype_crystal", PhenotypeTrait.CRYSTAL.iconName(), "crystal icon name");
        eq("gene_giant", PhenotypeTrait.GIANT.iconName(), "giant reuses core gene icon");
        eq(PhenotypeTrait.CRYSTAL, PhenotypeTrait.byName("crystal"), "byName crystal");
        check(PhenotypeTrait.byName("nope") == null, "byName unknown null");
    }

    private static void growthOriginChecks() {
        eq(GrowthOrigin.WILD, GrowthOrigin.classify(false, false), "plain wild animal");
        eq(GrowthOrigin.NATURAL, GrowthOrigin.classify(true, false), "natural mutant without profile");
        eq(GrowthOrigin.NATURAL, GrowthOrigin.classify(true, true), "natural mutant keeps natural origin");
        eq(GrowthOrigin.EXPERIMENTAL, GrowthOrigin.classify(false, true), "non-empty non-natural profile");
        eq("growth.genecore.origin.wild", GrowthOrigin.WILD.translationKey(), "wild key");
        eq("growth.genecore.origin.natural", GrowthOrigin.NATURAL.translationKey(), "natural key");
        eq("growth.genecore.origin.experimental", GrowthOrigin.EXPERIMENTAL.translationKey(), "experimental key");
        eq(GrowthOrigin.WILD, GrowthOrigin.byName("unknown"), "unknown origin defaults wild");
        eq(GrowthOrigin.EXPERIMENTAL, GrowthOrigin.byName("experimental"), "origin byName");
    }

    private static void snapshotChecks() {
        GrowthSnapshot snap = new GrowthSnapshot("minecraft:sheep", "ADOLESCENT", 67,
                List.of("crystal", "glow", "swift"), List.of("crystal", "glow"),
                List.of("CRYSTAL", "GLOW"), "EXPERIMENTAL", "glow");
        eq("minecraft:sheep", snap.species(), "snapshot species");
        eq("ADOLESCENT", snap.stage(), "snapshot stage");
        eq(67, snap.growthPercent(), "snapshot percent");
        check(snap.supportedStage(), "supported stage flag");
        eq(GrowthStage.ADOLESCENT, snap.parsedStage(), "parsed stage");
        eq("growth.genecore.stage.adolescent", snap.stageLabelKey(), "stage label key");
        eq("growth.genecore.origin.experimental", snap.originName().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                ? tc.getKey() : "", "origin component key");

        GrowthSnapshot unsupported = new GrowthSnapshot("minecraft:pig", "unsupported", 100,
                List.of(), List.of(), List.of(), "WILD", "");
        check(!unsupported.supportedStage(), "unsupported stage flag");
        eq("growth.genecore.stage.unsupported", unsupported.stageLabelKey(), "unsupported stage label key");
        eq(GrowthStage.ADULT, unsupported.parsedStage(), "unsupported parsed fallback adult");

        // Defensive normalization / clamping.
        List<String> oversized = new ArrayList<>();
        for (int i = 0; i < 80; i++) {
            oversized.add("gene_" + i);
        }
        GrowthSnapshot dirty = new GrowthSnapshot(null, null, 180, oversized, null,
                Arrays.asList("CRYSTAL", null, "GLOW"), "EXPERIMENTAL", null);
        eq("", dirty.species(), "null species sanitized");
        eq("", dirty.stage(), "null stage sanitized");
        eq(100, dirty.growthPercent(), "percent >100 clamped");
        eq(GrowthSnapshot.MAX_LIST_SIZE, dirty.genes().size(), "gene list truncated to bound");
        check(dirty.activeGenes().isEmpty(), "null active list becomes empty");
        eq(3, dirty.traits().size(), "trait list keeps null entries as empty strings");
        eq("", dirty.traits().get(1), "null trait entry sanitized");
        eq("", dirty.naturalGene(), "null natural gene sanitized");
        eq(0, new GrowthSnapshot("s", "ADULT", -20, List.of(), List.of(), List.of(), "WILD", "")
                .growthPercent(), "percent <0 clamped");
        boolean immutable = false;
        try {
            dirty.genes().add("x");
        } catch (UnsupportedOperationException e) {
            immutable = true;
        }
        check(immutable, "snapshot list is immutable");

        // JSON codec round-trip.
        var encoded = GrowthSnapshot.CODEC.encodeStart(JsonOps.INSTANCE, snap).result().orElseThrow();
        eq(snap, GrowthSnapshot.CODEC.parse(JsonOps.INSTANCE, encoded).result().orElseThrow(),
                "snapshot json codec roundtrip");
        // Optional fields default when older/minimal data is read.
        var minimal = GrowthSnapshot.CODEC.parse(JsonOps.INSTANCE,
                com.google.gson.JsonParser.parseString("{\"species\":\"minecraft:cow\",\"stage\":\"ADULT\"}"))
                .result().orElseThrow();
        eq("minecraft:cow", minimal.species(), "minimal json species");
        eq(100, minimal.growthPercent(), "minimal json default percent");
        check(minimal.genes().isEmpty() && minimal.traits().isEmpty(), "minimal json default empty lists");
        eq("WILD", minimal.origin(), "minimal json default origin");

        // Network stream round-trip, including empty lists and null sanitization.
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        GrowthSnapshot.STREAM_CODEC.encode(buf, snap);
        eq(snap, GrowthSnapshot.STREAM_CODEC.decode(buf), "snapshot stream roundtrip full");
        GrowthSnapshot empty = new GrowthSnapshot("minecraft:chicken", "JUVENILE", 5,
                List.of(), List.of(), List.of(), "WILD", "");
        GrowthSnapshot.STREAM_CODEC.encode(buf, empty);
        eq(empty, GrowthSnapshot.STREAM_CODEC.decode(buf), "snapshot stream roundtrip empty");
        buf.release();

        // Bounded list wire decoding: writer caps at 64 even if given a larger list.
        FriendlyByteBuf bounded = new FriendlyByteBuf(Unpooled.buffer());
        GrowthSnapshot.STREAM_CODEC.encode(bounded, dirty);
        GrowthSnapshot decodedDirty = GrowthSnapshot.STREAM_CODEC.decode(bounded);
        eq(GrowthSnapshot.MAX_LIST_SIZE, decodedDirty.genes().size(), "stream bounded genes");
        bounded.release();
    }

    private static void bodyScaleAndItemChecks() {
        check(near(1.40D, MobAppearance.MAX_BODY_SCALE), "MAX_BODY_SCALE cap 1.40");
        check(near(0.55D, MobAppearance.MINIATURE_MIN_SCALE), "MINIATURE_MIN_SCALE floor 0.55");
        for (GrowthStage stage : GrowthStage.values()) {
            float giant = Math.min(MobAppearance.MAX_BODY_SCALE, 1.0F + 0.30F * stage.expressionFactor());
            float heavy = Math.min(MobAppearance.MAX_BODY_SCALE, 1.0F + 0.40F * stage.expressionFactor());
            check(giant >= 1.0F && giant <= MobAppearance.MAX_BODY_SCALE, "giant scale bounded " + stage);
            check(heavy >= giant && heavy <= MobAppearance.MAX_BODY_SCALE, "heavy armor scale bounded " + stage);
        }
        check(near(1.0D + 0.30D * 0.30D, Math.min(MobAppearance.MAX_BODY_SCALE, 1.0F + 0.30F * GrowthStage.JUVENILE.expressionFactor())),
                "juvenile giant body scale +3%");
        check(near(1.30D, Math.min(MobAppearance.MAX_BODY_SCALE, 1.0F + 0.30F * GrowthStage.ADULT.expressionFactor())),
                "adult giant body scale 1.30");
        check(near(1.40D, Math.min(MobAppearance.MAX_BODY_SCALE, 1.0F + 0.40F * GrowthStage.ADULT.expressionFactor())),
                "adult heavy armor scale 1.40");

        eq(4000, MaturationVialItem.MATURATION_TICKS, "maturation vial accelerates 4000 ticks");
        eq(20, MaturationVialItem.USE_COOLDOWN_TICKS, "maturation vial cooldown");
        check(GrowthSystem.growthPercent(-24000 + MaturationVialItem.MATURATION_TICKS) > 0, "vial advances juvenile progress");
        check(GrowthStage.fromAge(-24000 + MaturationVialItem.MATURATION_TICKS) == GrowthStage.JUVENILE,
                "one vial keeps a newborn juvenile");
        check(GrowthStage.fromAge(-4000 + MaturationVialItem.MATURATION_TICKS) == GrowthStage.ADULT,
                "vial crossing age zero matures to adult");
        check(GrowthStage.fromAge(-10000 + MaturationVialItem.MATURATION_TICKS) == GrowthStage.ADOLESCENT,
                "vial can advance juvenile to adolescent");

        check(GrowthSystem.isSupportedSpecies(GeneCatalog.SPECIES_CHICKEN), "chicken supported");
        check(GrowthSystem.isSupportedSpecies(GeneCatalog.SPECIES_COW), "cow supported");
        check(GrowthSystem.isSupportedSpecies(GeneCatalog.SPECIES_SHEEP), "sheep supported");
        check(!GrowthSystem.isSupportedSpecies("minecraft:pig"), "pig unsupported");
        check(!GrowthSystem.isSupportedSpecies("minecraft:horse"), "horse unsupported");
        check(!GrowthSystem.isSupportedSpecies(""), "empty species unsupported");
        check(!GrowthSystem.isSupportedSpecies((String) null), "null species unsupported");
    }
}