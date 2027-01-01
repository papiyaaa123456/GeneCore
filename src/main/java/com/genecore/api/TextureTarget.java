package com.genecore.api;

/**
 * Runtime-drawn texture slots that addons may re-skin through {@link ExtensionOverrides}.
 *
 * <p>The key used by an override is the full resource id of the default texture, for example
 * {@code genecore:textures/entity/frosthorn_ram.png} or
 * {@code genecore:textures/gui/gene_scanner.png}. Item/block baked models stay resource-pack
 * driven (an addon can also ship assets under {@code assets/genecore/models} or
 * {@code assets/genecore/textures/item|block} as usual); this bus covers every texture that the
 * host draws directly at runtime: entity skins, genetic part/overlay layers, machines and custom
 * screens, and other custom HUD textures.</p>
 */
public enum TextureTarget {
    /** Living entity base skins (vanilla hosts, original mutant species, horses, villagers). */
    ENTITY,
    /** Machine and custom screen background textures. */
    GUI,
    /** Genetic part textures, glow overlays and 3D accessory textures. */
    OVERLAY,
    /** Other textures drawn directly by host UI/HUD code (for example HUD icons). */
    OTHER
}
