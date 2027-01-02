package com.genecore.foundation.phenotype;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Declarative appearance trait registration. Genes refer to trait ids; the trait definition owns
 * layers, palette overrides, legacy visual flags and scaling rules. Adding a new appearance gene
 * therefore never requires editing the renderer for an existing host.
 */
public record AppearanceTraitSpec(String id, int priority, int paletteOrder, Set<String> capabilities,
        Set<String> excludes, List<AppearanceLayerSpec> layers, Set<String> flags,
        int primaryColor, int accentColor, int glowColor, int auraColor, boolean auraEmissive,
        String scaleRule, String descriptionKey) {

    public AppearanceTraitSpec {
        id = id == null ? "" : id.trim().toLowerCase(Locale.ROOT);
        if (id.isEmpty()) {
            throw new IllegalArgumentException("appearance trait id must not be blank");
        }
        capabilities = capabilities == null ? Set.of() : Set.copyOf(capabilities);
        excludes = excludes == null ? Set.of() : Set.copyOf(excludes);
        layers = layers == null ? List.of() : List.copyOf(layers);
        flags = flags == null ? Set.of() : Set.copyOf(flags);
        scaleRule = scaleRule == null ? "" : scaleRule.trim().toLowerCase(Locale.ROOT);
        descriptionKey = descriptionKey == null || descriptionKey.isBlank()
                ? "trait.genecore." + id.replace(':', '.') : descriptionKey;
    }

    public static Builder builder(String id) {
        return new Builder(id);
    }

    public static final class Builder {
        private final String id;
        private int priority = 40;
        private int paletteOrder = 0;
        private final Set<String> capabilities = new LinkedHashSet<>();
        private final Set<String> excludes = new LinkedHashSet<>();
        private final List<AppearanceLayerSpec> layers = new ArrayList<>();
        private final Set<String> flags = new LinkedHashSet<>();
        private int primaryColor = 0;
        private int accentColor = 0;
        private int glowColor = 0;
        private int auraColor = 0;
        private boolean auraEmissive = false;
        private String scaleRule = "";
        private String descriptionKey = "";

        private Builder(String id) {
            this.id = id;
        }

        public Builder priority(int value) {
            this.priority = value;
            return this;
        }

        public Builder paletteOrder(int value) {
            this.paletteOrder = value;
            return this;
        }

        public Builder capability(String value) {
            if (value != null && !value.isBlank()) {
                this.capabilities.add(value.trim().toLowerCase(Locale.ROOT));
            }
            return this;
        }

        public Builder excludes(String traitId) {
            if (traitId != null && !traitId.isBlank()) {
                this.excludes.add(traitId.trim().toLowerCase(Locale.ROOT));
            }
            return this;
        }

        public Builder layer(AppearanceLayerSpec layer) {
            if (layer != null) {
                this.layers.add(layer);
                if (!layer.capability().isEmpty() && !"skin".equals(layer.capability())) {
                    this.capabilities.add(layer.capability());
                }
            }
            return this;
        }

        public Builder flag(String... values) {
            for (String value : values) {
                if (value != null && !value.isBlank()) {
                    this.flags.add(value);
                }
            }
            return this;
        }

        public Builder palette(int primary, int accent, int glow) {
            this.primaryColor = primary;
            this.accentColor = accent;
            this.glowColor = glow;
            return this;
        }

        public Builder aura(int argb, boolean emissive) {
            this.auraColor = argb;
            this.auraEmissive = emissive;
            if (argb != 0) {
                this.capabilities.add(emissive ? AppearanceLayerSpec.CAP_GLOW : AppearanceLayerSpec.CAP_TINT);
            }
            return this;
        }

        public Builder scaleRule(String rule) {
            this.scaleRule = rule == null ? "" : rule.trim().toLowerCase(Locale.ROOT);
            if ("slender".equals(this.scaleRule)) {
                this.capabilities.add(AppearanceLayerSpec.CAP_PROPORTION);
            } else if ("giant".equals(this.scaleRule) || "miniature".equals(this.scaleRule)) {
                this.capabilities.add(AppearanceLayerSpec.CAP_SCALE);
            }
            return this;
        }

        public Builder descriptionKey(String key) {
            this.descriptionKey = key == null ? "" : key;
            return this;
        }

        public AppearanceTraitSpec build() {
            return new AppearanceTraitSpec(this.id, this.priority, this.paletteOrder, this.capabilities,
                    this.excludes, this.layers, this.flags, this.primaryColor, this.accentColor, this.glowColor,
                    this.auraColor, this.auraEmissive, this.scaleRule, this.descriptionKey);
        }
    }
}
