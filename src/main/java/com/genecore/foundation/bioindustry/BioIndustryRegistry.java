package com.genecore.foundation.bioindustry;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.genecore.foundation.core.ProductionCapability;
import com.genecore.foundation.gene.GeneDefinition;
import com.genecore.foundation.gene.GeneRegistry;

/**
 * Bio-industry extension registry. Core gene-driven production lines always come from
 * {@link GeneRegistry} definitions; add-on extensions may append extra lines, never replace them.
 */
public final class BioIndustryRegistry {
    private static final BioIndustryRegistry BUILTIN_VIEW = new BioIndustryRegistry();
    private final Map<String, BioIndustryExtension> extensions = new LinkedHashMap<>();
    private final Map<String, ProductionCapability> extraLines = new LinkedHashMap<>();

    public synchronized boolean registerExtension(BioIndustryExtension extension) {
        if (extension == null || extension.id() == null || extension.id().isBlank()
                || this.extensions.containsKey(extension.id())) {
            return false;
        }
        this.extensions.put(extension.id(), extension);
        extension.register(this);
        return true;
    }

    /** Adds an extra production line provided by an add-on; duplicate ids are ignored. */
    public synchronized boolean registerProductionLine(ProductionCapability capability) {
        if (capability == null || capability.id().isBlank() || this.extraLines.containsKey(capability.id())) {
            return false;
        }
        this.extraLines.put(capability.id(), capability);
        return true;
    }

    public synchronized Collection<BioIndustryExtension> extensions() {
        return Collections.unmodifiableList(new ArrayList<>(this.extensions.values()));
    }

    public synchronized List<ProductionCapability> extraProductionLines() {
        return Collections.unmodifiableList(new ArrayList<>(this.extraLines.values()));
    }

    /** All production lines known to the game: gene-defined lines first, then add-on lines. */
    public synchronized List<ProductionCapability> allProductionLines() {
        List<ProductionCapability> result = new ArrayList<>(builtinProductionLines());
        result.addAll(this.extraLines.values());
        return Collections.unmodifiableList(result);
    }

    /** Production lines declared by the fixed gene library (no extension involved). */
    public static List<ProductionCapability> builtinProductionLines() {
        List<ProductionCapability> lines = new ArrayList<>();
        for (GeneDefinition definition : GeneRegistry.all()) {
            lines.addAll(definition.productionCapabilities());
        }
        return Collections.unmodifiableList(lines);
    }

    /** Shared default registry used while no Bio-Industry add-on is installed. */
    public static BioIndustryRegistry builtin() {
        return BUILTIN_VIEW;
    }
}
