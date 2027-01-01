package com.genecore.foundation.core;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Logical module map of the genecore code base (code-level modules, not separate jars yet).
 *
 * <p>Package roots of the pure foundation modules (must never import Minecraft or legacy mod
 * packages):</p>
 * <ul>
 *   <li>{@link #CORE} - {@code com.genecore.foundation.core}</li>
 *   <li>{@link #GENECORE} - {@code com.genecore.foundation.gene}</li>
 *   <li>{@link #DNA} - {@code com.genecore.foundation.dna}</li>
 *   <li>{@link #BIOLOGY} - {@code com.genecore.foundation.biology}</li>
 *   <li>{@link #EXPRESSION} - {@code com.genecore.foundation.expression}</li>
 *   <li>{@link #ANIMALS} - {@code com.genecore.foundation.animal}</li>
 *   <li>{@link #PRODUCTION} - {@code com.genecore.foundation.production}</li>
 *   <li>{@link #BIOINDUSTRY} - {@code com.genecore.foundation.bioindustry}</li>
 *   <li>{@link #ARTIFICIAL_LIFE} - {@code com.genecore.foundation.artificiallife}</li>
 *   <li>{@link #INTEGRATIONS} - {@code com.genecore.foundation.integrations}</li>
 * </ul>
 * <p>The Minecraft-facing adapter layer is {@code com.genecore.foundation.runtime}; it sits on top of
 * the pure modules and the legacy {@code com.genecore.*} packages and is the only place allowed to
 * depend on both.</p>
 */
public enum FoundationModule {
    CORE("com.genecore.foundation.core", List.of()),
    GENECORE("com.genecore.foundation.gene", List.of(CORE)),
    DNA("com.genecore.foundation.dna", List.of(CORE, GENECORE)),
    BIOLOGY("com.genecore.foundation.biology", List.of(CORE, GENECORE, DNA)),
    EXPRESSION("com.genecore.foundation.expression", List.of(CORE, GENECORE, BIOLOGY)),
    ANIMALS("com.genecore.foundation.animal", List.of(CORE, GENECORE, EXPRESSION, BIOLOGY)),
    MUTATION("com.genecore.foundation.mutation",
            List.of(CORE, GENECORE, DNA, BIOLOGY, EXPRESSION, ANIMALS)),
    CELL("com.genecore.foundation.cell",
            List.of(CORE, GENECORE, DNA, BIOLOGY, EXPRESSION, ANIMALS, MUTATION)),
    BREEDING("com.genecore.foundation.breeding",
            List.of(CORE, GENECORE, BIOLOGY, EXPRESSION, ANIMALS, MUTATION)),
    PRODUCTION("com.genecore.foundation.production", List.of(CORE, GENECORE, EXPRESSION, BIOLOGY, ANIMALS)),
    BIOINDUSTRY("com.genecore.foundation.bioindustry", List.of(CORE, GENECORE, PRODUCTION)),
    INDUSTRIAL("com.genecore.foundation.industrial",
            List.of(CORE, GENECORE, PRODUCTION, BIOINDUSTRY, CELL)),
    ARTIFICIAL_LIFE("com.genecore.foundation.artificiallife",
            List.of(CORE, GENECORE, DNA, EXPRESSION, BIOLOGY, ANIMALS)),
    INTEGRATIONS("com.genecore.foundation.integrations", List.of(CORE, GENECORE, PRODUCTION, ARTIFICIAL_LIFE));

    private final String packageRoot;
    private final List<FoundationModule> dependencies;

    FoundationModule(String packageRoot, List<FoundationModule> dependencies) {
        this.packageRoot = packageRoot;
        this.dependencies = List.copyOf(dependencies);
    }

    public String packageRoot() {
        return this.packageRoot;
    }

    public List<FoundationModule> dependencies() {
        return this.dependencies;
    }

    public Set<FoundationModule> transitiveDependencies() {
        EnumSet<FoundationModule> result = EnumSet.noneOf(FoundationModule.class);
        for (FoundationModule dep : this.dependencies) {
            result.add(dep);
            result.addAll(dep.transitiveDependencies());
        }
        result.remove(this);
        return result;
    }

    public static FoundationModule byName(String name) {
        for (FoundationModule module : values()) {
            if (module.name().equalsIgnoreCase(name)) {
                return module;
            }
        }
        return null;
    }
}
