package com.genecore.api;

/**
 * Open extension bus for integration and addon mods. Unlike the additive content registries on
 * {@link AddonContext}, operations on this bus intentionally allow replacing existing content:
 * entity/GUI/overlay textures, translated descriptions, and gameplay mechanics at well-defined
 * {@link MechanicPoint}s.
 *
 * <p>Registration is deterministic: higher {@code priority} wins; equal priorities are resolved
 * by addon load order (later loaded wins), then by registration order. Addon-scoped overrides are
 * staged during {@link GeneCoreAddon#register(AddonContext)} through {@link AddonContext#extensions()}
 * and committed only when the addon passes validation; {@link GeneCoreApi#extensions()} is the
 * always-available global bus for lightweight integration mods and registers immediately.</p>
 */
public interface ExtensionOverrides {
    /** No-op instance used as the default on {@link AddonContext#extensions()}. */
    ExtensionOverrides NONE = new ExtensionOverrides() {
        @Override
        public String owner() {
            return "";
        }

        @Override
        public void texture(TextureTarget target, String targetKey, String replacementKey, int priority) {
        }

        @Override
        public void description(String translationKey, String text, int priority) {
        }

        @Override
        public void mechanic(MechanicPoint point, String hookId, int priority, MechanicHook hook,
                boolean replacesDefault) {
        }
    };

    /** Addon id (or integration owner id) recorded against every entry registered here. */
    String owner();

    /**
     * Replaces a runtime-drawn texture. Both keys are full resource ids, for example
     * {@code genecore:textures/entity/frosthorn_ram.png}.
     */
    void texture(TextureTarget target, String targetKey, String replacementKey, int priority);

    default void texture(TextureTarget target, String targetKey, String replacementKey) {
        this.texture(target, targetKey, replacementKey, 0);
    }

    /**
     * Replaces the literal text for one translation key ({@code gene.genecore.glow},
     * {@code gene.genecore.glow.desc}, guide keys, item/block name keys, ...). Applied by item
     * tooltips, machine titles, the guide screen, the embryo editor and {@code TextOverrides}.
     */
    void description(String translationKey, String text, int priority);

    default void description(String translationKey, String text) {
        this.description(translationKey, text, 0);
    }

    /**
     * Adds a mechanic hook at {@code point}. Hooks run in priority order and can pass, replace or
     * cancel the core mechanic. {@code replacesDefault} hooks own the point: when they return
     * PASS the core default is skipped and the context's current value becomes the result.
     */
    void mechanic(MechanicPoint point, String hookId, int priority, MechanicHook hook,
            boolean replacesDefault);

    default void mechanic(MechanicPoint point, String hookId, int priority, MechanicHook hook) {
        this.mechanic(point, hookId, priority, hook, false);
    }

    default void mechanic(MechanicPoint point, String hookId, MechanicHook hook) {
        this.mechanic(point, hookId, 0, hook, false);
    }

    /** Registers a hook that owns the point and skips lower hooks/core default unless it returns CANCEL. */
    default void replaceMechanic(MechanicPoint point, String hookId, int priority, MechanicHook hook) {
        this.mechanic(point, hookId, priority, hook, true);
    }

    default void replaceMechanic(MechanicPoint point, String hookId, MechanicHook hook) {
        this.mechanic(point, hookId, 0, hook, true);
    }
}
