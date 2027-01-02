package com.genecore.foundation.mechanic;

import com.genecore.api.ExtensionMode;
import com.genecore.api.MechanicConflictPolicy;
import com.genecore.api.MechanicPoint;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Stage 05 pure deterministic compiler: given active contributions (already in deterministic
 * priority order) it applies dependency gating, explicit replacement, explicit conflict policy,
 * terminal conflict/Takover resolution and produces an immutable execution snapshot.
 */
public final class MechanicCompiler {
    private MechanicCompiler() {
    }

    public record CompiledPoint(
            List<MechanicContribution> contributions,
            List<MechanicWrapperBinding> wrappers,
            List<MechanicSuppressed> suppressed,
            List<MechanicConflictDetail> conflicts,
            String preFailure,
            String preFailureCode,
            String takeoverWinnerExtensionId) {

        public CompiledPoint {
            contributions = contributions == null ? List.of() : List.copyOf(contributions);
            wrappers = wrappers == null ? List.of() : List.copyOf(wrappers);
            suppressed = suppressed == null ? List.of() : List.copyOf(suppressed);
            conflicts = conflicts == null ? List.of() : List.copyOf(conflicts);
            preFailure = preFailure == null ? "" : preFailure;
            preFailureCode = preFailureCode == null ? "" : preFailureCode;
            takeoverWinnerExtensionId = takeoverWinnerExtensionId == null ? "" : takeoverWinnerExtensionId;
        }
    }

