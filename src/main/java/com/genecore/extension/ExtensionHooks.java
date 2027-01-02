package com.genecore.extension;

import com.genecore.api.MechanicHook;
import com.genecore.api.MechanicOutcome;
import com.genecore.api.MechanicPoint;
import com.genecore.api.MechanicStatus;
import com.genecore.api.TextureTarget;
import java.util.Map;
import java.util.function.Supplier;

/** Pure-Java runtime read/run facade used by core gameplay, renderers and text helpers. */
public final class ExtensionHooks {
    private ExtensionHooks() {
    }

    public static String texture(TextureTarget target, String targetKey, String fallback) {
        return OverrideRegistry.resolveTexture(target, targetKey, fallback);
    }

    public static String descriptionOrNull(String translationKey) {
        return OverrideRegistry.resolveDescription(translationKey);
    }

    public static MechanicOutcome mechanic(MechanicPoint point, String targetId, Map<String, Object> data,
            Object baseValue) {
        return OverrideRegistry.runMechanic(point, targetId, data, baseValue);
    }

    /**
     * Stage 05 lazy original-implementation overload: the supplier is only invoked when the
     * original/default path is actually needed (successful TAKEOVER/REPLACE/CANCEL/DISABLE skip it).
     */
    public static MechanicOutcome mechanicLazy(MechanicPoint point, String targetId, Map<String, Object> data,
            Supplier<Object> originalImplementation) {
        return OverrideRegistry.runMechanicLazy(point, targetId, data, originalImplementation);
    }

    /** Returns true when the outcome is a normal/degraded success (not cancelled/disabled/failed). */
    public static boolean usable(MechanicOutcome outcome) {
        return outcome != null && outcome.status() != MechanicStatus.CANCELLED
                && outcome.status() != MechanicStatus.DISABLED && outcome.status() != MechanicStatus.FAILED;
    }

    public static boolean booleanMechanic(MechanicPoint point, String targetId, Map<String, Object> data,
            boolean baseValue, boolean onCancel) {
        return booleanMechanic(point, targetId, data, baseValue, onCancel, false);
    }

    /**
     * Stage 05 review fix: explicit FAILED handling. FAIL_CLOSED outcomes never fall back to the
     * normal base value; callers must distinguish cancellation ({@code onCancel}) from failure
     * ({@code onFailed}).
     */
    public static boolean booleanMechanic(MechanicPoint point, String targetId, Map<String, Object> data,
            boolean baseValue, boolean onCancel, boolean onFailed) {
        MechanicOutcome outcome = OverrideRegistry.runMechanic(point, targetId, data, baseValue);
        if (outcome.failed()) {
            return onFailed;
        }
        if (outcome.cancelled()) {
            return onCancel;
        }
        return outcome.value() instanceof Boolean result ? result : baseValue;
    }

    /** Lazy original-implementation boolean mechanic with distinct cancel and failure values. */
    public static boolean booleanMechanicLazy(MechanicPoint point, String targetId, Map<String, Object> data,
            Supplier<Boolean> originalImplementation, boolean onCancel, boolean onFailed) {
        MechanicOutcome outcome = OverrideRegistry.runMechanicLazy(point, targetId, data,
                originalImplementation == null ? null : originalImplementation::get);
        if (outcome.failed()) {
            return onFailed;
        }
        if (outcome.cancelled()) {
            return onCancel;
        }
        if (outcome.value() instanceof Boolean result) {
            return result;
        }
        return originalImplementation != null && Boolean.TRUE.equals(originalImplementation.get());
    }

    public static int intMechanic(MechanicPoint point, String targetId, Map<String, Object> data, int baseValue,
            int onCancel) {
        int onFailed = onCancel == baseValue ? 0 : onCancel;
        return intMechanic(point, targetId, data, baseValue, onCancel, onFailed);
    }

    /**
     * Stage 05 review fix: explicit FAILED handling. FAIL_CLOSED outcomes never return the normal
     * base value.
     */
    public static int intMechanic(MechanicPoint point, String targetId, Map<String, Object> data, int baseValue,
            int onCancel, int onFailed) {
        MechanicOutcome outcome = OverrideRegistry.runMechanic(point, targetId, data, baseValue);
        if (outcome.failed()) {
            return onFailed;
        }
        if (outcome.cancelled()) {
            return onCancel;
        }
        return outcome.value() instanceof Number result ? result.intValue() : baseValue;
    }

    public static int mechanicHookErrors() {
        return OverrideRegistry.hookErrorCount();
    }

    public static String overrideSummary() {
        return OverrideRegistry.summary();
    }
}
