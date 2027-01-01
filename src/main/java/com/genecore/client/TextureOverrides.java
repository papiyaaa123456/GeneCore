package com.genecore.client;

import com.genecore.api.TextureTarget;
import com.genecore.extension.ExtensionHooks;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * Client texture resolution against {@link ExtensionOverrides}. Always falls back to the vanilla
 * texture when no (or an invalid) override is registered, so addon overrides can never break
 * rendering.
 */
@OnlyIn(Dist.CLIENT)
public final class TextureOverrides {
    private TextureOverrides() {
    }

    public static ResourceLocation entity(ResourceLocation fallback) {
        return resolve(TextureTarget.ENTITY, fallback, fallback);
    }

    public static ResourceLocation gui(ResourceLocation fallback) {
        return resolve(TextureTarget.GUI, fallback, fallback);
    }

    public static ResourceLocation overlay(ResourceLocation fallback) {
        return resolve(TextureTarget.OVERLAY, fallback, fallback);
    }

    public static ResourceLocation other(ResourceLocation fallback) {
        return resolve(TextureTarget.OTHER, fallback, fallback);
    }

    public static ResourceLocation resolve(TextureTarget target, ResourceLocation fallback) {
        return resolve(target, fallback, fallback);
    }

    public static ResourceLocation resolve(TextureTarget target, ResourceLocation fallback,
            ResourceLocation defaultWhenMissing) {
        if (target == null || fallback == null) {
            return defaultWhenMissing;
        }
        String key = fallback.toString();
        String resolved = ExtensionHooks.texture(target, key, key);
        if (resolved == null || resolved.equals(key)) {
            return fallback;
        }
        try {
            return ResourceLocation.parse(resolved);
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }
}
