package com.genecore.api;

import java.util.Map;

/** Stage 03: immutable runtime status of a declared extension. */
public record ExtensionStatus(String extensionId, String ownerModId, String targetSystem, int priority,
        ExtensionState state, String detail, boolean enabled, String extensionVersion,
        java.util.List<ExtensionDependency> dependencies, java.util.Set<String> conflicts,
        Map<String, String> metadata) {
    public ExtensionStatus {
        dependencies = dependencies == null ? java.util.List.of() : java.util.List.copyOf(dependencies);
        conflicts = conflicts == null ? java.util.Set.of() : java.util.Set.copyOf(conflicts);
        metadata = metadata == null ? Map.of() : Map.copyOf(metadata);
    }
}
