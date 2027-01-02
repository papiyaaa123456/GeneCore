package com.genecore.foundation.phenotype;

import java.util.List;

/** One final layer after trait resolution, species-adapter filtering and layer-id deduplication. */
public record ResolvedAppearanceLayer(String layerId, String capability, String partKey, String renderType,
        String textureKey, int priority, int tintArgb, boolean emissive, boolean translucent,
        List<String> sourceTraits) {
    public ResolvedAppearanceLayer {
        layerId = layerId == null ? "" : layerId;
        capability = capability == null ? "" : capability;
        partKey = partKey == null ? "" : partKey;
        renderType = renderType == null ? "" : renderType;
        textureKey = textureKey == null ? "" : textureKey;
        sourceTraits = sourceTraits == null ? List.of() : List.copyOf(sourceTraits);
    }

    public boolean isAccessory() {
        return AppearanceLayerSpec.TYPE_ACCESSORY.equals(this.renderType);
    }

    public boolean isOverlay() {
        return AppearanceLayerSpec.TYPE_OVERLAY.equals(this.renderType);
    }

    public boolean isAura() {
        return AppearanceLayerSpec.TYPE_AURA.equals(this.renderType);
    }

    public boolean isSkin() {
        return AppearanceLayerSpec.TYPE_SKIN.equals(this.renderType);
    }
}
