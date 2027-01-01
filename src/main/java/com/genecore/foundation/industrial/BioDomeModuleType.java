package com.genecore.foundation.industrial;

/** Functional roles a modular bio-dome piece can provide. */
public enum BioDomeModuleType {
    CONTROL("control"),
    ENVIRONMENT("environment"),
    NUTRIENT("nutrient"),
    INCUBATION("incubation"),
    PRODUCTION("production"),
    ORGAN("organ"),
    BREEDING("breeding"),
    MUTAGEN("mutagen"),
    LOGISTICS("logistics");

    private final String id;

    BioDomeModuleType(String id) {
        this.id = id;
    }

    public String id() {
        return this.id;
    }

    public static BioDomeModuleType byId(String raw) {
        if (raw != null) {
            for (BioDomeModuleType type : values()) {
                if (type.id.equalsIgnoreCase(raw.trim()) || type.name().equalsIgnoreCase(raw.trim())) {
                    return type;
                }
            }
        }
        return null;
    }
}
