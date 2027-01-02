package com.genecore.foundation.phenotype;

import java.util.List;
import java.util.Set;

/**
 * Species appearance adapter declaration: the host's supported visual capabilities, palette
 * defaults, derived layers (for example species skin variants) and derived flags.
 */
public record SpeciesAppearanceAdapterSpec(String entityTypeId, int version, Set<String> capabilities,
        int palettePrimary, int paletteAccent, int paletteGlow, List<DerivedRule> derivedRules) {

    public static final String FALLBACK_ID = "genecore:fallback";

    public record DerivedRule(String whenTrait, String flag, AppearanceLayerSpec layer) {
        public DerivedRule {
            whenTrait = whenTrait == null ? "" : whenTrait.trim().toLowerCase(java.util.Locale.ROOT);
            flag = flag == null ? "" : flag.trim();
        }
    }

    public SpeciesAppearanceAdapterSpec {
        entityTypeId = entityTypeId == null ? "" : entityTypeId.trim();
        if (entityTypeId.isEmpty()) {
            throw new IllegalArgumentException("adapter entity type id must not be blank");
        }
        version = Math.max(1, version);
        capabilities = capabilities == null ? Set.of() : Set.copyOf(capabilities);
        derivedRules = derivedRules == null ? List.of() : List.copyOf(derivedRules);
    }

    public static DerivedRule deriveFlag(String whenTrait, String flag) {
        return new DerivedRule(whenTrait, flag, null);
    }

    public static DerivedRule deriveLayer(String whenTrait, AppearanceLayerSpec layer) {
        return new DerivedRule(whenTrait, "", layer);
    }

    public boolean supports(String capability) {
        return "skin".equals(capability) || this.capabilities.contains(capability);
    }

    public static SpeciesAppearanceAdapterSpec fallback() {
        return new SpeciesAppearanceAdapterSpec(FALLBACK_ID, 1,
                Set.of(AppearanceLayerSpec.CAP_SCALE, AppearanceLayerSpec.CAP_TINT,
                        AppearanceLayerSpec.CAP_ACCESSORY),
                0xFF7DE3FF, 0xFF38BDF8, 0xFFB8F5FF, List.of());
    }
}
