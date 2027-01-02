package com.genecore.api;

import java.util.Objects;

/** Stage 03: optional versioned dependency from one extension to another. */
public record ExtensionDependency(String extensionId, String minVersion, boolean optional) {
    public ExtensionDependency {
        extensionId = extensionId == null ? "" : extensionId.trim();
        minVersion = minVersion == null ? "" : minVersion.trim();
    }

    public static ExtensionDependency of(String extensionId) {
        return new ExtensionDependency(extensionId, "", false);
    }

    public static ExtensionDependency of(String extensionId, String minVersion) {
        return new ExtensionDependency(extensionId, minVersion, false);
    }

    public static ExtensionDependency optional(String extensionId) {
        return new ExtensionDependency(extensionId, "", true);
    }

    public boolean satisfiedBy(String actualVersion) {
        if (this.minVersion.isEmpty()) {
            return true;
        }
        ApiVersion min = ApiVersion.parseOrNull(this.minVersion);
        ApiVersion actual = ApiVersion.parseOrNull(actualVersion);
        return min != null && actual != null && actual.compareTo(min) >= 0;
    }

    @Override
    public String toString() {
        return this.extensionId + (this.minVersion.isEmpty() ? "" : "@" + this.minVersion)
                + (this.optional ? "?" : "");
    }
}
