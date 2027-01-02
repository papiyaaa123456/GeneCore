package com.genecore.foundation.phenotype;

import java.util.Locale;
import java.util.Set;

/**
 * One render-agnostic visual layer contributed by an appearance trait or a species adapter.
 *
 * @param layerId    stable id used for deterministic layering/override
 * @param capability required biological visual capability (for example {@code visual_accessory},
 *                   {@code body_texture_overlay}, {@code glow_rendering}, {@code transparency})
 * @param partKey    adapter-neutral part name consumed by a renderer adapter
 * @param renderType {@code accessory}, {@code overlay}, {@code aura} or {@code skin}
 * @param textureKey namespaced texture path (empty for aura)
 * @param priority   layer precedence; higher wins when two sources provide the same layer id
 * @param tintMode   {@code white}, {@code primary}, {@code accent}, {@code glow} or {@code fixed}
 * @param fixedTint  ARGB tint used when tintMode is {@code fixed}
 */
public record AppearanceLayerSpec(String layerId, String capability, String partKey, String renderType,
        String textureKey, int priority, String tintMode, int fixedTint, boolean emissive, boolean translucent) {

    public static final String TYPE_ACCESSORY = "accessory";
    public static final String TYPE_OVERLAY = "overlay";
    public static final String TYPE_AURA = "aura";
    public static final String TYPE_SKIN = "skin";

    public static final String CAP_ACCESSORY = "visual_accessory";
    public static final String CAP_OVERLAY = "body_texture_overlay";
    public static final String CAP_GLOW = "glow_rendering";
    public static final String CAP_TRANSPARENCY = "transparency";
    public static final String CAP_SCALE = "body_scale";
    public static final String CAP_PROPORTION = "body_proportion";
    public static final String CAP_TINT = "body_tint";

    public static final Set<String> BUILTIN_CAPABILITIES = Set.of(CAP_ACCESSORY, CAP_OVERLAY, CAP_GLOW,
            CAP_TRANSPARENCY, CAP_SCALE, CAP_PROPORTION, CAP_TINT);

    public AppearanceLayerSpec {
        layerId = layerId == null ? "" : layerId.trim();
        capability = capability == null ? "" : capability.trim().toLowerCase(Locale.ROOT);
        partKey = partKey == null ? "" : partKey.trim();
        renderType = renderType == null ? TYPE_ACCESSORY : renderType.trim().toLowerCase(Locale.ROOT);
        textureKey = textureKey == null ? "" : textureKey.trim();
        tintMode = tintMode == null || tintMode.isBlank() ? "white" : tintMode.trim().toLowerCase(Locale.ROOT);
        priority = priority;
    }

    public static AppearanceLayerSpec accessory(String layerId, String capability, String partKey, String textureKey,
            int priority, String tintMode, int fixedTint, boolean emissive, boolean translucent) {
        return new AppearanceLayerSpec(layerId, capability, partKey, TYPE_ACCESSORY, textureKey, priority,
                tintMode, fixedTint, emissive, translucent);
    }

    public static AppearanceLayerSpec overlay(String layerId, String textureKey, int priority,
            boolean emissive, boolean translucent) {
        return new AppearanceLayerSpec(layerId, CAP_OVERLAY, "model", TYPE_OVERLAY, textureKey, priority,
                "white", 0xFFFFFFFF, emissive, translucent);
    }

    public static AppearanceLayerSpec aura(String layerId, int argb, boolean emissive) {
        return new AppearanceLayerSpec(layerId, emissive ? CAP_GLOW : CAP_TINT, "model", TYPE_AURA, "",
                10, "fixed", argb, emissive, false);
    }

    public static AppearanceLayerSpec skin(String layerId, String textureKey, int priority) {
        return new AppearanceLayerSpec(layerId, "skin", "skin", TYPE_SKIN, textureKey, priority,
                "white", 0xFFFFFFFF, false, false);
    }
}
