package com.genecore.api;

import com.genecore.api.ContentOrigin;

public record ConfigEntryView(String fullKey, String schemaId, String key, String type, String value, String defaultValue, double min, double max, String description, int schemaVersion, boolean coreMechanic, ContentOrigin origin) {
}

