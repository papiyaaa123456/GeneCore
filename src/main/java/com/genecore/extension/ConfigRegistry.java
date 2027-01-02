package com.genecore.extension;

import com.genecore.api.ConfigEntryView;
import com.genecore.api.ConfigQuery;
import com.genecore.api.ConfigSchemaSpec;
import com.genecore.api.ContentOrigin;
import com.genecore.api.Diagnostic;
import com.genecore.api.ValidationResult;
import com.genecore.extension.ExtensionPlatform;
import com.genecore.extension.Sourced;
import com.genecore.foundation.extension.ContributionRegistry;
import com.genecore.foundation.extension.ExtensionRegistry;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

public final class ConfigRegistry
implements ConfigQuery {
    private final Map<String, SchemaHolder> schemas = new LinkedHashMap<String, SchemaHolder>();
    private final Map<String, String> schemaContributions = new LinkedHashMap<>();
    private final Map<String, String> schemaExtensions = new LinkedHashMap<>();
    private final List<Diagnostic> conflicts = new ArrayList<Diagnostic>();
    private final List<Diagnostic> validationDiagnostics = new ArrayList<Diagnostic>();

    private boolean active(String schemaId) {
        String contribution = this.schemaContributions.get(schemaId);
        if (contribution != null && !contribution.isEmpty()) {
            return ContributionRegistry.isActive(contribution);
        }
        String extension = this.schemaExtensions.get(schemaId);
        return extension == null || extension.isEmpty() || ExtensionRegistry.isActive(extension);
    }

    public boolean removeExtension(String extensionId) {
        if (extensionId == null || extensionId.isEmpty()) {
            return false;
        }
        boolean changed = false;
        for (String id : new ArrayList<>(this.schemas.keySet())) {
            if (extensionId.equals(this.schemaExtensions.get(id))) {
                this.schemas.remove(id);
                this.schemaContributions.remove(id);
                this.schemaExtensions.remove(id);
                changed = true;
            }
        }
        return changed;
    }

    public synchronized boolean removeContribution(String contributionId) {
        if (contributionId == null || contributionId.isEmpty()) {
            return false;
        }
        boolean changed = false;
        for (String id : new ArrayList<>(this.schemas.keySet())) {
            if (contributionId.equals(this.schemaContributions.get(id))) {
                this.schemas.remove(id);
                this.schemaContributions.remove(id);
                this.schemaExtensions.remove(id);
                changed = true;
            }
        }
        return changed;
    }

    public boolean validate(ConfigSchemaSpec spec, ContentOrigin origin, boolean addon, List<Diagnostic> out) {
        if (spec == null) {
            ConfigRegistry.addError(out, "INVALID_CONFIG_SCHEMA", origin, "config schema is null");
            return false;
        }
        String schemaId = spec.schemaId();
        if (!ExtensionPlatform.isNamespacedId(schemaId) || schemaId.indexOf(46) >= 0) {
            ConfigRegistry.addError(out, "INVALID_CONFIG_SCHEMA_ID", origin, "schema id must be namespace:name without dots: " + schemaId);
            return false;
        }
        String namespace = schemaId.substring(0, schemaId.indexOf(58));
        if (addon && (namespace.equals("genecore") || namespace.equals("minecraft"))) {
            ConfigRegistry.addError(out, "CORE_NAMESPACE_PROTECTED", origin, "addon cannot register config schema in " + namespace);
            return false;
        }
        if (this.schemas.containsKey(schemaId)) {
            // Validation is a pure pre-flight check; only register() records the duplicate conflict.
            ConfigRegistry.addError(out, "DUPLICATE_CONFIG_SCHEMA", origin, "config schema already registered: " + schemaId);
            return false;
        }
        if (spec.entries().isEmpty()) {
            ConfigRegistry.addError(out, "EMPTY_CONFIG_SCHEMA", origin, "config schema has no entries: " + schemaId);
            return false;
        }
        LinkedHashMap<String, ConfigSchemaSpec.EntrySpec> seenEntries = new LinkedHashMap<String, ConfigSchemaSpec.EntrySpec>();
        for (ConfigSchemaSpec.EntrySpec entry : spec.entries()) {
            if (entry == null || !entry.key().matches("[a-z0-9_]+")) {
                ConfigRegistry.addError(out, "INVALID_CONFIG_KEY", origin, "invalid config key: " + (entry == null ? "null" : entry.key()));
                return false;
            }
            if (seenEntries.put(entry.key(), entry) != null) {
                ConfigRegistry.addError(out, "DUPLICATE_CONFIG_KEY", origin, "duplicate config key " + entry.key() + " in " + schemaId);
                return false;
            }
            if (entry.min() > entry.max()) {
                ConfigRegistry.addError(out, "INVALID_CONFIG_RANGE", origin, "min > max for " + entry.key());
                return false;
            }
            ValidationResult defaultCheck = spec.validateRaw(entry, entry.defaultValue());
            if (!defaultCheck.failed()) continue;
            ConfigRegistry.addError(out, "INVALID_CONFIG_DEFAULT", origin, "invalid default for " + entry.key() + ": " + defaultCheck.message());
            return false;
        }
        for (ConfigSchemaSpec.Migration migration : spec.migrations()) {
            if (migration.fromVersion() >= 1 && migration.toVersion() > migration.fromVersion() && migration.toVersion() <= spec.version() && migration.transform() != null) continue;
            ConfigRegistry.addError(out, "INVALID_CONFIG_MIGRATION", origin, "invalid migration on schema " + schemaId);
            return false;
        }
        return true;
    }

    public boolean register(ConfigSchemaSpec spec, ContentOrigin origin, boolean addon, List<Diagnostic> out) {
        return register(spec, origin, addon, out, "", "");
    }

    public boolean register(ConfigSchemaSpec spec, ContentOrigin origin, boolean addon, List<Diagnostic> out,
            String extensionId, String contributionId) {
        if (spec != null && this.schemas.containsKey(spec.schemaId())) {
            this.conflicts.add(Diagnostic.error("DUPLICATE_CONFIG_SCHEMA",
                    origin == null ? "config" : origin.id(), spec.schemaId()));
        }
        if (!this.validate(spec, origin, addon, out)) {
            return false;
        }
        this.schemas.put(spec.schemaId(), new SchemaHolder(spec, origin == null ? ContentOrigin.coreOrigin() : origin));
        if (extensionId != null && !extensionId.isBlank()) {
            this.schemaExtensions.put(spec.schemaId(), extensionId);
        }
        if (contributionId != null && !contributionId.isBlank()) {
            this.schemaContributions.put(spec.schemaId(), contributionId);
        }
        return true;
    }

    private static void addError(List<Diagnostic> out, String code, ContentOrigin origin, String message) {
        if (out != null) {
            out.add(Diagnostic.error(code, origin == null ? "config" : origin.id(), message));
        }
    }

    public void clear() {
        this.schemas.clear();
        this.schemaContributions.clear();
        this.schemaExtensions.clear();
        this.conflicts.clear();
        this.validationDiagnostics.clear();
    }

    /** Package-private snapshot used by {@link ExtensionPlatform} to roll back a failed commit batch. */
    static final class Snapshot {
        final Map<String, SchemaHolder> schemas = new LinkedHashMap<>();
        final Map<String, String> schemaContributions = new LinkedHashMap<>();
        final Map<String, String> schemaExtensions = new LinkedHashMap<>();
        final List<Diagnostic> conflicts = new ArrayList<>();
        final List<Diagnostic> validationDiagnostics = new ArrayList<>();

        Snapshot(Map<String, SchemaHolder> schemas, Map<String, String> schemaContributions,
                Map<String, String> schemaExtensions, List<Diagnostic> conflicts,
                List<Diagnostic> validationDiagnostics) {
            for (Map.Entry<String, SchemaHolder> entry : schemas.entrySet()) {
                SchemaHolder source = entry.getValue();
                SchemaHolder copy = new SchemaHolder(source.spec, source.origin);
                copy.values.clear();
                copy.values.putAll(source.values);
                this.schemas.put(entry.getKey(), copy);
            }
            this.schemaContributions.putAll(schemaContributions);
            this.schemaExtensions.putAll(schemaExtensions);
            this.conflicts.addAll(conflicts);
            this.validationDiagnostics.addAll(validationDiagnostics);
        }
    }

    Snapshot snapshotState() {
        return new Snapshot(this.schemas, this.schemaContributions, this.schemaExtensions,
                this.conflicts, this.validationDiagnostics);
    }

    void restoreState(Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        this.clear();
        for (Map.Entry<String, SchemaHolder> entry : snapshot.schemas.entrySet()) {
            SchemaHolder source = entry.getValue();
            SchemaHolder copy = new SchemaHolder(source.spec, source.origin);
            copy.values.clear();
            copy.values.putAll(source.values);
            this.schemas.put(entry.getKey(), copy);
        }
        this.schemaContributions.putAll(snapshot.schemaContributions);
        this.schemaExtensions.putAll(snapshot.schemaExtensions);
        this.conflicts.addAll(snapshot.conflicts);
        this.validationDiagnostics.addAll(snapshot.validationDiagnostics);
    }

    private String fullKey(String schemaId, String key) {
        return schemaId + "." + key;
    }

    private SchemaHolder findSchema(String fullKey) {
        if (fullKey == null) {
            return null;
        }
        int dot = fullKey.indexOf(46);
        if (dot <= 0) {
            return null;
        }
        String schemaId = fullKey.substring(0, dot);
        return active(schemaId) ? this.schemas.get(schemaId) : null;
    }

    @Override
    public List<ConfigEntryView> all() {
        ArrayList<ConfigEntryView> views = new ArrayList<ConfigEntryView>();
        for (Map.Entry<String, SchemaHolder> entry : this.schemas.entrySet()) {
            if (!active(entry.getKey())) {
                continue;
            }
            SchemaHolder holder = entry.getValue();
            for (ConfigSchemaSpec.EntrySpec specEntry : holder.spec.entries()) {
                views.add(this.view(holder, specEntry));
            }
        }
        return Collections.unmodifiableList(views);
    }

    private ConfigEntryView view(SchemaHolder holder, ConfigSchemaSpec.EntrySpec entry) {
        String value = holder.values.getOrDefault(entry.key(), entry.defaultValue());
        return new ConfigEntryView(this.fullKey(holder.spec.schemaId(), entry.key()), holder.spec.schemaId(), entry.key(), entry.type().name().toLowerCase(Locale.ROOT), value, entry.defaultValue(), entry.min(), entry.max(), entry.description(), holder.spec.version(), entry.coreMechanic(), holder.origin);
    }

    @Override
    public List<ConfigEntryView> search(String keyword) {
        String needle;
        String string = needle = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        if (needle.isEmpty()) {
            return this.all();
        }
        ArrayList<ConfigEntryView> result = new ArrayList<ConfigEntryView>();
        for (ConfigEntryView view : this.all()) {
            String haystack = (view.fullKey() + " " + view.description() + " " + view.origin().id() + " " + view.origin().name()).toLowerCase(Locale.ROOT);
            if (!haystack.contains(needle)) continue;
            result.add(view);
        }
        return Collections.unmodifiableList(result);
    }

    private ConfigSchemaSpec.EntrySpec findEntry(String fullKey) {
        if (fullKey == null) {
            return null;
        }
        int dot = fullKey.indexOf(46);
        if (dot <= 0 || dot + 1 >= fullKey.length()) {
            return null;
        }
        String schemaId = fullKey.substring(0, dot);
        if (!active(schemaId)) {
            return null;
        }
        SchemaHolder holder = this.schemas.get(schemaId);
        if (holder == null) {
            return null;
        }
        String key = fullKey.substring(dot + 1);
        for (ConfigSchemaSpec.EntrySpec entry : holder.spec.entries()) {
            if (!entry.key().equals(key)) continue;
            return entry;
        }
        return null;
    }

    @Override
    public Optional<ConfigEntryView> find(String fullKey) {
        SchemaHolder holder = this.findSchema(fullKey);
        ConfigSchemaSpec.EntrySpec entry = this.findEntry(fullKey);
        if (holder == null || entry == null) {
            return Optional.empty();
        }
        return Optional.of(this.view(holder, entry));
    }

    @Override
    public ValidationResult setValue(String fullKey, String value) {
        SchemaHolder holder = this.findSchema(fullKey);
        ConfigSchemaSpec.EntrySpec entry = this.findEntry(fullKey);
        if (holder == null || entry == null) {
            return ValidationResult.fail("UNKNOWN_CONFIG_ENTRY", "unknown config entry: " + fullKey);
        }
        ValidationResult check = holder.spec.validateRaw(entry, value);
        if (check.failed()) {
            return check;
        }
        holder.values.put(entry.key(), value == null ? "" : value.trim());
        return ValidationResult.OK;
    }

    @Override
    public ValidationResult resetValue(String fullKey) {
        SchemaHolder holder = this.findSchema(fullKey);
        ConfigSchemaSpec.EntrySpec entry = this.findEntry(fullKey);
        if (holder == null || entry == null) {
            return ValidationResult.fail("UNKNOWN_CONFIG_ENTRY", "unknown config entry: " + fullKey);
        }
        holder.values.put(entry.key(), entry.defaultValue());
        return ValidationResult.OK;
    }

    @Override
    public List<Diagnostic> conflicts() {
        return Collections.unmodifiableList(new ArrayList<Diagnostic>(this.conflicts));
    }

    @Override
    public List<Diagnostic> validateAll() {
        this.validationDiagnostics.clear();
        for (Map.Entry<String, SchemaHolder> mapEntry : this.schemas.entrySet()) {
            if (!active(mapEntry.getKey())) {
                continue;
            }
            SchemaHolder holder = mapEntry.getValue();
            for (ConfigSchemaSpec.EntrySpec entry : holder.spec.entries()) {
                ValidationResult check = holder.spec.validateRaw(entry, holder.values.get(entry.key()));
                if (!check.failed()) continue;
                this.validationDiagnostics.add(Diagnostic.error(check.code(), holder.spec.schemaId(), this.fullKey(holder.spec.schemaId(), entry.key()) + ": " + check.message()));
            }
        }
        return Collections.unmodifiableList(new ArrayList<Diagnostic>(this.validationDiagnostics));
    }

    @Override
    public JsonObject exportValues() {
        JsonObject root = new JsonObject();
        for (Map.Entry<String, SchemaHolder> mapEntry : this.schemas.entrySet()) {
            if (!active(mapEntry.getKey())) {
                continue;
            }
            SchemaHolder holder = mapEntry.getValue();
            JsonObject schema = new JsonObject();
            schema.addProperty("version", holder.spec.version());
            JsonObject values = new JsonObject();
            for (ConfigSchemaSpec.EntrySpec entry : holder.spec.entries()) {
                values.addProperty(entry.key(), holder.values.getOrDefault(entry.key(), entry.defaultValue()));
            }
            schema.add("values", values);
            root.add(holder.spec.schemaId(), schema);
        }
        return root;
    }

    @Override
    public int importValues(JsonObject root) {
        if (root == null) {
            return 0;
        }
        int importedSchemas = 0;
        for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
            int version;
            SchemaHolder holder = this.schemas.get(entry.getKey());
            if (holder == null || !active(entry.getKey()) || !entry.getValue().isJsonObject()) continue;
            JsonObject schemaObject = entry.getValue().getAsJsonObject();
            int n = version = schemaObject.has("version") && schemaObject.get("version").isJsonPrimitive() ? schemaObject.get("version").getAsInt() : holder.spec.version();
            if (version > holder.spec.version()) {
                this.validationDiagnostics.add(Diagnostic.error("CONFIG_VERSION_TOO_NEW", holder.spec.schemaId(), "saved version " + version + " > supported " + holder.spec.version()));
                continue;
            }
            LinkedHashMap<String, String> rawValues = new LinkedHashMap<String, String>();
            if (schemaObject.has("values") && schemaObject.get("values").isJsonObject()) {
                for (Map.Entry<String, JsonElement> valueEntry : schemaObject.getAsJsonObject("values").entrySet()) {
                    if (!valueEntry.getValue().isJsonPrimitive()) continue;
                    rawValues.put(valueEntry.getKey(), valueEntry.getValue().getAsString());
                }
            }
            LinkedHashMap<String, String> migrated = new LinkedHashMap<String, String>(version < holder.spec.version() ? holder.spec.migrate(version, rawValues) : rawValues);
            boolean applied = true;
            for (ConfigSchemaSpec.EntrySpec specEntry : holder.spec.entries()) {
                if (!migrated.containsKey(specEntry.key())) continue;
                ValidationResult check = holder.spec.validateRaw(specEntry, (String)migrated.get(specEntry.key()));
                if (check.failed()) {
                    applied = false;
                    this.validationDiagnostics.add(Diagnostic.error(check.code(), holder.spec.schemaId(), "import rejected for " + specEntry.key() + ": " + check.message()));
                    break;
                }
                holder.values.put(specEntry.key(), ((String)migrated.get(specEntry.key())).trim());
            }
            if (!applied) continue;
            ++importedSchemas;
        }
        return importedSchemas;
    }

    public Map<String, Sourced<ConfigSchemaSpec>> schemas() {
        LinkedHashMap<String, Sourced<ConfigSchemaSpec>> result = new LinkedHashMap<String, Sourced<ConfigSchemaSpec>>();
        for (Map.Entry<String, SchemaHolder> entry : this.schemas.entrySet()) {
            if (active(entry.getKey())) {
                result.put(entry.getKey(), new Sourced<ConfigSchemaSpec>(entry.getValue().spec, entry.getValue().origin));
            }
        }
        return Collections.unmodifiableMap(result);
    }

    private static final class SchemaHolder {
        final ConfigSchemaSpec spec;
        final ContentOrigin origin;
        final Map<String, String> values = new LinkedHashMap<String, String>();

        SchemaHolder(ConfigSchemaSpec spec, ContentOrigin origin) {
            this.spec = spec;
            this.origin = origin;
            for (ConfigSchemaSpec.EntrySpec entry : spec.entries()) {
                this.values.put(entry.key(), entry.defaultValue());
            }
        }
    }
}

