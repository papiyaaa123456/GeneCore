package com.genecore.api;

import java.util.Locale;
import java.util.Map;

public record WorldgenSpec(String id, String kind, String biomeId, String structureId, int weight, Map<String, String> settings) {
    public WorldgenSpec {
        id = id == null ? "" : id.trim();
        kind = kind == null || kind.isBlank() ? "FEATURE" : kind.trim().toUpperCase(Locale.ROOT);
        biomeId = biomeId == null ? "" : biomeId.trim();
        structureId = structureId == null ? "" : structureId.trim();
        settings = settings == null ? Map.of() : Map.copyOf(settings);
    }
}

