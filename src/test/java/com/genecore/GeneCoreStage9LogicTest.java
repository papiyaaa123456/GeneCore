package com.genecore;

import com.genecore.automation.AutomationFilter;
import com.genecore.automation.AutomationLoopGuard;
import com.genecore.automation.AutomationSideMode;
import com.genecore.automation.AutomationStatusLogic;
import com.genecore.machine.MachineStatus;

/**
 * Pure-Java Stage 9 checks for the automation controller logic: per-face mode cycling, item
 * filtering, anti-loop guard, status priority and partial-transfer math. Does not launch
 * Minecraft and does not touch any client, level, block entity or capability instance.
 */
public final class GeneCoreStage9LogicTest {
    private static int passed;

    private GeneCoreStage9LogicTest() {
    }

    private static void check(boolean condition, String name) {
        if (!condition) {
            throw new AssertionError("Stage 9 check failed: " + name);
        }
        passed++;
    }

    private static void eq(Object expected, Object actual, String name) {
        check(expected == null ? actual == null : expected.equals(actual),
                name + " (expected " + expected + ", got " + actual + ")");
    }

    public static void main(String[] args) {
        sideModeChecks();
        filterChecks();
        loopGuardChecks();
        statusChecks();
        transferMathChecks();
        System.out.println("Stage9LogicTest passed: " + passed + " checks");
    }

    private static void sideModeChecks() {
        AutomationSideMode[] values = AutomationSideMode.values();
        eq(3, values.length, "exactly three face modes");
        eq(AutomationSideMode.DISABLED, values[0], "DISABLED ordinal 0");
        eq(AutomationSideMode.PULL, values[1], "PULL ordinal 1");
        eq(AutomationSideMode.PUSH, values[2], "PUSH ordinal 2");
        eq("disabled", AutomationSideMode.DISABLED.id(), "DISABLED id");
        eq("pull", AutomationSideMode.PULL.id(), "PULL id");
        eq("push", AutomationSideMode.PUSH.id(), "PUSH id");
        for (AutomationSideMode mode : values) {
            eq("gui.genecore.automation.mode." + mode.id(), mode.translationKey(), "translation key for " + mode);
            eq(mode == AutomationSideMode.PULL, mode.pullsItems(), "pullsItems for " + mode);
            eq(mode == AutomationSideMode.PUSH, mode.pushesItems(), "pushesItems for " + mode);
            eq(mode, AutomationSideMode.fromOrdinal(mode.ordinal()), "ordinal round-trip for " + mode);
            check(!(mode.pullsItems() && mode.pushesItems()), "mode is one-way " + mode);
        }
        eq(AutomationSideMode.PULL, AutomationSideMode.DISABLED.next(), "DISABLED next PULL");
        eq(AutomationSideMode.PUSH, AutomationSideMode.PULL.next(), "PULL next PUSH");
        eq(AutomationSideMode.DISABLED, AutomationSideMode.PUSH.next(), "PUSH next DISABLED");
        eq(AutomationSideMode.DISABLED, AutomationSideMode.fromOrdinal(-1), "negative ordinal -> DISABLED");
        eq(AutomationSideMode.DISABLED, AutomationSideMode.fromOrdinal(3), "ordinal 3 -> DISABLED");
        eq(AutomationSideMode.DISABLED, AutomationSideMode.fromOrdinal(99), "large ordinal -> DISABLED");
        check(AutomationSideMode.DISABLED.ordinal() != AutomationSideMode.PULL.ordinal()
                && AutomationSideMode.PULL.ordinal() != AutomationSideMode.PUSH.ordinal(), "distinct ordinals");
    }

    private static void filterChecks() {
        check(AutomationFilter.allows(false, "", "genecore:dna"), "no module + empty filter accepts");
        check(AutomationFilter.allows(false, "genecore:dna", "minecraft:dirt"), "no module ignores filled filter");
        check(AutomationFilter.allows(false, "genecore:dna", null), "no module accepts null candidate");
        check(AutomationFilter.allows(true, "", "minecraft:stone"), "module + empty filter accepts");
        check(AutomationFilter.allows(true, null, "minecraft:stone"), "module + null filter accepts");
        check(AutomationFilter.allows(true, "genecore:pcr_primer", "genecore:pcr_primer"), "module + exact id accepts");
        check(!AutomationFilter.allows(true, "genecore:pcr_primer", "genecore:polymerase"), "module + mismatch rejects");
        check(!AutomationFilter.allows(true, "genecore:pcr_primer", null), "module + filled filter rejects null");
        check(!AutomationFilter.allows(true, "genecore:pcr_primer", ""), "module + filled filter rejects empty");
        check(AutomationFilter.allows(true, "", null), "module + empty filter accepts null candidate");
        check(!AutomationFilter.allows(true, "GeneCore:Dna", "genecore:dna"), "filter ids are case-sensitive");
    }

