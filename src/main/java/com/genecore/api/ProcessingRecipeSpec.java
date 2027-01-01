package com.genecore.api;

import java.util.Map;

public record ProcessingRecipeSpec(String id, String machineId, Map<String, Integer> inputs, Map<String, Integer> outputs, int energyTotal, int durationTicks, String requiredGuideChapterId, String category) {
    public ProcessingRecipeSpec {
        id = id == null ? "" : id.trim();
        machineId = machineId == null ? "" : machineId.trim();
        inputs = inputs == null ? Map.of() : Map.copyOf(inputs);
        outputs = outputs == null ? Map.of() : Map.copyOf(outputs);
        requiredGuideChapterId = requiredGuideChapterId == null ? "" : requiredGuideChapterId.trim();
        category = category == null || category.isBlank() ? "default" : category.trim();
    }
}

