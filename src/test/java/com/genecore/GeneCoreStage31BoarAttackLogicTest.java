package com.genecore;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Stage 31 pure-Java checks: emberback boar is a neutral wild boar that fights back when hurt,
 * keeps inherited vanilla Pig goals, deals a mod-boar-like 4.0 damage per gore hit, and has the
 * ATTACK_DAMAGE attribute registered (vanilla Pig does not register it).
 */
public final class GeneCoreStage31BoarAttackLogicTest {
    private static int checks = 0;
    private static final Path ROOT = locateRoot();

    public static void main(String[] args) {
        boarBehaviorChecks();
        attributeChecks();
        System.out.println("Stage 31 Boar Attack Logic: " + checks + " checks passed");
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
            throw new AssertionError("Stage 31 check failed: " + message);
        }
    }

    private static String read(String relative) {
        try {
            return Files.readString(ROOT.resolve(relative), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new AssertionError("Cannot read " + relative, e);
        }
    }

    private static double constant(String source, String field) {
        Matcher matcher = Pattern.compile(field + "\\s*=\\s*([0-9]+(?:\\.[0-9]+)?)[dD]?\\s*;").matcher(source);
        check(matcher.find(), "constant present: " + field);
        return Double.parseDouble(matcher.group(1));
    }

    private static void boarBehaviorChecks() {
        String boar = read("src/main/java/com/genecore/entities/EmberbackBoarEntity.java");
        check(boar.contains("class EmberbackBoarEntity extends Pig"),
                "boar still inherits vanilla Pig AI");
        check(boar.contains("super.registerGoals()"),
                "boar keeps pig breeding/follow/tempt/stroll goals through super.registerGoals()");
        check(boar.contains("removeAllGoals(goal -> goal instanceof PanicGoal)"),
                "boar removes pig panic-flee so retaliation is not interrupted");
        check(boar.contains("goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.25D, true))"),
                "boar adds melee attack pursuit just above breeding/tempting");
        check(boar.contains("targetSelector.addGoal(1, new HurtByTargetGoal(this).setAlertOthers())"),
                "boar targets its attacker when hurt and alerts nearby boars");
        check(!boar.contains("NearestAttackableTargetGoal"),
                "boar stays neutral: no proactive player targeting is added");
        check(!boar.contains("new TemptGoal") && !boar.contains("new BreedGoal")
                        && !boar.contains("new FollowParentGoal"),
                "boar does not duplicate inherited pig goals by hand");
        double damage = constant(boar, "ATTACK_DAMAGE");
        check(Math.abs(damage - 4.0D) < 1.0E-6D, "boar gore damage is 4.0 per hit");
        check(damage >= 2.0D && damage <= 6.0D,
                "boar damage stays in the modded boar / vanilla hoglin range");
    }

    private static void attributeChecks() {
        String registry = read("src/main/java/com/genecore/registry/ModEntities.java");
        int boarIndex = registry.indexOf("event.put(EMBERBACK_BOAR.get()");
        check(boarIndex >= 0, "emberback boar attribute registration present");
        int end = registry.indexOf("event.put(CRYSTALBACK_BORER.get()", boarIndex);
        check(end > boarIndex, "crystalback registration follows boar registration");
        String block = registry.substring(boarIndex, end);
        check(block.contains("Pig.createAttributes()"), "boar starts from vanilla Pig attributes");
        check(block.contains("add(Attributes.MAX_HEALTH, 14.0)"), "boar health stays 14");
        check(block.contains("add(Attributes.MOVEMENT_SPEED, 0.25)"), "boar speed stays vanilla pig value");
        check(block.contains("add(Attributes.ATTACK_DAMAGE, EmberbackBoarEntity.ATTACK_DAMAGE)"),
                "boar registers ATTACK_DAMAGE attribute explicitly (Pig.createAttributes has none)");
        check(block.contains("ATTACK_DAMAGE"), "boar attribute block contains attack damage");
    }
}