    private static void loopGuardChecks() {
        AutomationLoopGuard guard = new AutomationLoopGuard();
        eq(4, guard.cooldownTicks(), "default cooldown 4");
        eq(0, guard.trackedEntries(), "fresh guard empty");
        check(!guard.isBlocked("genecore:dna", 6, 0, 100L), "unrecorded item not blocked");

        guard.record("genecore:dna", 0, 6, 100L);
        eq(1, guard.trackedEntries(), "record adds entry");
        check(guard.isBlocked("genecore:dna", 6, 0, 100L), "reverse move blocked same tick");
        check(guard.isBlocked("genecore:dna", 6, 0, 103L), "reverse move blocked at t+3");
        check(!guard.isBlocked("genecore:dna", 6, 0, 104L), "reverse move expires at t+4");
        check(!guard.isBlocked("genecore:dna", 0, 6, 100L), "same direction not blocked");
        check(!guard.isBlocked("genecore:pcr_primer", 6, 0, 100L), "other item not blocked");
        check(!guard.isBlocked("genecore:dna", 5, 0, 100L), "other source side not blocked");
        check(!guard.isBlocked("genecore:dna", 6, 1, 100L), "other target side not blocked");
        check(!guard.isBlocked("genecore:dna", 6, 0, 99L), "time before record not blocked");
        check(!guard.isBlocked(null, 6, 0, 100L), "null item never blocked");
        check(!guard.isBlocked("", 6, 0, 100L), "empty item never blocked");

        guard.record(null, 1, 2, 100L);
        guard.record("", 1, 2, 100L);
        eq(1, guard.trackedEntries(), "empty ids are not recorded");
        guard.clear();
        eq(0, guard.trackedEntries(), "clear empties guard");
        check(!guard.isBlocked("genecore:dna", 6, 0, 100L), "clear removes block");

        AutomationLoopGuard clamped = new AutomationLoopGuard(0);
        eq(1, clamped.cooldownTicks(), "cooldown clamps to at least 1");
        clamped.record("minecraft:iron_ingot", 1, 6, 50L);
        check(clamped.isBlocked("minecraft:iron_ingot", 6, 1, 50L), "clamped guard blocks same tick");
        check(!clamped.isBlocked("minecraft:iron_ingot", 6, 1, 51L), "clamped guard expires next tick");
        check(!clamped.isBlocked("minecraft:iron_ingot", 6, 1, 49L), "clamped guard ignores pre-record time");

        AutomationLoopGuard bounded = new AutomationLoopGuard(2);
        bounded.record("item:old", 0, 6, 10L);
        for (int i = 0; i < AutomationLoopGuard.MAX_ENTRIES - 1; i++) {
            bounded.record("item:fill_" + i, 1, 6, 50L);
        }
        eq(AutomationLoopGuard.MAX_ENTRIES, bounded.trackedEntries(), "fills to max entries");
        bounded.record("item:new", 2, 6, 100L);
        eq(1, bounded.trackedEntries(), "expired entries pruned when full");
        check(!bounded.isBlocked("item:old", 6, 0, 100L), "pruned old entry no longer blocks");
        check(bounded.isBlocked("item:new", 6, 2, 100L), "new entry recorded after prune");
        for (int i = 0; i < AutomationLoopGuard.MAX_ENTRIES + 20; i++) {
            bounded.record("item:burst_" + i, 3, 6, 200L);
        }
        check(bounded.trackedEntries() <= AutomationLoopGuard.MAX_ENTRIES, "guard never exceeds max entries");
    }

