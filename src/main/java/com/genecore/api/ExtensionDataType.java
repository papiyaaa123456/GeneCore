package com.genecore.api;

import com.genecore.api.ValidationResult;
import com.google.gson.JsonObject;

public interface ExtensionDataType<T> {
    public String id();

    public int currentVersion();

    public ValidationResult validate(T var1);

    public JsonObject encode(T var1);

    public T decode(JsonObject var1);

    default public JsonObject migrate(int fromVersion, JsonObject oldPayload) {
        if (fromVersion == this.currentVersion()) {
            return oldPayload;
        }
        throw new IllegalArgumentException("no migration from version " + fromVersion + " for " + this.id());
    }
}

