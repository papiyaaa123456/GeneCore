package com.genecore.foundation.industrial;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Modular bio-dome blueprint + validator. A dome is assembled from ordinary placed modules; the
 * validator only checks functional coverage (required roles, minimum counts) and rejects unknown
 * block ids. It performs no per-tick scanning: callers invoke it on demand or on block changes.
 */
public record BioDomeBlueprint(String id, Map<BioDomeModuleType, Integer> requiredMinimums, int maxModules) {

    public static final BioDomeBlueprint BASIC = new BioDomeBlueprint("basic", Map.of(
            BioDomeModuleType.CONTROL, 1,
            BioDomeModuleType.ENVIRONMENT, 1,
            BioDomeModuleType.NUTRIENT, 1,
            BioDomeModuleType.PRODUCTION, 1,
            BioDomeModuleType.INCUBATION, 1), 64);

    public BioDomeBlueprint {
        id = id == null || id.isBlank() ? "basic" : id.trim();
        if (requiredMinimums == null || requiredMinimums.isEmpty()) {
            requiredMinimums = Map.of();
        } else {
            Map<BioDomeModuleType, Integer> copy = new EnumMap<>(BioDomeModuleType.class);
            for (Map.Entry<BioDomeModuleType, Integer> entry : requiredMinimums.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null && entry.getValue() > 0) {
                    copy.put(entry.getKey(), entry.getValue());
                }
            }
            requiredMinimums = java.util.Collections.unmodifiableMap(copy);
        }
        maxModules = maxModules <= 0 ? 64 : maxModules;
    }

    public record ValidationResult(boolean valid, List<String> missingRoles, List<String> unknownBlocks,
            int moduleCount, Map<BioDomeModuleType, Integer> counts, String reason) {
        public ValidationResult {
            missingRoles = missingRoles == null ? List.of() : List.copyOf(missingRoles);
            unknownBlocks = unknownBlocks == null ? List.of() : List.copyOf(unknownBlocks);
            counts = counts == null ? Map.of() : java.util.Collections.unmodifiableMap(new LinkedHashMap<>(counts));
            reason = reason == null ? "" : reason;
        }
    }

    public ValidationResult validate(Collection<BioDomeModule> modules) {
        List<BioDomeModule> safe = modules == null ? List.of() : new ArrayList<>(modules);
        Map<BioDomeModuleType, Integer> counts = new EnumMap<>(BioDomeModuleType.class);
        List<String> unknown = new ArrayList<>();
        for (BioDomeModule module : safe) {
            if (module == null || BioDomeModuleCatalog.typeOf(module.blockId()) == null) {
                unknown.add(module == null ? "<null>" : module.blockId());
                continue;
            }
            counts.merge(module.type(), 1, Integer::sum);
        }
        List<String> missing = new ArrayList<>();
        for (Map.Entry<BioDomeModuleType, Integer> entry : this.requiredMinimums.entrySet()) {
            if (counts.getOrDefault(entry.getKey(), 0) < entry.getValue()) {
                missing.add(entry.getKey().id());
            }
        }
        String reason = "";
        if (safe.size() > this.maxModules) {
            reason = "too_many_modules";
        } else if (!unknown.isEmpty()) {
            reason = "unknown_blocks";
        } else if (!missing.isEmpty()) {
            reason = "missing_roles";
        } else {
            reason = "ok";
        }
        return new ValidationResult(reason.equals("ok"), missing, unknown, safe.size(), counts, reason);
    }
}
