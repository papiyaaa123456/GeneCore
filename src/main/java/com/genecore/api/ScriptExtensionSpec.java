package com.genecore.api;

import java.util.Locale;

/**
 * Reserved script metadata descriptor.
 *
 * <p><strong>Stage 03 audit status: DECLARED_ONLY.</strong> GeneCore ships no script engine; the
 * descriptor is indexed and reported as {@code SCRIPT_ENGINE_UNAVAILABLE}. Java API extensions are
 * the supported execution path, and addons may run their own script engine and call GeneCore APIs
 * from it.</p>
 */
public record ScriptExtensionSpec(String id, String language, String entrypoint, String description) {
    public ScriptExtensionSpec {
        id = id == null ? "" : id.trim();
        language = language == null || language.isBlank() ? "unknown" : language.trim().toLowerCase(Locale.ROOT);
        entrypoint = entrypoint == null ? "" : entrypoint.trim();
        description = description == null ? "" : description;
    }
}

