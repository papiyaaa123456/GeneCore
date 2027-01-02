package com.genecore.foundation.mechanic;

import com.genecore.api.ExtensionMode;
import com.genecore.api.MechanicExecutionPhase;
import com.genecore.api.MechanicPoint;
import com.genecore.api.MechanicStatus;
import com.genecore.api.MechanicTraceStep;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Stage 05 unified execution context for one mechanic pipeline run.
 *
 * <p>The context separates immutable input ({@link #originalValue()}, {@link #originalData()},
 * {@link #input(String)}) from the mutable working area ({@link #data()}, {@link #value()},
 * {@link #setValue(Object)}). Typed custom extension data uses {@link Key} so addons never need
 * unchecked casts or a single giant state object. Internal phase/actor/error/trace fields have
 * package-private mutators and are read-only to hooks.</p>
 */
public class ExecutionContext {
    /** Type-safe extension-data key. */
    public record Key<T>(String id, Class<T> type) {
        public Key {
            if (id == null || id.isBlank() || type == null) {
                throw new IllegalArgumentException("context key requires id and type");
            }
            id = id.trim();
        }
    }

    public static <T> Key<T> key(String id, Class<T> type) {
        return new Key<>(id, type);
    }

    private final MechanicPoint point;
    private final String targetId;
    private final Map<String, Object> originalData;
    private final Map<String, Object> data;
    private final Map<Key<?>, Object> typedData = new LinkedHashMap<>();
    private Object originalValue;
    private Object value;
    private boolean originalAvailable;
    private boolean originalCalled;
    private boolean cancelled;
    private String cancelReason = "";
    private MechanicExecutionPhase phase = MechanicExecutionPhase.CREATED;
    private String currentExtensionId = "genecore";
    private String currentOwnerModId = "genecore";
    private String completionOwnerModId = "genecore";
    private String currentHookId = "";
    private ExtensionMode currentMode;
    private boolean allowLower = true;
    private final List<String> modifiers = new ArrayList<>();
    private final List<String> errors = new ArrayList<>();
    private final List<MechanicTraceStep> trace = new ArrayList<>();

    public ExecutionContext(MechanicPoint point, String targetId, Map<String, Object> data, Object baseValue) {
        this(point, targetId, data, baseValue, true);
    }

    public ExecutionContext(MechanicPoint point, String targetId, Map<String, Object> data, Object baseValue,
            boolean originalAvailable) {
        this.point = point;
        this.targetId = targetId == null ? "" : targetId;
        LinkedHashMap<String, Object> seed = new LinkedHashMap<>();
        if (data != null) {
            seed.putAll(data);
        }
        this.originalData = Collections.unmodifiableMap(new LinkedHashMap<>(seed));
        this.data = seed;
        this.originalValue = baseValue;
        this.value = baseValue;
        this.originalAvailable = originalAvailable;
        this.originalCalled = originalAvailable;
    }

    // ------------------------------------------------------------------ legacy / core working API

    public MechanicPoint point() {
        return this.point;
    }

    public String targetId() {
        return this.targetId;
    }

    /** Mutable working data; hooks may add/change entries for later contributions/wrappers. */
    public Map<String, Object> data() {
        return this.data;
    }

    public Object get(String key) {
        return this.data.get(key);
    }

    public Object put(String key, Object value) {
        return this.data.put(key, value);
    }

    public Object remove(String key) {
        return this.data.remove(key);
    }

    public Object value() {
        return this.value;
    }

    public void setValue(Object value) {
        this.value = value;
    }

    /** Working-value alias for new code. */
    public Object workingValue() {
        return this.value;
    }

    public Map<String, Object> snapshotData() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(this.data));
    }

    // ------------------------------------------------------------------ immutable input / typed access

    /** Original value supplied as the original implementation result (null when lazy and not yet invoked). */
    public Object originalValue() {
        return this.originalValue;
    }

    /** Immutable snapshot of the input data passed to the pipeline. */
    public Map<String, Object> originalData() {
        return this.originalData;
    }

    public Map<String, Object> readOnlyData() {
        return this.originalData;
    }

    public Object input(String key) {
        return this.originalData.get(key);
    }

    @SuppressWarnings("unchecked")
    public <T> T input(String key, Class<T> type) {
        Object raw = this.originalData.get(key);
        return type != null && type.isInstance(raw) ? (T) raw : null;
    }

    public String inputString(String key) {
        Object raw = this.originalData.get(key);
        return raw == null ? "" : String.valueOf(raw);
    }

    public String speciesId() {
        String value = inputString("species");
        return value.isEmpty() ? this.targetId : value;
    }

    public String geneId() {
        return inputString("gene");
    }

    public String abilityId() {
        return inputString("ability");
    }

    @SuppressWarnings("unchecked")
    public <T> T data(String key, Class<T> type) {
        Object raw = this.data.get(key);
        return type != null && type.isInstance(raw) ? (T) raw : null;
    }

    public <T> T get(Key<T> key) {
        if (key == null) {
            return null;
        }
        Object raw = this.typedData.get(key);
        return key.type().isInstance(raw) ? key.type().cast(raw) : null;
    }

    public <T> T put(Key<T> key, T value) {
        if (key == null) {
            return null;
        }
        if (value == null) {
            Object removed = this.typedData.remove(key);
            return key.type().isInstance(removed) ? key.type().cast(removed) : null;
        }
        if (!key.type().isInstance(value)) {
            throw new IllegalArgumentException("context key " + key.id() + " expects " + key.type().getSimpleName());
        }
        Object previous = this.typedData.put(key, value);
        return key.type().isInstance(previous) ? key.type().cast(previous) : null;
    }

    // ------------------------------------------------------------------ read-only pipeline metadata

    public MechanicExecutionPhase phase() {
        return this.phase;
    }

    /** Extension currently being invoked (or the last actor); read-only for hooks. */
    public String actor() {
        return this.currentExtensionId;
    }

    public String currentExtensionId() {
        return this.currentExtensionId;
    }

    public String currentOwnerModId() {
        return this.currentOwnerModId;
    }

    public String currentHookId() {
        return this.currentHookId;
    }

    public ExtensionMode currentMode() {
        return this.currentMode;
    }

    public boolean cancelled() {
        return this.cancelled;
    }

    public String cancelReason() {
        return this.cancelReason;
    }

    /** Explicitly request cancellation of the current invocation (safe hook operation). */
    public void cancel(String reason) {
        this.cancelled = true;
        this.cancelReason = reason == null ? "" : reason;
    }

    public boolean originalAvailable() {
        return this.originalAvailable;
    }

    public boolean originalCalled() {
        return this.originalCalled;
    }

    public boolean allowLowerContributions() {
        return this.allowLower;
    }

    public List<String> modifiers() {
        return Collections.unmodifiableList(new ArrayList<>(this.modifiers));
    }

    public List<String> errors() {
        return Collections.unmodifiableList(new ArrayList<>(this.errors));
    }

    public List<MechanicTraceStep> trace() {
        return Collections.unmodifiableList(new ArrayList<>(this.trace));
    }

    // ------------------------------------------------------------------ package-private pipeline controls

    void setPhase(MechanicExecutionPhase next) {
        this.phase = next == null ? MechanicExecutionPhase.CREATED : next;
    }

    void setActor(String extensionId, String ownerModId, String hookId, ExtensionMode mode) {
        this.currentExtensionId = extensionId == null ? "" : extensionId;
        this.currentOwnerModId = ownerModId == null ? "" : ownerModId;
        if (!this.currentOwnerModId.isBlank()) {
            this.completionOwnerModId = this.currentOwnerModId;
        }
        this.currentHookId = hookId == null ? "" : hookId;
        this.currentMode = mode;
    }

    /** Actual owner of the last invoked actor (used by COMPLETED trace metadata). */
    String completionOwnerModId() {
        return this.completionOwnerModId == null || this.completionOwnerModId.isBlank()
                ? "genecore" : this.completionOwnerModId;
    }

    void clearActor() {
        this.currentExtensionId = "genecore";
        this.currentOwnerModId = "genecore";
        this.currentHookId = "";
        this.currentMode = null;
    }

    void provideOriginal(Object supplied) {
        this.originalValue = supplied;
        this.value = supplied;
        this.originalAvailable = true;
        this.originalCalled = true;
    }

    void markOriginalCalled() {
        this.originalCalled = true;
    }

    void setAllowLower(boolean value) {
        this.allowLower = value;
    }

    void addModifier(String source) {
        if (source != null && !source.isBlank() && !this.modifiers.contains(source)) {
            this.modifiers.add(source);
        }
    }

    void addError(String error) {
        if (error != null && !error.isBlank()) {
            this.errors.add(error);
        }
    }

    void addTrace(MechanicTraceStep step) {
        if (step != null) {
            this.trace.add(step);
        }
    }

    void setTrace(List<MechanicTraceStep> steps) {
        this.trace.clear();
        if (steps != null) {
            this.trace.addAll(steps);
        }
    }

    void resetCancellation() {
        this.cancelled = false;
        this.cancelReason = "";
    }

    @Override
    public String toString() {
        return "ExecutionContext{" + this.point + " target=" + this.targetId + " phase=" + this.phase
                + " actor=" + this.currentExtensionId + "}";
    }

    @Override
    public boolean equals(Object other) {
        return this == other;
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.point, this.targetId);
    }
}
