package com.genecore.api;

import com.genecore.api.ValidationResult;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.UnaryOperator;

public record ConfigSchemaSpec(String schemaId, int version, List<EntrySpec> entries, List<Migration> migrations) {
    public ConfigSchemaSpec {
        schemaId = schemaId == null ? "" : schemaId.trim();
        version = Math.max(1, version);
        entries = entries == null ? List.of() : List.copyOf(entries);
        migrations = migrations == null ? List.of() : List.copyOf(migrations);
    }

    public Map<String, String> migrate(int fromVersion, Map<String, String> values) {
        LinkedHashMap<String, String> current = values == null ? new LinkedHashMap<String, String>() : new LinkedHashMap<String, String>(values);
        int version = fromVersion;
        int guard = 0;
        while (version < this.version && guard++ < 64) {
            Migration step = null;
            for (Migration candidate : this.migrations) {
                if (candidate.fromVersion() != version || candidate.toVersion() <= version || candidate.toVersion() > this.version) continue;
                step = candidate;
                break;
            }
            if (step == null) break;
            LinkedHashMap<String, String> next = step.transform() == null ? current
                    : new LinkedHashMap<String, String>(step.transform().apply(current));
            current = next == null ? new LinkedHashMap<String, String>() : new LinkedHashMap<String, String>(next);
            version = step.toVersion();
        }
        return current;
    }

    public ValidationResult validateRaw(EntrySpec entry, String raw) {
        String value;
        if (entry == null) {
            return ValidationResult.fail("UNKNOWN_CONFIG_ENTRY", "entry is null");
        }
        String string = value = raw == null ? "" : raw.trim();
        if (entry.coreMechanic() && ConfigSchemaSpec.isDisablingValue(value)) {
            return ValidationResult.fail("CORE_MECHANIC_PROTECTED", "config " + entry.key() + " protects a core GeneCore mechanic and cannot be disabled");
        }
        try {
            switch (entry.type().ordinal()) {
                case 0: {
                    if (value.equalsIgnoreCase("true") || value.equalsIgnoreCase("false")) break;
                    return ValidationResult.fail("INVALID_BOOLEAN", entry.key() + " expects true/false");
                }
                case 1: {
                    long parsed = Long.parseLong(value);
                    if ((double)parsed < entry.min() || (double)parsed > entry.max()) {
                        return ValidationResult.fail("OUT_OF_RANGE", entry.key() + " must be within [" + entry.min() + ", " + entry.max() + "]");
                    }
                    break;
                }
                case 2: {
                    double parsed = Double.parseDouble(value);
                    if (!Double.isFinite(parsed) || parsed < entry.min() || parsed > entry.max()) {
                        return ValidationResult.fail("OUT_OF_RANGE", entry.key() + " must be within [" + entry.min() + ", " + entry.max() + "]");
                    }
                    break;
                }
                case 3: {
                    if (value.length() <= 4096) break;
                    return ValidationResult.fail("VALUE_TOO_LONG", entry.key() + " is too long");
                }
            }
        }
        catch (NumberFormatException ex) {
            return ValidationResult.fail("INVALID_NUMBER", entry.key() + " expects a numeric value");
        }
        return ValidationResult.OK;
    }

    private static boolean isDisablingValue(String value) {
        String v = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        return v.equals("false") || v.equals("0") || v.equals("off") || v.equals("disabled") || v.equals("none") || v.equals("0.0");
    }

    public static Builder builder(String schemaId, int version) {
        return new Builder(schemaId, version);
    }

    public record Migration(int fromVersion, int toVersion, String description, UnaryOperator<Map<String, String>> transform) {
        public Migration {
            description = description == null ? "" : description;
        }
    }

    public record EntrySpec(String key, ValueType type, String defaultValue, double min, double max, String description, boolean coreMechanic) {
        public EntrySpec {
            key = key == null ? "" : key.trim();
            type = type == null ? ValueType.STRING : type;
            defaultValue = defaultValue == null ? "" : defaultValue;
            description = description == null ? "" : description;
        }
    }

    public static enum ValueType {
        BOOLEAN,
        INTEGER,
        DOUBLE,
        STRING;

    }

    public static final class Builder {
        private final String schemaId;
        private final int version;
        private final List<EntrySpec> entries = new ArrayList<EntrySpec>();
        private final List<Migration> migrations = new ArrayList<Migration>();

        private Builder(String schemaId, int version) {
            this.schemaId = schemaId;
            this.version = version;
        }

        public Builder entry(String key, ValueType type, String defaultValue, double min, double max, String description, boolean coreMechanic) {
            this.entries.add(new EntrySpec(key, type, defaultValue, min, max, description, coreMechanic));
            return this;
        }

        public Builder bool(String key, boolean defaultValue, String description, boolean coreMechanic) {
            return this.entry(key, ValueType.BOOLEAN, Boolean.toString(defaultValue), 0.0, 1.0, description, coreMechanic);
        }

        public Builder integer(String key, int defaultValue, int min, int max, String description) {
            return this.entry(key, ValueType.INTEGER, Integer.toString(defaultValue), min, max, description, false);
        }

        public Builder decimal(String key, double defaultValue, double min, double max, String description) {
            return this.entry(key, ValueType.DOUBLE, Double.toString(defaultValue), min, max, description, false);
        }

        public Builder migration(int fromVersion, int toVersion, String description, UnaryOperator<Map<String, String>> transform) {
            this.migrations.add(new Migration(fromVersion, toVersion, description, transform));
            return this;
        }

        public ConfigSchemaSpec build() {
            return new ConfigSchemaSpec(this.schemaId, this.version, this.entries, this.migrations);
        }
    }
}

