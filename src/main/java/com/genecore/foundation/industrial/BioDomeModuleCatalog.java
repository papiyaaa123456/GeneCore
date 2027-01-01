package com.genecore.foundation.industrial;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Default block -> module role catalog used by the bio-dome inspector. Only blocks that actually
 * exist in the mod are listed; third-party logistics blocks are recognized through the soft
 * integration registry at runtime.
 */
public final class BioDomeModuleCatalog {
    private static final Map<String, BioDomeModuleType> DEFAULT_BLOCKS;

    static {
        Map<String, BioDomeModuleType> map = new LinkedHashMap<>();
        map.put("genecore:bio_production_chamber", BioDomeModuleType.PRODUCTION);
        map.put("genecore:mating_chamber", BioDomeModuleType.BREEDING);
        map.put("genecore:mutagen_chamber", BioDomeModuleType.MUTAGEN);
        map.put("genecore:cell_culture_chamber", BioDomeModuleType.INCUBATION);
        map.put("genecore:embryo_culture_chamber", BioDomeModuleType.INCUBATION);
        map.put("genecore:gene_scanner", BioDomeModuleType.CONTROL);
        map.put("genecore:automation_controller", BioDomeModuleType.LOGISTICS);
        map.put("genecore:bio_generator", BioDomeModuleType.NUTRIENT);
        map.put("genecore:electrophoresis_unit", BioDomeModuleType.ENVIRONMENT);
        DEFAULT_BLOCKS = Collections.unmodifiableMap(map);
    }

    private BioDomeModuleCatalog() {
    }

    public static Map<String, BioDomeModuleType> defaultBlocks() {
        return DEFAULT_BLOCKS;
    }

    public static BioDomeModuleType typeOf(String blockId) {
        return blockId == null ? null : DEFAULT_BLOCKS.get(blockId.trim());
    }
}
