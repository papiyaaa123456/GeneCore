package com.genecore.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Stage 03 unified descriptor for every extension contributed through GeneCore's open API.
 *
 * <p>The descriptor is source-tracking metadata used by the extension registry, deterministic
 * ordering, conflict detection, diagnostics and lifecycle toggles. It never carries executable
 * code; the actual contribution (mechanic hook, gene override, etc.) remains on the typed API
 * method that references this descriptor.</p>
 */
public record ExtensionDescriptor(
        String extensionId,
        String ownerModId,
        String extensionVersion,
        String targetSystem,
        int priority,
        List<ExtensionDependency> dependencies,
        Set<String> conflicts,
        String compatibility,
        ExtensionState lifecycle,
        ExtensionReplacementPolicy replacementPolicy,
        boolean enabled,
        Map<String, String> metadata) {

    public ExtensionDescriptor {
        extensionId = extensionId == null ? "" : extensionId.trim();
        ownerModId = ownerModId == null ? "" : ownerModId.trim();
        extensionVersion = extensionVersion == null || extensionVersion.isBlank() ? "1.0.0" : extensionVersion.trim();
        targetSystem = targetSystem == null || targetSystem.isBlank() ? "core" : targetSystem.trim();
        dependencies = dependencies == null ? List.of() : List.copyOf(dependencies);
        conflicts = conflicts == null ? Set.of() : Set.copyOf(conflicts);
        compatibility = compatibility == null ? "" : compatibility.trim();
        lifecycle = lifecycle == null ? ExtensionState.DISCOVERED : lifecycle;
        replacementPolicy = replacementPolicy == null ? ExtensionReplacementPolicy.ALLOW : replacementPolicy;
        metadata = metadata == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(metadata));
    }

    public static Builder builder(String extensionId, String ownerModId, String extensionVersion) {
        return new Builder(extensionId, ownerModId, extensionVersion);
    }

    public ExtensionDescriptor withEnabled(boolean value) {
        return new ExtensionDescriptor(this.extensionId, this.ownerModId, this.extensionVersion,
                this.targetSystem, this.priority, this.dependencies, this.conflicts, this.compatibility,
                this.lifecycle, this.replacementPolicy, value, this.metadata);
    }

    /** Checks a simple version range: empty means compatible; otherwise "min..max" (max optional). */
    public boolean compatibleWith(String hostVersion) {
        if (this.compatibility.isEmpty()) {
            return true;
        }
        ApiVersion host = ApiVersion.parseOrNull(hostVersion);
        if (host == null) {
            return false;
        }
        String spec = this.compatibility;
        try {
            if (spec.startsWith("[") && spec.endsWith("]")) {
                String inner = spec.substring(1, spec.length() - 1);
                int comma = inner.indexOf(',');
                ApiVersion min = ApiVersion.parseOrNull(comma < 0 ? inner : inner.substring(0, comma));
                ApiVersion max = comma < 0 ? null : ApiVersion.parseOrNull(inner.substring(comma + 1));
                return min != null && host.compareTo(min) >= 0 && (max == null || host.compareTo(max) <= 0);
            }
            ApiVersion min = ApiVersion.parseOrNull(spec);
            return min != null && host.compareTo(min) >= 0;
        }
        catch (RuntimeException ex) {
            return false;
        }
    }

    public static final class Builder {
        private final String extensionId;
        private final String ownerModId;
        private final String extensionVersion;
        private String targetSystem = "core";
        private int priority = 0;
        private final List<ExtensionDependency> dependencies = new ArrayList<>();
        private final Set<String> conflicts = new LinkedHashSet<>();
        private String compatibility = "";
        private ExtensionState lifecycle = ExtensionState.DISCOVERED;
        private ExtensionReplacementPolicy replacementPolicy = ExtensionReplacementPolicy.ALLOW;
        private boolean enabled = true;
        private final Map<String, String> metadata = new LinkedHashMap<>();

        private Builder(String extensionId, String ownerModId, String extensionVersion) {
            this.extensionId = extensionId;
            this.ownerModId = ownerModId;
            this.extensionVersion = extensionVersion;
        }

        public Builder targetSystem(String value) {
            this.targetSystem = value;
            return this;
        }

        public Builder priority(int value) {
            this.priority = value;
            return this;
        }

        public Builder dependsOn(String extensionId) {
            this.dependencies.add(ExtensionDependency.of(extensionId));
            return this;
        }

        public Builder dependsOn(String extensionId, String minVersion) {
            this.dependencies.add(ExtensionDependency.of(extensionId, minVersion));
            return this;
        }

        public Builder optionalDependency(String extensionId) {
            this.dependencies.add(ExtensionDependency.optional(extensionId));
            return this;
        }

        public Builder conflictsWith(String extensionId) {
            this.conflicts.add(extensionId);
            return this;
        }

        public Builder compatibility(String value) {
            this.compatibility = value;
            return this;
        }

        public Builder lifecycle(ExtensionState value) {
            this.lifecycle = value;
            return this;
        }

        public Builder replacementPolicy(ExtensionReplacementPolicy value) {
            this.replacementPolicy = value;
            return this;
        }

        public Builder enabled(boolean value) {
            this.enabled = value;
            return this;
        }

        public Builder metadata(String key, String value) {
            if (key != null && !key.isBlank() && value != null) {
                this.metadata.put(key, value);
            }
            return this;
        }

        public ExtensionDescriptor build() {
            return new ExtensionDescriptor(this.extensionId, this.ownerModId, this.extensionVersion,
                    this.targetSystem, this.priority, this.dependencies, this.conflicts,
                    this.compatibility, this.lifecycle, this.replacementPolicy, this.enabled,
                    this.metadata);
        }
    }
}
