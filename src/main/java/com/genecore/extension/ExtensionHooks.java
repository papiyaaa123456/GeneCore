package com.genecore.extension;

import com.genecore.api.MechanicHook;
import com.genecore.api.MechanicOutcome;
import com.genecore.api.MechanicPoint;
import com.genecore.api.TextureTarget;
import java.util.Map;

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

    public static boolean booleanMechanic(MechanicPoint point, String targetId, Map<String, Object> data,
            boolean baseValue, boolean onCancel) {
        MechanicOutcome outcome = OverrideRegistry.runMechanic(point, targetId, data, baseValue);
        if (outcome.cancelled()) {
            return onCancel;
        }
        return outcome.value() instanceof Boolean result ? result : baseValue;
    }

    public static int intMechanic(MechanicPoint point, String targetId, Map<String, Object> data, int baseValue,
            int onCancel) {
        MechanicOutcome outcome = OverrideRegistry.runMechanic(point, targetId, data, baseValue);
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
