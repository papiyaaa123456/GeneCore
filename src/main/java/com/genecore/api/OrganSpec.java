package com.genecore.api;

import java.util.Set;

/**
 * Reserved legacy descriptor.
 *
 * <p><strong>Stage 03 audit status: DEFERRED by project decision.</strong> The runtime organ system
 * was intentionally removed in v1.0 P2; this record is kept only so old addon descriptors remain
 * source-compatible. It has no runtime execution chain and is not a substitute for abilities,
 * attributes or effects.</p>
 */
public record OrganSpec(String id, String displayNameKey, String slot, String appearanceKey, String functionKey, Set<String> compatibleSpecies, int schemaVersion) {
    public OrganSpec {
        id = id == null ? "" : id.trim();
        displayNameKey = displayNameKey == null || ((String)displayNameKey).isBlank() ? "organ." + id.replace(':', '.') : ((String)displayNameKey).trim();
        slot = slot == null || slot.isBlank() ? "body" : slot.trim();
        appearanceKey = appearanceKey == null ? "" : appearanceKey.trim();
        functionKey = functionKey == null ? "" : functionKey.trim();
        compatibleSpecies = compatibleSpecies == null ? Set.of() : Set.copyOf(compatibleSpecies);
        schemaVersion = Math.max(1, schemaVersion);
    }
}

