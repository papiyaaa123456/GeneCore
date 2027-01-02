package com.genecore.foundation.phenotype;

import java.util.List;
import java.util.Set;

/** Immutable, host-adapted appearance result consumed by every renderer adapter and preview. */
public record ResolvedAppearance(int schemaVersion, String speciesId, String adapterId, int adapterVersion,
        List<String> expressedTraits, List<String> suppressedTraits, Set<String> capabilities,
        Set<String> flags, List<ResolvedAppearanceLayer> layers, int primaryColor, int accentColor,
        int glowColor, float bodyScale, float scaleX, float scaleY, float scaleZ,
        List<PhenotypeDiagnostic> diagnostics) {

    public ResolvedAppearance {
        schemaVersion = schemaVersion <= 0 ? PhenotypeVersions.PHENOTYPE_SCHEMA : schemaVersion;
        speciesId = speciesId == null ? "" : speciesId;
        adapterId = adapterId == null ? "" : adapterId;
        expressedTraits = expressedTraits == null ? List.of() : List.copyOf(expressedTraits);
        suppressedTraits = suppressedTraits == null ? List.of() : List.copyOf(suppressedTraits);
        capabilities = capabilities == null ? Set.of() : Set.copyOf(capabilities);
        flags = flags == null ? Set.of() : Set.copyOf(flags);
        layers = layers == null ? List.of() : List.copyOf(layers);
        diagnostics = diagnostics == null ? List.of() : List.copyOf(diagnostics);
    }

    public boolean hasTrait(String traitId) {
        return traitId != null && this.expressedTraits.contains(traitId);
    }

    public boolean hasFlag(String flag) {
        return flag != null && this.flags.contains(flag);
    }

    public boolean hasCapability(String capability) {
        return capability != null && this.capabilities.contains(capability);
    }

    public List<ResolvedAppearanceLayer> layersOfType(String renderType) {
        return this.layers.stream().filter(layer -> layer.renderType().equalsIgnoreCase(renderType)).toList();
    }

    /** Highest-priority skin texture selected by the species adapter, or null for the vanilla skin. */
    public String skinTexture() {
        ResolvedAppearanceLayer best = null;
        for (ResolvedAppearanceLayer layer : this.layers) {
            if (layer.isSkin() && (best == null || layer.priority() > best.priority())) {
                best = layer;
            }
        }
        return best == null || best.textureKey().isEmpty() ? null : best.textureKey();
    }

    public boolean isEmpty() {
        return this.expressedTraits.isEmpty() && this.layers.isEmpty();
    }
}
