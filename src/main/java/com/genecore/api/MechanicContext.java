package com.genecore.api;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Mutable context passed through one {@link MechanicPoint} pipeline run. */
public final class MechanicContext {
    private final MechanicPoint point;
    private final String targetId;
    private final Map<String, Object> data;
    private Object value;

    public MechanicContext(MechanicPoint point, String targetId, Map<String, Object> data, Object baseValue) {
        this.point = point;
        this.targetId = targetId == null ? "" : targetId;
        this.data = new LinkedHashMap<>();
        if (data != null) {
            this.data.putAll(data);
        }
        this.value = baseValue;
    }

    public MechanicPoint point() {
        return this.point;
    }

    public String targetId() {
        return this.targetId;
    }

    /** Mutable context data; hooks may add or change entries for later hooks. */
    public Map<String, Object> data() {
        return this.data;
    }

    public Object get(String key) {
        return this.data.get(key);
    }

    public Object put(String key, Object value) {
        return this.data.put(key, value);
    }

    public Object value() {
        return this.value;
    }

    /** Updates the working value used when a hook returns PASS or when a replacing hook passes. */
    public void setValue(Object value) {
        this.value = value;
    }

    public Map<String, Object> snapshotData() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(this.data));
    }
}
