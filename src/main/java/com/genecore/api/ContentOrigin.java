package com.genecore.api;

public record ContentOrigin(String id, String name, boolean core) {
    public ContentOrigin {
        id = id == null ? "" : id.trim();
        name = name == null || name.isBlank() ? id : name.trim();
    }

    public static ContentOrigin coreOrigin() {
        return new ContentOrigin("genecore", "GeneCore", true);
    }

    public static ContentOrigin addonOrigin(String id, String name) {
        return new ContentOrigin(id, name, false);
    }

    public String displayName() {
        return this.core ? this.name : this.name + " (" + this.id + ")";
    }
}

