package com.genecore.api;

import com.genecore.foundation.mechanic.ExecutionContext;
import java.util.Map;

/**
 * Legacy hook-facing context type. Stage 05 enriches it through {@link ExecutionContext}; existing
 * hooks and addons keep compiling unchanged while new code may use any {@link ExecutionContext}
 * method on the same instance.
 */
public final class MechanicContext extends ExecutionContext {
    public MechanicContext(MechanicPoint point, String targetId, Map<String, Object> data, Object baseValue) {
        super(point, targetId, data, baseValue);
    }

    /** Host-pipeline constructor for lazy original evaluation. */
    public MechanicContext(MechanicPoint point, String targetId, Map<String, Object> data, Object baseValue,
            boolean originalAvailable) {
        super(point, targetId, data, baseValue, originalAvailable);
    }
}
