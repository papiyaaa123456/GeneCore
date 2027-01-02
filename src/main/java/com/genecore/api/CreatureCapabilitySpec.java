package com.genecore.api;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Declarative metadata for one {@link CreatureCapability}: optional parent capabilities (inheritance)
 * and explicit conflict declarations. Effective definitions can be replaced, layered and disabled
 * through the Stage 04 contribution lifecycle.
 */
public record CreatureCapabilitySpec(String id, Set<String> parents, Set<String> conflictsWith) {
    public CreatureCapabilitySpec {
        id = CreatureCapability.normalize(id);
        parents = normalizeSet(parents, "parent capability");
        conflictsWith = normalizeSet(conflictsWith, "conflict capability");
        if (parents.contains(id) || conflictsWith.contains(id)) {
            throw new IllegalArgumentException("creature capability cannot inherit from or conflict with itself: " + id);
        }
    }

    private static Set<String> normalizeSet(Set<String> raw, String label) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        if (raw != null) {
            for (String value : raw) {
                if (value == null || value.isBlank()) {
                    continue;
                }
                try {
                    out.add(CreatureCapability.normalize(value));
                } catch (IllegalArgumentException ex) {
                    throw new IllegalArgumentException("invalid " + label + " id: " + value, ex);
                }
            }
        }
        return Collections.unmodifiableSet(out);
    }

    public static CreatureCapabilitySpec of(String id) {
        return new CreatureCapabilitySpec(id, Set.of(), Set.of());
    }

    public static Builder builder(String id) {
        return new Builder(id);
    }

    public static final class Builder {
        private final String id;
        private final Set<String> parents = new LinkedHashSet<>();
        private final Set<String> conflicts = new LinkedHashSet<>();

        private Builder(String id) {
            this.id = id;
        }

        public Builder parent(String capabilityId) {
            if (capabilityId != null && !capabilityId.isBlank()) {
                this.parents.add(capabilityId);
            }
            return this;
        }

        public Builder conflict(String capabilityId) {
            if (capabilityId != null && !capabilityId.isBlank()) {
                this.conflicts.add(capabilityId);
            }
            return this;
        }

        public CreatureCapabilitySpec build() {
            return new CreatureCapabilitySpec(this.id, this.parents, this.conflicts);
        }
    }
}
