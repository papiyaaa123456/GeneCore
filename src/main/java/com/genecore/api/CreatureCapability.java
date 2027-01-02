package com.genecore.api;

import java.util.Locale;

/**
 * Stage 06 namespaced creature capability identity. Capabilities are open data keys rather than a
 * closed enum so addons can declare custom capabilities and inheritance/conflict rules.
 */
public record CreatureCapability(String id) {
    public CreatureCapability {
        id = normalize(id);
    }

    public static CreatureCapability of(String id) {
        return new CreatureCapability(id);
    }

    public static String normalize(String raw) {
        String value = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        int colon = value.indexOf(':');
        if (colon <= 0 || colon == value.length() - 1 || value.indexOf(':', colon + 1) >= 0) {
            throw new IllegalArgumentException("creature capability id must be namespace:path: " + raw);
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (!(Character.isLetterOrDigit(c) || c == ':' || c == '_' || c == '-' || c == '.' || c == '/')) {
                throw new IllegalArgumentException("invalid creature capability id: " + raw);
            }
        }
        return value;
    }
}