    public static CompiledPoint compile(MechanicPoint point, List<MechanicContribution> activeContributions,
            List<MechanicWrapperBinding> activeWrappers, Predicate<String> extensionActive) {
        List<MechanicSuppressed> suppressed = new ArrayList<>();
        List<MechanicConflictDetail> conflicts = new ArrayList<>();
        Set<MechanicContribution> removed = Collections.newSetFromMap(new IdentityHashMap<>());

        // 1. Explicit dependency gating.
        ArrayList<MechanicContribution> candidates = new ArrayList<>();
        if (activeContributions != null) {
            for (MechanicContribution contribution : activeContributions) {
                String unmet = unmetDependency(contribution, extensionActive);
                if (!unmet.isEmpty()) {
                    removed.add(contribution);
                    suppressed.add(new MechanicSuppressed(contribution.extensionId(), contribution.ownerModId(),
                            contribution.hookId(), contribution.mode(), contribution.priority(),
                            contribution.registrationSequence(), "DEPENDENCY_INACTIVE:" + unmet, false));
                } else {
                    candidates.add(contribution);
                }
            }
        }

        // 2. Explicit replacement relation + replacement cycles.
        Map<String, MechanicContribution> firstByExtension = new LinkedHashMap<>();
        for (MechanicContribution contribution : candidates) {
            firstByExtension.putIfAbsent(contribution.extensionId(), contribution);
        }
        Set<String> cycleExtensions = replacementCycleExtensions(candidates, firstByExtension);
        for (MechanicContribution contribution : candidates) {
            if (cycleExtensions.contains(contribution.extensionId())) {
                removed.add(contribution);
                suppressed.add(new MechanicSuppressed(contribution.extensionId(), contribution.ownerModId(),
                        contribution.hookId(), contribution.mode(), contribution.priority(),
                        contribution.registrationSequence(), "EXPLICIT_REPLACE_CYCLE", true));
            }
        }
        for (MechanicContribution replacer : candidates) {
            if (removed.contains(replacer)) {
                continue;
            }
            String target = replacer.options().replacesExtensionId();
            if (target.isEmpty() || target.equals(replacer.extensionId())) {
                continue;
            }
            for (MechanicContribution candidate : candidates) {
                if (candidate != replacer && candidate.extensionId().equals(target) && !removed.contains(candidate)) {
                    removed.add(candidate);
                    suppressed.add(new MechanicSuppressed(candidate.extensionId(), candidate.ownerModId(),
                            candidate.hookId(), candidate.mode(), candidate.priority(),
                            candidate.registrationSequence(), "EXPLICIT_REPLACE:" + replacer.extensionId(), true));
                    conflicts.add(new MechanicConflictDetail(point, replacer.extensionId(),
                            candidate.extensionId(), replacer.extensionId(), "explicit_replace"));
                }
            }
        }
        if (!cycleExtensions.isEmpty()) {
            ArrayList<String> ordered = new ArrayList<>(cycleExtensions);
            ordered.sort(String::compareTo);
            for (int i = 0; i + 1 < ordered.size(); i++) {
                conflicts.add(new MechanicConflictDetail(point, ordered.get(i), ordered.get(i + 1), "",
                        "explicit_replace_cycle"));
            }
        }

        // 3. Explicit conflict declarations and policy.
        String preFailure = "";
        String preFailureCode = "";
        ArrayList<MechanicContribution> afterExplicit = new ArrayList<>();
        for (MechanicContribution contribution : candidates) {
            if (!removed.contains(contribution)) {
                afterExplicit.add(contribution);
            }
        }
        for (int i = 0; i < afterExplicit.size(); i++) {
            MechanicContribution a = afterExplicit.get(i);
            if (removed.contains(a)) {
                continue;
            }
            for (int j = i + 1; j < afterExplicit.size(); j++) {
                MechanicContribution b = afterExplicit.get(j);
                if (removed.contains(b)) {
                    continue;
                }
                if (!explicitConflict(a, b)) {
                    continue;
                }
                MechanicConflictPolicy policy = combinePolicies(a.options().conflictPolicy(),
                        b.options().conflictPolicy());
                if (policy == MechanicConflictPolicy.FAIL_CLOSED) {
                    preFailure = "MECHANIC_CONFLICT:" + a.extensionId() + "|" + b.extensionId();
                    preFailureCode = "MECHANIC_CONFLICT";
                    conflicts.add(new MechanicConflictDetail(point, a.extensionId(), b.extensionId(), "",
                            "conflict_policy=FAIL_CLOSED"));
                    break;
                }
                boolean terminalPair = terminalMode(a) || terminalMode(b);
                if (policy == MechanicConflictPolicy.ALLOW_BOTH && !terminalPair) {
                    conflicts.add(new MechanicConflictDetail(point, a.extensionId(), b.extensionId(),
                            "", "conflict_policy=ALLOW_BOTH"));
                    continue;
                }
                removed.add(b);
                suppressed.add(new MechanicSuppressed(b.extensionId(), b.ownerModId(), b.hookId(), b.mode(),
                        b.priority(), b.registrationSequence(),
                        (policy == MechanicConflictPolicy.ALLOW_BOTH ? "EXPLICIT_CONFLICT_TERMINAL:" : "EXPLICIT_CONFLICT:")
                                + a.extensionId(), true));
                conflicts.add(new MechanicConflictDetail(point, a.extensionId(), b.extensionId(),
                        a.extensionId(), policy == MechanicConflictPolicy.ALLOW_BOTH
                                ? "conflict_policy=ALLOW_BOTH_TERMINAL_FORCED"
                                : "conflict_policy=PREFER_HIGHEST"));
            }
            if (!preFailure.isEmpty()) {
                break;
            }
        }
        if (!preFailure.isEmpty()) {
            // P3-1: even when compilation fails closed, dependency-gated WRAP entries must still be
            // reported as DEPENDENCY_INACTIVE (never ACTIVE) without making them executable.
            gateWrappers(activeWrappers, extensionActive, suppressed);
            return new CompiledPoint(List.of(), List.of(), suppressed, conflicts, preFailure, preFailureCode, "");
        }

        ArrayList<MechanicContribution> remaining = new ArrayList<>();
        for (MechanicContribution contribution : afterExplicit) {
            if (!removed.contains(contribution)) {
                remaining.add(contribution);
            }
        }

        // 4. Terminal conflict diagnostics (REPLACE/TAKEOVER/CANCEL/DISABLE).
        for (int i = 0; i < remaining.size(); i++) {
            MechanicContribution a = remaining.get(i);
            if (!terminalMode(a)) {
                continue;
            }
            for (int j = i + 1; j < remaining.size(); j++) {
                MechanicContribution b = remaining.get(j);
                if (!terminalMode(b) || a.extensionId().equals(b.extensionId())) {
                    continue;
                }
                if (alreadyRecorded(conflicts, a.extensionId(), b.extensionId())) {
                    continue;
                }
                if (a.priority() == b.priority()) {
                    conflicts.add(new MechanicConflictDetail(point, a.extensionId(), b.extensionId(),
                            a.extensionId(), "same_priority_terminal_claim"));
                } else if (a.mode() == ExtensionMode.TAKEOVER || b.mode() == ExtensionMode.TAKEOVER) {
                    conflicts.add(new MechanicConflictDetail(point, a.extensionId(), b.extensionId(),
                            a.extensionId(), "terminal_claim_shadowed"));
                }
            }
        }

        // 5. TAKEOVER is exclusive control: highest deterministic TAKEOVER wins and suppresses everything,
        //    including wrappers and higher-priority ordinary contributions. FALLBACK entries stay available
        //    solely for recovery if the winning TAKEOVER fails.
        ArrayList<MechanicWrapperBinding> dependencyOkWrappers = gateWrappers(activeWrappers, extensionActive,
                suppressed);
        MechanicContribution takeoverWinner = null;
        for (MechanicContribution contribution : remaining) {
            if (contribution.mode() == ExtensionMode.TAKEOVER) {
                takeoverWinner = contribution;
                break;
            }
        }
        if (takeoverWinner != null) {
            ArrayList<MechanicContribution> effective = new ArrayList<>();
            effective.add(takeoverWinner);
            for (MechanicContribution contribution : remaining) {
                if (contribution != takeoverWinner && contribution.mode() == ExtensionMode.FALLBACK) {
                    effective.add(contribution);
                }
            }
            String winnerExt = takeoverWinner.extensionId();
            for (MechanicContribution contribution : remaining) {
                if (contribution == takeoverWinner || contribution.mode() == ExtensionMode.FALLBACK) {
                    continue;
                }
                boolean conflict = contribution.mode() == ExtensionMode.TAKEOVER;
                suppressed.add(new MechanicSuppressed(contribution.extensionId(), contribution.ownerModId(),
                        contribution.hookId(), contribution.mode(), contribution.priority(),
                        contribution.registrationSequence(), conflict
                                ? "TAKEOVER_CONFLICT_WINNER:" + winnerExt
                                : "TAKEOVER_ABSOLUTE:" + winnerExt, conflict));
            }
            for (MechanicWrapperBinding wrapper : dependencyOkWrappers) {
                suppressed.add(new MechanicSuppressed(wrapper.extensionId(), wrapper.ownerModId(),
                        wrapper.hookId(), ExtensionMode.WRAP, wrapper.priority(), wrapper.registrationSequence(),
                        "TAKEOVER_ABSOLUTE:" + winnerExt, false));
            }
            return new CompiledPoint(effective, List.of(), suppressed, conflicts, "", "", winnerExt);
        }

        // 6. Remaining wrappers are already dependency-filtered (with explicit suppression records above).
        return new CompiledPoint(remaining, dependencyOkWrappers, suppressed, conflicts, "", "", "");
    }

