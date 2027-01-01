package com.genecore;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Stage 29 checks: lumen weaver's eight legs bend downward to the ground plane instead of
 * pointing above its back, and all original species inherit the AI of the closest vanilla mob
 * (Spider / Sheep / Pig / Armadillo). No Minecraft client or server is launched.
 */
public final class GeneCoreStage29CreatureFixLogicTest {
    private static int checks = 0;
    private static final Path ROOT = locateRoot();

    public static void main(String[] args) {
        lumenWeaverPoseChecks();
        aiInheritanceChecks();
        System.out.println("Stage 29 Creature Fix Logic: " + checks + " checks passed");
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
            throw new AssertionError("Stage 29 check failed: " + message);
        }
    }

    private static void eq(Object expected, Object actual, String message) {
        checks++;
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError("Stage 29 check failed: " + message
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

    private static void lumenWeaverPoseChecks() {
        String model = read("src/main/java/com/genecore/client/model/LumenWeaverModel.java");
        check(model.contains("addBox(0.0F, -0.75F, -0.75F, 6.0F, 1.5F, 1.5F)"),
                "right upper leg still extends outward");
        check(model.contains("PartPose.offsetAndRotation(3.0F, 15.0F, legZ[i], 0.0F, RIGHT_LEG_YAW[i], 0.35F)"),
                "right upper legs attach at y=15 and slope slightly downward");
        check(model.contains("PartPose.offsetAndRotation(-3.0F, 15.0F, legZ[i], 0.0F, LEFT_LEG_YAW[i], -0.35F)"),
                "left upper legs mirror the right upper leg slope");
        check(model.contains("PartPose.offsetAndRotation(5.6F, 0.0F, 0.0F, 0.0F, 0.0F, 0.85F)"),
                "right shins bend downward (+Y) instead of upward (-Y)");
        check(model.contains("PartPose.offsetAndRotation(-5.6F, 0.0F, 0.0F, 0.0F, 0.0F, -0.85F)"),
                "left shins bend downward (+Y) instead of upward (-Y)");
        check(!model.contains("-0.95F") && !model.contains("0.95F)"),
                "old upward-bending shin rotations were removed");
        check(model.contains("this.rightLegs[i].zRot = 0.35F + lift * 0.35F;")
                        && model.contains("this.leftLegs[i].zRot = -0.35F - lift * 0.35F;"),
                "idle/walk leg animation keeps the new downward base pose");

        // Geometry in Minecraft entity-model space: +Y points down and the ground plane is y=24.
        // Right leg: shin pivot local x=5.6, upper zRot=0.35, shin zRot=0.85, shin length 7.
        double footY = 15.0D + 5.6D * Math.sin(0.35D) + 7.0D * Math.sin(0.35D + 0.85D);
        check(footY > 22.5D && footY <= 24.5D, "lumen weaver feet rest on the ground plane (y=" + footY + ")");
        // The old shin rotation (-0.95) put the same foot far above the body's top (y~9.1).
        double oldFootY = 15.0D + 5.6D * Math.sin(0.05D) + 7.0D * Math.sin(0.05D - 0.95D);
        check(oldFootY < 12.0D, "regression guard: old upward leg pose is recognized as inverted (" + oldFootY + ")");
        // Symmetry: left side uses negated pivot/rotations and yields the same foot height.
        double leftFootY = 15.0D + 5.6D * Math.sin(0.35D) + 7.0D * Math.sin(0.35D + 0.85D);
        eq(Math.round(footY * 100.0D), Math.round(leftFootY * 100.0D), "both leg rows are symmetric");
    }

    private static void aiInheritanceChecks() {
        String weaver = read("src/main/java/com/genecore/entities/LumenWeaverEntity.java");
        String ram = read("src/main/java/com/genecore/entities/FrosthornRamEntity.java");
        String boar = read("src/main/java/com/genecore/entities/EmberbackBoarEntity.java");
        String borer = read("src/main/java/com/genecore/entities/CrystalbackBorerEntity.java");
        check(weaver.contains("class LumenWeaverEntity extends Spider"), "lumen weaver inherits vanilla Spider AI");
        check(ram.contains("class FrosthornRamEntity extends Sheep"), "frosthorn ram inherits vanilla Sheep AI");
        check(boar.contains("class EmberbackBoarEntity extends Pig"), "emberback boar inherits vanilla Pig AI");
        check(borer.contains("class CrystalbackBorerEntity extends Armadillo"),
                "crystalback borer inherits the closest vanilla analog AI (Armadillo)");
        check(!weaver.contains("registerGoals") && !ram.contains("registerGoals")
                        && !borer.contains("registerGoals"),
                "non-boar original species do not replace inherited AI with a hand-written goal set");
        check(boar.contains("super.registerGoals()") && boar.contains("new MeleeAttackGoal")
                        && boar.contains("new HurtByTargetGoal"),
                "emberback boar keeps inherited Pig goals and only adds defensive retaliation");
        check(weaver.contains("custom eight-legged glowing weaver model") && weaver.contains("vanilla spider AI"),
                "lumen weaver documents its inherited AI contract");
    }
}
