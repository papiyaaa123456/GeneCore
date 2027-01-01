package com.genecore.compat;

import java.util.Locale;

/** Central compatibility classification for two genes carried by the same organism. */
public enum GeneCompatibility {
    COMPATIBLE("compatible", 0xFF7DF0BE),
    CONFLICT("conflict", 0xFFE06B6B),
    NEUTRAL("neutral", 0xFF9FB4C8);

    private final String key;
    private final int color;

    GeneCompatibility(String key, int color) {
        this.key = key;
        this.color = color;
    }

    public String key() {
        return this.key;
    }

    public String translationKey() {
        return "gui.genecore.compatibility." + this.key;
    }

    public String descriptionKey() {
        return "gui.genecore.compatibility." + this.key + ".desc";
    }

    public int color() {
        return this.color;
    }

    public String shortLabelKey() {
        return "gui.genecore.compatibility.short." + this.key;
    }

    public static GeneCompatibility byKey(String raw) {
        if (raw != null) {
            for (GeneCompatibility value : values()) {
                if (value.key.equals(raw.toLowerCase(Locale.ROOT))) {
                    return value;
                }
            }
        }
        return NEUTRAL;
    }
}
