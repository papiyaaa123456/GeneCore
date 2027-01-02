package com.genecore.extension;

import com.genecore.api.ContentOrigin;
import com.genecore.api.DataService;
import com.genecore.api.Diagnostic;
import com.genecore.api.ExtensionDataType;
import com.genecore.api.ValidationResult;
import com.genecore.extension.Sourced;
import com.genecore.foundation.extension.ContributionRegistry;
import com.genecore.foundation.extension.ExtensionRegistry;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class DataTypeRuntime
implements DataService {
    private final Map<String, Entry> types = new LinkedHashMap<String, Entry>();
    private final Map<String, Map<String, Object>> values = new LinkedHashMap<String, Map<String, Object>>();
    private final List<String> importErrors = new ArrayList<String>();
    private final Map<String, String> contributions = new LinkedHashMap<>();
    private final Map<String, String> extensions = new LinkedHashMap<>();

    public boolean register(ExtensionDataType<?> type, ContentOrigin origin, List<Diagnostic> out) {
        return register(type, origin, out, "", "");
    }

    public boolean register(ExtensionDataType<?> type, ContentOrigin origin, List<Diagnostic> out,
            String extensionId, String contributionId) {
        if (type == null || type.id() == null || type.id().isBlank()) {
            if (out != null) {
                out.add(Diagnostic.error("INVALID_DATA_TYPE", origin == null ? "data" : origin.id(), "data type is null or blank"));
            }
            return false;
        }
        if (type.currentVersion() < 1) {
            if (out != null) {
                out.add(Diagnostic.error("INVALID_DATA_VERSION", origin == null ? "data" : origin.id(), "data type " + type.id() + " version must be >= 1"));
            }
            return false;
        }
        if (this.types.containsKey(type.id())) {
            if (out != null) {
                out.add(Diagnostic.error("DUPLICATE_DATA_TYPE", origin == null ? "data" : origin.id(), "data type already registered: " + type.id()));
            }
            return false;
        }
        this.types.put(type.id(), new Entry(type, origin == null ? ContentOrigin.coreOrigin() : origin));
        this.values.put(type.id(), new LinkedHashMap());
        if (extensionId != null && !extensionId.isBlank()) {
            this.extensions.put(type.id(), extensionId);
        }
        if (contributionId != null && !contributionId.isBlank()) {
            this.contributions.put(type.id(), contributionId);
        }
        return true;
    }

    private boolean active(String typeId) {
        String contribution = this.contributions.get(typeId);
        if (contribution != null && !contribution.isEmpty()) {
            return ContributionRegistry.isActive(contribution);
        }
        String extension = this.extensions.get(typeId);
        return extension == null || extension.isEmpty() || ExtensionRegistry.isActive(extension);
    }

    public boolean removeExtension(String extensionId) {
        if (extensionId == null || extensionId.isEmpty()) {
            return false;
        }
        boolean changed = false;
        for (String id : new ArrayList<>(this.types.keySet())) {
            if (extensionId.equals(this.extensions.get(id))) {
                this.types.remove(id);
                this.values.remove(id);
                this.contributions.remove(id);
                this.extensions.remove(id);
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
        for (String id : new ArrayList<>(this.types.keySet())) {
            if (contributionId.equals(this.contributions.get(id))) {
                this.types.remove(id);
                this.values.remove(id);
                this.contributions.remove(id);
                this.extensions.remove(id);
                changed = true;
            }
        }
        return changed;
    }

    public void clear() {
        this.types.clear();
        this.values.clear();
        this.importErrors.clear();
        this.contributions.clear();
        this.extensions.clear();
    }

    /** Package-private snapshot used by {@link ExtensionPlatform} to roll back a failed commit batch. */
    static final class Snapshot {
        final Map<String, Entry> types;
        final Map<String, Map<String, Object>> values;
        final List<String> importErrors;
        final Map<String, String> contributions;
        final Map<String, String> extensions;

        Snapshot(Map<String, Entry> types, Map<String, Map<String, Object>> values, List<String> importErrors,
                Map<String, String> contributions, Map<String, String> extensions) {
            this.types = new LinkedHashMap<>(types);
            this.values = new LinkedHashMap<>();
            for (Map.Entry<String, Map<String, Object>> entry : values.entrySet()) {
                this.values.put(entry.getKey(), new LinkedHashMap<>(entry.getValue()));
            }
            this.importErrors = new ArrayList<>(importErrors);
            this.contributions = new LinkedHashMap<>(contributions);
            this.extensions = new LinkedHashMap<>(extensions);
        }
    }

    Snapshot snapshotState() {
        return new Snapshot(this.types, this.values, this.importErrors, this.contributions, this.extensions);
    }

    void restoreState(Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        this.clear();
        this.types.putAll(snapshot.types);
        for (Map.Entry<String, Map<String, Object>> entry : snapshot.values.entrySet()) {
            this.values.put(entry.getKey(), new LinkedHashMap<>(entry.getValue()));
        }
        this.importErrors.addAll(snapshot.importErrors);
        this.contributions.putAll(snapshot.contributions);
        this.extensions.putAll(snapshot.extensions);
    }

    private ExtensionDataType<?> lookup(String typeId) {
        if (!active(typeId)) {
            return null;
        }
        Entry entry = this.types.get(typeId);
        return entry == null ? null : entry.type;
    }

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public <T> ValidationResult put(String typeId, String key, T value) {
        ExtensionDataType type = this.lookup(typeId);
        if (type == null) {
            return ValidationResult.fail("UNKNOWN_DATA_TYPE", "unknown data type: " + typeId);
        }
        if (key == null || key.isBlank()) {
            return ValidationResult.fail("INVALID_DATA_KEY", "data key is blank");
        }
        try {
            ValidationResult check = type.validate(value);
            if (check == null || check.failed()) {
                return check == null ? ValidationResult.fail("INVALID_DATA", "validation returned null") : check;
            }
            JsonObject payload = type.encode(value);
            if (payload == null) {
                return ValidationResult.fail("ENCODE_FAILED", "encoder returned null for " + typeId);
            }
            this.values.computeIfAbsent(typeId, ignored -> new LinkedHashMap()).put(key, value);
            return ValidationResult.OK;
        }
        catch (RuntimeException ex) {
            return ValidationResult.fail("DATA_ERROR", typeId + ": " + ex.getClass().getSimpleName() + ": " + ex.getMessage());
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> Optional<T> get(String typeId, String key) {
        if (!active(typeId)) {
            return Optional.empty();
        }
        Map<String, Object> map = this.values.get(typeId);
        if (map == null || key == null) {
            return Optional.empty();
        }
        Object value = map.get(key);
        if (value == null) {
            return Optional.empty();
        }
        try {
            return Optional.of((T) value);
        }
        catch (ClassCastException ex) {
            return Optional.empty();
        }
    }

    @Override
    public boolean remove(String typeId, String key) {
        if (!active(typeId)) {
            return false;
        }
        Map<String, Object> map = this.values.get(typeId);
        return map != null && map.remove(key) != null;
    }

    @Override
    public List<String> keys(String typeId) {
        if (!active(typeId)) {
            return List.of();
        }
        Map<String, Object> map = this.values.get(typeId);
        return map == null ? List.of() : Collections.unmodifiableList(new ArrayList<String>(map.keySet()));
    }

    @Override
    public Optional<Integer> storedVersion(String typeId, String key) {
        return this.get(typeId, key).isPresent() && this.types.containsKey(typeId) ? Optional.of(this.types.get((Object)typeId).type.currentVersion()) : Optional.empty();
    }

    @Override
    public JsonObject exportData() {
        JsonObject root = new JsonObject();
        for (Map.Entry<String, Entry> typeEntry : this.types.entrySet()) {
            if (!active(typeEntry.getKey())) {
                continue;
            }
            Map<String, Object> map = this.values.get(typeEntry.getKey());
            if (map == null || map.isEmpty()) continue;
            JsonObject typeObject = new JsonObject();
            ExtensionDataType<?> type = typeEntry.getValue().type;
            for (Map.Entry<String, Object> valueEntry : map.entrySet()) {
                JsonObject envelope = new JsonObject();
                envelope.addProperty("version", type.currentVersion());
                envelope.add("payload", DataTypeRuntime.encodeRaw(type, valueEntry.getValue()));
                typeObject.add(valueEntry.getKey(), envelope);
            }
            root.add(typeEntry.getKey(), typeObject);
        }
        JsonObject wrapper = new JsonObject();
        wrapper.addProperty("format_version", 1);
        wrapper.add("data", root);
        return wrapper;
    }

    private static JsonObject encodeRaw(ExtensionDataType type, Object value) {
        return type.encode(value);
    }

    @Override
    public DataService.ImportResult importData(JsonObject root) {
        this.importErrors.clear();
        if (root == null || !root.has("data") || !root.get("data").isJsonObject()) {
            return new DataService.ImportResult(0, 0, 0, List.of("missing data object"));
        }
        int loaded = 0;
        int migrated = 0;
        int skipped = 0;
        JsonObject data = root.getAsJsonObject("data");
        for (Map.Entry<String, JsonElement> typeEntry : data.entrySet()) {
            String typeId = typeEntry.getKey();
            Entry entry = this.types.get(typeId);
            if (entry == null || !active(typeId) || !typeEntry.getValue().isJsonObject()) {
                ++skipped;
                this.importErrors.add("unknown data type: " + typeId);
                continue;
            }
            ExtensionDataType<?> type = entry.type;
            for (Map.Entry<String, JsonElement> keyEntry : typeEntry.getValue().getAsJsonObject().entrySet()) {
                int version;
                if (!keyEntry.getValue().isJsonObject()) {
                    ++skipped;
                    this.importErrors.add(typeId + "/" + keyEntry.getKey() + ": envelope is not an object");
                    continue;
                }
                JsonObject envelope = keyEntry.getValue().getAsJsonObject();
                int n = version = envelope.has("version") && envelope.get("version").isJsonPrimitive() ? envelope.get("version").getAsInt() : type.currentVersion();
                if (!envelope.has("payload") || !envelope.get("payload").isJsonObject()) {
                    ++skipped;
                    this.importErrors.add(typeId + "/" + keyEntry.getKey() + ": missing payload");
                    continue;
                }
                JsonObject payload = envelope.getAsJsonObject("payload").deepCopy();
                if (version > type.currentVersion()) {
                    ++skipped;
                    this.importErrors.add(typeId + "/" + keyEntry.getKey() + ": version " + version + " newer than supported " + type.currentVersion());
                    continue;
                }
                boolean didMigrate = false;
                if (version < type.currentVersion()) {
                    try {
                        payload = type.migrate(version, payload);
                        if (payload == null) {
                            throw new IllegalArgumentException("migration returned null");
                        }
                        didMigrate = true;
                    }
                    catch (RuntimeException ex) {
                        ++skipped;
                        this.importErrors.add(typeId + "/" + keyEntry.getKey() + ": migration failed: " + ex.getMessage());
                        continue;
                    }
                }
                try {
                    Object decoded = DataTypeRuntime.decodeRaw(type, payload);
                    ValidationResult check = DataTypeRuntime.validateRaw(type, decoded);
                    if (check == null || check.failed()) {
                        ++skipped;
                        this.importErrors.add(typeId + "/" + keyEntry.getKey() + ": " + (check == null ? "validation returned null" : check.message()));
                        continue;
                    }
                    this.values.computeIfAbsent(typeId, ignored -> new LinkedHashMap()).put(keyEntry.getKey(), decoded);
                    ++loaded;
                    if (!didMigrate) continue;
                    ++migrated;
                }
                catch (RuntimeException ex) {
                    ++skipped;
                    this.importErrors.add(typeId + "/" + keyEntry.getKey() + ": decode failed: " + ex.getMessage());
                }
            }
        }
        return new DataService.ImportResult(loaded, migrated, skipped, Collections.unmodifiableList(new ArrayList<String>(this.importErrors)));
    }

    private static Object decodeRaw(ExtensionDataType type, JsonObject payload) {
        return type.decode(payload);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static ValidationResult validateRaw(ExtensionDataType type, Object value) {
        return type.validate(value);
    }

    public Map<String, Sourced<ExtensionDataType<?>>> dataTypes() {
        LinkedHashMap<String, Sourced<ExtensionDataType<?>>> result = new LinkedHashMap<String, Sourced<ExtensionDataType<?>>>();
        for (Map.Entry<String, Entry> entry : this.types.entrySet()) {
            if (active(entry.getKey())) {
                result.put(entry.getKey(), new Sourced<ExtensionDataType<?>>(entry.getValue().type, entry.getValue().origin));
            }
        }
        return Collections.unmodifiableMap(result);
    }

    private static final class Entry {
        final ExtensionDataType<?> type;
        final ContentOrigin origin;

        Entry(ExtensionDataType<?> type, ContentOrigin origin) {
            this.type = type;
            this.origin = origin;
        }
    }
}

