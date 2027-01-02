package com.genecore.api;

import java.util.Map;

/**
 * Data-driven processing recipe descriptor.
 *
 * <p><strong>Stage 03 audit status: PARTIAL.</strong> It is indexed by {@link ContentQuery} and can
 * be executed by {@code MachineSimulator} in pure-Java tests, but it is not automatically converted
 * into a Minecraft/NeoForge recipe or injected into a built-in block entity. Addons should define
 * native recipes with NeoForge datapacks/recipes and use {@link MechanicPoint#MACHINE_PROCESSING}
 * / {@link MechanicPoint#MACHINE_ENERGY} for runtime overrides of built-in machines.</p>
 */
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

