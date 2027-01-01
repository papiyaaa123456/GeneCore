package com.genecore.api;

import java.util.List;
import java.util.Map;

public record AddonInfo(String id, String version, String name, List<String> authors, String description, Status status, List<String> dependencies, Map<String, Integer> contentCounts, List<String> diagnosticCodes) {
    public AddonInfo {
        authors = authors == null ? List.of() : List.copyOf(authors);
        dependencies = dependencies == null ? List.of() : List.copyOf(dependencies);
        contentCounts = contentCounts == null ? Map.of() : Map.copyOf(contentCounts);
        diagnosticCodes = diagnosticCodes == null ? List.of() : List.copyOf(diagnosticCodes);
    }

    public static enum Status {
        LOADED,
        REJECTED;

    }
}

