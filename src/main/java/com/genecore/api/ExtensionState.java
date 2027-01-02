package com.genecore.api;

/**
 * Stage 03 lifecycle states for an extension declaration.
 *
 * <p>Minecraft/NeoForge content registration cannot be hot-reloaded. These states describe the
 * GeneCore extension lifecycle, not arbitrary Java class unloading: registered content definitions
 * stay available until the game restarts, while runtime mechanism controls and enable flags can be
 * toggled safely.</p>
 */
public enum ExtensionState {
    DISCOVERED,
    VALIDATING,
    REGISTERING,
    INITIALIZING,
    ACTIVE,
    DISABLED,
    FAILED,
    SHUTTING_DOWN
}
