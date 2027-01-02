package com.genecore.api;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.LinkedHashSet;

/**
 * Stage 05 registration options for one mechanic contribution. All fields are optional; an empty
 * options object behaves exactly like the Stage 03/04 descriptor-only registration (priority comes
 * from {@link ExtensionDescriptor#priority()}).
 */
public record MechanicControlOptions(
        Integer contributionPriority,
        List<String> dependsOn,
        Set<String> conflictsWith,
        String replacesExtensionId,
        MechanicConflictPolicy conflictPolicy,
        MechanicFailurePolicy failurePolicy) {

    public MechanicControlOptions {
        List<String> deps = new ArrayList<>();
        if (dependsOn != null) {
            for (String value : dependsOn) {
                if (value != null && !value.isBlank() && !deps.contains(value.trim())) {
                    deps.add(value.trim());
                }
            }
        }
        dependsOn = List.copyOf(deps);
        Set<String> conflicts = new LinkedHashSet<>();
        if (conflictsWith != null) {
            for (String value : conflictsWith) {
                if (value != null && !value.isBlank()) {
                    conflicts.add(value.trim());
                }
            }
        }
        conflictsWith = Set.copyOf(conflicts);
        replacesExtensionId = replacesExtensionId == null ? "" : replacesExtensionId.trim();
        conflictPolicy = conflictPolicy == null ? MechanicConflictPolicy.PREFER_HIGHEST : conflictPolicy;
        failurePolicy = failurePolicy == null ? MechanicFailurePolicy.FALLBACK_TO_ORIGINAL : failurePolicy;
    }

    private static final MechanicControlOptions DEFAULTS = new MechanicControlOptions(null, List.of(), Set.of(),
            "", MechanicConflictPolicy.PREFER_HIGHEST, MechanicFailurePolicy.FALLBACK_TO_ORIGINAL);

    public static MechanicControlOptions defaults() {
        return DEFAULTS;
    }

    public int effectivePriority(int descriptorPriority) {
        return contributionPriority == null ? descriptorPriority : contributionPriority;
    }

    public boolean hasExplicitConstraints() {
        return !dependsOn.isEmpty() || !conflictsWith.isEmpty() || !replacesExtensionId.isEmpty()
                || conflictPolicy != MechanicConflictPolicy.PREFER_HIGHEST
                || failurePolicy != MechanicFailurePolicy.FALLBACK_TO_ORIGINAL;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private Integer priority;
        private final List<String> dependsOn = new ArrayList<>();
        private final Set<String> conflictsWith = new LinkedHashSet<>();
        private String replaces = "";
        private MechanicConflictPolicy conflictPolicy = MechanicConflictPolicy.PREFER_HIGHEST;
        private MechanicFailurePolicy failurePolicy = MechanicFailurePolicy.FALLBACK_TO_ORIGINAL;

        public Builder priority(int value) {
            this.priority = value;
            return this;
        }

        public Builder dependsOn(String... extensionIds) {
            if (extensionIds != null) {
                for (String id : extensionIds) {
                    if (id != null && !id.isBlank() && !this.dependsOn.contains(id.trim())) {
                        this.dependsOn.add(id.trim());
                    }
                }
            }
            return this;
        }

        public Builder dependsOn(Collection<String> extensionIds) {
            if (extensionIds != null) {
                for (String id : extensionIds) {
                    this.dependsOn(id);
                }
            }
            return this;
        }

        public Builder conflictsWith(String... extensionIds) {
            if (extensionIds != null) {
                for (String id : extensionIds) {
                    if (id != null && !id.isBlank()) {
                        this.conflictsWith.add(id.trim());
                    }
                }
            }
            return this;
        }

        public Builder conflictsWith(Collection<String> extensionIds) {
            if (extensionIds != null) {
                for (String id : extensionIds) {
                    this.conflictsWith(id);
                }
            }
            return this;
        }

        public Builder replaces(String extensionId) {
            this.replaces = extensionId == null ? "" : extensionId.trim();
            return this;
        }

        public Builder conflictPolicy(MechanicConflictPolicy value) {
            this.conflictPolicy = value == null ? MechanicConflictPolicy.PREFER_HIGHEST : value;
            return this;
        }

        public Builder failurePolicy(MechanicFailurePolicy value) {
            this.failurePolicy = value == null ? MechanicFailurePolicy.FALLBACK_TO_ORIGINAL : value;
            return this;
        }

        public MechanicControlOptions build() {
            return new MechanicControlOptions(this.priority, this.dependsOn, this.conflictsWith,
                    this.replaces, this.conflictPolicy, this.failurePolicy);
        }
    }
}