    private static String unmetDependency(MechanicContribution contribution, Predicate<String> extensionActive) {
        for (String dependency : contribution.options().dependsOn()) {
            if (extensionActive == null || !extensionActive.test(dependency)) {
                return dependency;
            }
        }
        return "";
    }

    private static ArrayList<MechanicWrapperBinding> gateWrappers(List<MechanicWrapperBinding> activeWrappers,
            Predicate<String> extensionActive, List<MechanicSuppressed> suppressed) {
        ArrayList<MechanicWrapperBinding> dependencyOkWrappers = new ArrayList<>();
        if (activeWrappers != null) {
            for (MechanicWrapperBinding wrapper : activeWrappers) {
                String unmet = unmetDependency(wrapper, extensionActive);
                if (!unmet.isEmpty()) {
                    suppressed.add(new MechanicSuppressed(wrapper.extensionId(), wrapper.ownerModId(),
                            wrapper.hookId(), ExtensionMode.WRAP, wrapper.priority(),
                            wrapper.registrationSequence(), "DEPENDENCY_INACTIVE:" + unmet, false));
                } else {
                    dependencyOkWrappers.add(wrapper);
                }
            }
        }
        return dependencyOkWrappers;
    }

    private static String unmetDependency(MechanicWrapperBinding wrapper, Predicate<String> extensionActive) {
        for (String dependency : wrapper.options().dependsOn()) {
            if (extensionActive == null || !extensionActive.test(dependency)) {
                return dependency;
            }
        }
        return "";
    }

