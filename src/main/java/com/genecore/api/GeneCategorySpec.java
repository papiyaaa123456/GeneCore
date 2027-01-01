package com.genecore.api;

public record GeneCategorySpec(String id, String displayNameKey, String description, int sortOrder) {
    public GeneCategorySpec {
        id = id == null ? "" : id.trim();
        displayNameKey = displayNameKey == null ? "" : displayNameKey.trim();
        description = description == null ? "" : description;
    }
}

