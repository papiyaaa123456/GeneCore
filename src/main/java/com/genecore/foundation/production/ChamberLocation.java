package com.genecore.foundation.production;

/**
 * Stable address of a production chamber: dimension id + block coordinates. Pure data so the
 * hosting registry can be persisted and unit-tested without a Minecraft world.
 */
public record ChamberLocation(String dimension, int x, int y, int z) {
    public static final String DEFAULT_DIMENSION = "minecraft:overworld";

    public ChamberLocation {
        dimension = dimension == null || dimension.isBlank() ? DEFAULT_DIMENSION : dimension.trim();
    }

    public static ChamberLocation of(String dimension, int x, int y, int z) {
        return new ChamberLocation(dimension, x, y, z);
    }

    /** Compact map key, e.g. {@code minecraft:overworld|12|64|-30}. */
    public String key() {
        return this.dimension + "|" + this.x + "|" + this.y + "|" + this.z;
    }

    /** Parses the {@link #key()} form {@code <dimension>|x|y|z}; returns null for malformed input. */
    public static ChamberLocation fromKey(String key) {
        if (key == null) {
            return null;
        }
        String[] parts = key.split("\\|");
        if (parts.length < 4) {
            return null;
        }
        int n = parts.length;
        try {
            String dimension = String.join("|", java.util.Arrays.copyOfRange(parts, 0, n - 3));
            return new ChamberLocation(dimension, Integer.parseInt(parts[n - 3].trim()),
                    Integer.parseInt(parts[n - 2].trim()), Integer.parseInt(parts[n - 1].trim()));
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    /** Encodes this location in the map-key form used by the hosting index codec. */
    public String toEncodedKey() {
        return this.dimension + "|" + this.x + "," + this.y + "," + this.z;
    }

    public static ChamberLocation decodeKey(String key) {
        if (key == null) {
            return null;
        }
        int sep = key.lastIndexOf('|');
        if (sep <= 0) {
            return null;
        }
        String dimension = key.substring(0, sep);
        String[] coords = key.substring(sep + 1).split(",");
        if (coords.length != 3) {
            return null;
        }
        try {
            return new ChamberLocation(dimension, Integer.parseInt(coords[0].trim()),
                    Integer.parseInt(coords[1].trim()), Integer.parseInt(coords[2].trim()));
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