    private static boolean explicitConflict(MechanicContribution a, MechanicContribution b) {
        return a.options().conflictsWith().contains(b.extensionId())
                || b.options().conflictsWith().contains(a.extensionId());
    }

    private static MechanicConflictPolicy combinePolicies(MechanicConflictPolicy a, MechanicConflictPolicy b) {
        if (a == MechanicConflictPolicy.FAIL_CLOSED || b == MechanicConflictPolicy.FAIL_CLOSED) {
            return MechanicConflictPolicy.FAIL_CLOSED;
        }
        if (a == MechanicConflictPolicy.ALLOW_BOTH || b == MechanicConflictPolicy.ALLOW_BOTH) {
            return MechanicConflictPolicy.ALLOW_BOTH;
        }
        return MechanicConflictPolicy.PREFER_HIGHEST;
    }

    private static boolean terminalMode(MechanicContribution contribution) {
        ExtensionMode mode = contribution.mode();
        return mode == ExtensionMode.REPLACE || mode == ExtensionMode.TAKEOVER
                || mode == ExtensionMode.CANCEL || mode == ExtensionMode.DISABLE;
    }

    private static boolean alreadyRecorded(List<MechanicConflictDetail> conflicts, String a, String b) {
        for (MechanicConflictDetail conflict : conflicts) {
            if ((conflict.firstExtensionId().equals(a) && conflict.secondExtensionId().equals(b))
                    || (conflict.firstExtensionId().equals(b) && conflict.secondExtensionId().equals(a))) {
                return true;
            }
        }
        return false;
    }

    private static Set<String> replacementCycleExtensions(List<MechanicContribution> candidates,
            Map<String, MechanicContribution> firstByExtension) {
        java.util.LinkedHashSet<String> cycle = new java.util.LinkedHashSet<>();
        for (MechanicContribution start : candidates) {
            String current = start.extensionId();
            java.util.LinkedHashSet<String> path = new java.util.LinkedHashSet<>();
            while (current != null && !current.isEmpty() && firstByExtension.containsKey(current)) {
                if (!path.add(current)) {
                    boolean inTail = false;
                    for (String node : path) {
                        if (node.equals(current)) {
                            inTail = true;
                        }
                        if (inTail) {
                            cycle.add(node);
                        }
                    }
                    break;
                }
                MechanicContribution node = firstByExtension.get(current);
                String next = node.options().replacesExtensionId();
                if (next.isEmpty() || next.equals(current)) {
                    break;
                }
                if (path.contains(next)) {
                    boolean inTail = false;
                    for (String nodeId : path) {
                        if (nodeId.equals(next)) {
                            inTail = true;
                        }
                        if (inTail || nodeId.equals(current)) {
                            cycle.add(nodeId);
                        }
                    }
                    cycle.add(next);
                    break;
                }
                current = next;
            }
        }
        return cycle;
    }
}
