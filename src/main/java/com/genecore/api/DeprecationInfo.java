package com.genecore.api;

public record DeprecationInfo(String api, String since, String removalTarget, String replacement, String note) {
}

