package com.genecore.extension;

import com.genecore.api.ContentOrigin;

public record Sourced<T>(T value, ContentOrigin origin) {
    public Sourced {
        if (value == null) {
            throw new IllegalArgumentException("value must not be null");
        }
        origin = origin == null ? ContentOrigin.coreOrigin() : origin;
    }
}

