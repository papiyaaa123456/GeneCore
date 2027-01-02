package com.genecore.api;

/**
 * Open extension bus for integration and addon mods. Unlike the additive content registries on
 * {@link AddonContext}, operations on this bus intentionally allow replacing existing content:
 * entity/GUI/overlay textures, translated descriptions, and gameplay mechanics at well-defined
 * {@link MechanicPoint}s.
 *
 * <p>Registration is deterministic: higher {@code priority} wins. Legacy addon/global overrides
 * resolve equal priorities by addon load order (later loaded wins) then registration order, while
 * descriptor-based structured controls use priority -> extensionId -> registration sequence.
 * Addon-scoped overrides are staged during {@link GeneCoreAddon#register(AddonContext)} through
 * {@link AddonContext#extensions()} and committed only when the addon passes validation;
 * {@link GeneCoreApi#extensions()} is the always-available global bus for lightweight integration
 * mods and registers immediately.</p>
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

    // ------------------------------------------------------------------ Stage 03 rich extensions

    /** Declares extension metadata (source, version, priority, dependencies/conflicts). */
    default boolean declare(ExtensionDescriptor descriptor) {
        return false;
    }

    /** Registers a typed mechanism control. The descriptor is auto-declared when needed. */
    default boolean control(ExtensionDescriptor descriptor, MechanicPoint point, ExtensionMode mode,
            MechanicHook hook) {
        return this.control(descriptor, point, mode, hook, null);
    }

    /**
     * Registers a typed mechanism control with an optional fallback hook. Modes follow
     * {@link ExtensionMode}: APPEND/MODIFY/REPLACE/TAKEOVER/CANCEL/DISABLE/WRAP/FALLBACK.
     */
    default boolean control(ExtensionDescriptor descriptor, MechanicPoint point, ExtensionMode mode,
            MechanicHook hook, MechanicHook fallback) {
        return this.control(descriptor, point, mode, MechanicControlOptions.defaults(), hook, fallback);
    }

    /**
     * Stage 05 typed control with explicit contribution priority, dependencies, conflicts, explicit
     * replacement relation, conflict policy and failure policy.
     */
    default boolean control(ExtensionDescriptor descriptor, MechanicPoint point, ExtensionMode mode,
            MechanicControlOptions options, MechanicHook hook, MechanicHook fallback) {
        return false;
    }

    /** Registers a deterministic before/after wrapper for a mechanism point. */
    default boolean wrap(ExtensionDescriptor descriptor, MechanicPoint point, MechanicWrapper wrapper) {
        return this.wrap(descriptor, point, MechanicControlOptions.defaults(), wrapper);
    }

    /** Stage 05 wrapper registration with explicit contribution priority/dependency options. */
    default boolean wrap(ExtensionDescriptor descriptor, MechanicPoint point, MechanicControlOptions options,
            MechanicWrapper wrapper) {
        return false;
    }

    /** Runtime-safe enable/disable toggle for a declared extension (server authoritative). */
    default boolean setEnabled(String extensionId, boolean enabled) {
        return false;
    }

    /** Runtime status of every declared extension visible to this bus. */
    default java.util.List<ExtensionStatus> extensionStatuses() {
        return java.util.List.of();
    }

    /** Replaces an existing gene definition (including core genes when policy allows). */
    default boolean replaceGene(ExtensionDescriptor descriptor, GeneSpec replacement) {
        return false;
    }

    /** Patches an existing gene definition in the single authoritative registry. */
    default boolean patchGene(ExtensionDescriptor descriptor, GenePatch patch) {
        return false;
    }

    /** Disables a gene without deleting its definition. */
    default boolean disableGene(ExtensionDescriptor descriptor, String geneId) {
        return false;
    }

    // ------------------------------------------------------------------ Stage 04 contribution lifecycle

    /**
     * Registers a lifecycle-managed texture candidate owned by {@code descriptor}. All candidates
     * are retained; resolution filters extensions that are disabled/uninstalled and picks the
     * highest-priority active candidate.
     */
    default boolean texture(ExtensionDescriptor descriptor, TextureTarget target, String targetKey,
            String replacementKey, int priority) {
        return false;
    }

    /**
     * Registers a lifecycle-managed description candidate owned by {@code descriptor}. Disabling
     * the extension restores the next highest-priority active description.
     */
    default boolean description(ExtensionDescriptor descriptor, String translationKey, String text,
            int priority) {
        return false;
    }
}
