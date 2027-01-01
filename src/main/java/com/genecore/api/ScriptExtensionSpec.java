package com.genecore.api;

import java.util.Locale;

public record ScriptExtensionSpec(String id, String language, String entrypoint, String description) {
    public ScriptExtensionSpec {
        id = id == null ? "" : id.trim();
        language = language == null || language.isBlank() ? "unknown" : language.trim().toLowerCase(Locale.ROOT);
        entrypoint = entrypoint == null ? "" : entrypoint.trim();
        description = description == null ? "" : description;
    }
}

