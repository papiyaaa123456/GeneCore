package com.genecore.api;

import java.util.Locale;
import java.util.Map;

/**
 * Worldgen contribution descriptor kept in the content index for discovery, configuration and
 * inspectability.
 *
 * <p><strong>Stage 03 audit status: DECLARED_ONLY.</strong> Minecraft 1.21.1 worldgen features and
 * biome modifiers are registered through NeoForge's own registration/datapack lifecycle. GeneCore
 * cannot safely register arbitrary third-party configured/placed features after registration time,
 * so this record is intentionally metadata-only and never claims to execute world generation.
 * Addons that need real worldgen should register their feature/biome modifier with NeoForge and use
 * {@code WorldgenSpec} only as optional catalogue metadata.</p>
 */
public record WorldgenSpec(String id, String kind, String biomeId, String structureId, int weight, Map<String, String> settings) {
    public WorldgenSpec {
        id = id == null ? "" : id.trim();
        kind = kind == null || kind.isBlank() ? "FEATURE" : kind.trim().toUpperCase(Locale.ROOT);
        biomeId = biomeId == null ? "" : biomeId.trim();
        structureId = structureId == null ? "" : structureId.trim();
        settings = settings == null ? Map.of() : Map.copyOf(settings);
    }
}