    private static void statusChecks() {
        eq(22, MachineStatus.MISSING_MATERIAL, "MISSING_MATERIAL status id 22");
        eq(23, MachineStatus.CONFIG_ERROR, "CONFIG_ERROR status id 23");

        eq(MachineStatus.CONFIG_ERROR, AutomationStatusLogic.resolve(false, false, false, false, false, false, false, false),
                "missing routing chip -> CONFIG_ERROR");
        eq(MachineStatus.CONFIG_ERROR, AutomationStatusLogic.resolve(false, true, true, true, true, true, true, true),
                "missing chip outranks every other problem");
        eq(MachineStatus.CONFIG_ERROR, AutomationStatusLogic.resolve(true, true, false, false, false, false, false, false),
                "missing link -> CONFIG_ERROR");
        eq(MachineStatus.CONFIG_ERROR, AutomationStatusLogic.resolve(true, true, true, true, true, true, true, true),
                "missing link outranks every other problem");
        eq(MachineStatus.OUTPUT_BLOCKED, AutomationStatusLogic.resolve(true, false, false, false, false, true, false, false),
                "anyOutputBlocked -> OUTPUT_BLOCKED");
        eq(MachineStatus.OUTPUT_BLOCKED, AutomationStatusLogic.resolve(true, false, false, false, true, false, false, false),
                "buffer full -> OUTPUT_BLOCKED");
        eq(MachineStatus.OUTPUT_BLOCKED, AutomationStatusLogic.resolve(true, false, true, true, true, true, true, true),
                "output blocked outranks energy/working/missing");
        eq(MachineStatus.NO_ENERGY, AutomationStatusLogic.resolve(true, false, false, false, false, false, true, false),
                "no energy -> NO_ENERGY");
        eq(MachineStatus.NO_ENERGY, AutomationStatusLogic.resolve(true, false, true, true, false, false, true, true),
                "no energy outranks working/missing");
        eq(MachineStatus.WORKING, AutomationStatusLogic.resolve(true, false, true, false, false, false, false, false),
                "moved this tick -> WORKING");
        eq(MachineStatus.WORKING, AutomationStatusLogic.resolve(true, false, false, true, false, false, false, false),
                "linked machine working -> WORKING");
        eq(MachineStatus.WORKING, AutomationStatusLogic.resolve(true, false, true, true, false, false, false, true),
                "working outranks missing material");
        eq(MachineStatus.MISSING_MATERIAL, AutomationStatusLogic.resolve(true, false, false, false, false, false, false, true),
                "missing material -> MISSING_MATERIAL");
        eq(MachineStatus.IDLE, AutomationStatusLogic.resolve(true, false, false, false, false, false, false, false),
                "nothing to do -> IDLE");

        int[] missing = {MachineStatus.NO_RECIPE, MachineStatus.INVALID_INPUT, MachineStatus.NO_MATERIAL,
                MachineStatus.SAMPLE_REQUIRED, MachineStatus.EMPTY_GENES, MachineStatus.NO_VECTOR,
                MachineStatus.CONFLICT, MachineStatus.INCOMPATIBLE, MachineStatus.UNSUPPORTED_SAMPLE,
                MachineStatus.UNKNOWN_GENE, MachineStatus.UNSUPPORTED_GENE, MachineStatus.DUPLICATE_GENE,
                MachineStatus.GENE_NOT_PRESENT, MachineStatus.SAMPLE_NOT_EDITED};
        for (int status : missing) {
            check(AutomationStatusLogic.isMissingMaterialStatus(status), "missing-material mapping for status " + status);
        }
        int[] notMissing = {MachineStatus.IDLE, MachineStatus.WORKING, MachineStatus.NO_ENERGY,
                MachineStatus.OUTPUT_BLOCKED, MachineStatus.NO_SPACE, MachineStatus.COMPLETE, MachineStatus.READY,
                MachineStatus.READY_START, MachineStatus.MISSING_MATERIAL, MachineStatus.CONFIG_ERROR, -1, 999};
        for (int status : notMissing) {
            check(!AutomationStatusLogic.isMissingMaterialStatus(status), "non-missing mapping for status " + status);
        }
        check(AutomationStatusLogic.isOutputBlockedStatus(MachineStatus.OUTPUT_BLOCKED), "output blocked predicate true");
        check(!AutomationStatusLogic.isOutputBlockedStatus(MachineStatus.NO_RECIPE), "output blocked predicate false");
        check(AutomationStatusLogic.isNoEnergyStatus(MachineStatus.NO_ENERGY), "no energy predicate true");
        check(!AutomationStatusLogic.isNoEnergyStatus(MachineStatus.IDLE), "no energy predicate false");
        check(AutomationStatusLogic.isWorkingStatus(MachineStatus.WORKING), "working predicate true");
        check(!AutomationStatusLogic.isWorkingStatus(MachineStatus.COMPLETE), "working predicate false");
    }

    private static void transferMathChecks() {
        eq(0, AutomationStatusLogic.acceptedCount(0, 0), "zero offered -> zero accepted");
        eq(0, AutomationStatusLogic.acceptedCount(-5, 3), "negative offered -> zero accepted");
        eq(64, AutomationStatusLogic.acceptedCount(64, 0), "zero remainder -> all accepted");
        eq(0, AutomationStatusLogic.acceptedCount(64, 64), "full remainder -> none accepted");
        eq(0, AutomationStatusLogic.acceptedCount(64, 200), "oversized remainder clamps to none");
        eq(64, AutomationStatusLogic.acceptedCount(64, -1), "negative remainder clamps to all accepted");
        eq(10, AutomationStatusLogic.acceptedCount(64, 54), "partial transfer accepted count");
        eq(32, AutomationStatusLogic.acceptedCount(32, 0), "single stack accepted count");
        eq(1, AutomationStatusLogic.acceptedCount(1, 0), "one item accepted count");
        eq(0, AutomationStatusLogic.acceptedCount(1, 1), "one item rejected count");
    }
}
