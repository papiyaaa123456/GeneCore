package com.genecore.api;

import java.util.Locale;

public record GeneEffectContribution(String id, String targetGeneId, String kind, String target, float amount, String note) {
    public GeneEffectContribution {
        id = id == null ? "" : id.trim();
        targetGeneId = targetGeneId == null ? "" : targetGeneId.trim();
        kind = kind == null || kind.isBlank() ? "ABILITY" : kind.trim().toUpperCase(Locale.ROOT);
        target = target == null ? "" : target.trim();
        note = note == null ? "" : note;
    }

    public static GeneEffectContribution of(String id, String targetGeneId, String kind, String target, float amount, String note) {
        return new GeneEffectContribution(id, targetGeneId, kind, target, amount, note);
    }
}

